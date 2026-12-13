package com.fiap.billing.application.services;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.in.ProcessarNotificacaoPagamentoUseCase;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.PagamentoGateway;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.SituacaoPagamento;
import com.fiap.billing.application.ports.out.OrcamentoRepositoryPort;
import com.fiap.billing.application.ports.out.PagamentoRepositoryPort;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.Pagamento;
import com.fiap.billing.domain.model.StatusOrcamento;
import com.fiap.billing.domain.model.StatusPagamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.PAGAMENTO_CONFIRMADO;
import static com.fiap.billing.application.dto.TiposMensagem.PAGAMENTO_RECUSADO;

/**
 * Trata a notificação de pagamento do Mercado Pago: consulta o pagamento na API (o corpo do
 * webhook não é confiável), acha o orçamento pelo external_reference e avisa a saga.
 */
@Service
public class NotificacaoPagamentoService implements ProcessarNotificacaoPagamentoUseCase {

    private static final Logger log = LoggerFactory.getLogger(NotificacaoPagamentoService.class);

    private final GatewayPagamentoPort gateway;
    private final OrcamentoRepositoryPort orcamentoRepository;
    private final PagamentoRepositoryPort pagamentoRepository;
    private final EventoSagaPublisherPort publisher;

    public NotificacaoPagamentoService(GatewayPagamentoPort gateway, OrcamentoRepositoryPort orcamentoRepository,
                                       PagamentoRepositoryPort pagamentoRepository, EventoSagaPublisherPort publisher) {
        this.gateway = gateway;
        this.orcamentoRepository = orcamentoRepository;
        this.pagamentoRepository = pagamentoRepository;
        this.publisher = publisher;
    }

    @Override
    @Transactional
    public void processar(String gatewayPagamentoId) {
        if (pagamentoRepository.buscarPorGatewayId(gatewayPagamentoId).isPresent()) {
            log.info("Notificação repetida do pagamento {} ignorada", gatewayPagamentoId);
            return;
        }
        PagamentoGateway pagamento = gateway.consultarPagamento(gatewayPagamentoId);
        if (pagamento.situacao() == SituacaoPagamento.PENDENTE) {
            log.info("Pagamento {} ainda pendente no Mercado Pago", gatewayPagamentoId);
            return;
        }
        Optional<Orcamento> encontrado = buscarOrcamento(pagamento.referenciaExterna());
        if (encontrado.isEmpty()) {
            log.warn("Pagamento {} sem orçamento correspondente (referência {})", gatewayPagamentoId,
                    pagamento.referenciaExterna());
            return;
        }
        Orcamento orcamento = encontrado.get();
        if (orcamento.getStatus() != StatusOrcamento.APROVADO) {
            tratarForaDeHora(orcamento, pagamento);
            return;
        }
        if (pagamento.situacao() == SituacaoPagamento.APROVADO) {
            confirmar(orcamento, pagamento);
        } else {
            recusar(orcamento, pagamento);
        }
    }

    private void confirmar(Orcamento orcamento, PagamentoGateway pagamento) {
        pagamentoRepository.salvar(Pagamento.registrar(orcamento, pagamento.id(), pagamento.valor(),
                StatusPagamento.APROVADO, pagamento.detalhe()));
        orcamento.registrarPagamento();
        orcamentoRepository.salvar(orcamento);
        log.info("Pagamento confirmado | OS {} | orçamento {} | R$ {}", orcamento.getOsId(), orcamento.getId(),
                pagamento.valor());
        publicar(PAGAMENTO_CONFIRMADO, orcamento, Map.of(
                "orcamentoId", orcamento.getId().toString(),
                "tipo", orcamento.getTipo().name(),
                "valor", pagamento.valor(),
                "pagamentoId", pagamento.id()));
    }

    private void recusar(Orcamento orcamento, PagamentoGateway pagamento) {
        String motivo = pagamento.detalhe() != null ? pagamento.detalhe() : "pagamento recusado";
        pagamentoRepository.salvar(Pagamento.registrar(orcamento, pagamento.id(), pagamento.valor(),
                StatusPagamento.RECUSADO, motivo));
        orcamento.registrarPagamentoRecusado(motivo);
        orcamentoRepository.salvar(orcamento);
        log.info("Pagamento recusado | OS {} | orçamento {} | {}", orcamento.getOsId(), orcamento.getId(), motivo);
        publicar(PAGAMENTO_RECUSADO, orcamento, Map.of(
                "orcamentoId", orcamento.getId().toString(),
                "tipo", orcamento.getTipo().name(),
                "motivo", motivo));
    }

    /** Pagamento aprovado de um orçamento que já foi cancelado ou pago: devolve o dinheiro. */
    private void tratarForaDeHora(Orcamento orcamento, PagamentoGateway pagamento) {
        if (pagamento.situacao() != SituacaoPagamento.APROVADO) {
            log.info("Pagamento {} recusado para orçamento {} com status {}; nada a fazer", pagamento.id(),
                    orcamento.getId(), orcamento.getStatus());
            return;
        }
        gateway.estornar(pagamento.id());
        Pagamento estornado = Pagamento.registrar(orcamento, pagamento.id(), pagamento.valor(),
                StatusPagamento.ESTORNADO, "pago com orçamento " + orcamento.getStatus());
        pagamentoRepository.salvar(estornado);
        log.warn("Pagamento {} recebido com orçamento {} em {}: estornado", pagamento.id(), orcamento.getId(),
                orcamento.getStatus());
    }

    private Optional<Orcamento> buscarOrcamento(String referencia) {
        try {
            return referencia == null ? Optional.empty() : orcamentoRepository.buscarPorId(UUID.fromString(referencia));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private void publicar(String tipo, Orcamento orcamento, Map<String, Object> dados) {
        publisher.publicar(MensagemSaga.evento(tipo, orcamento.getSagaId(), orcamento.getOsId(),
                orcamento.getCorrelationId(), dados));
    }
}
