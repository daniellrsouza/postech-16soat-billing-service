package com.fiap.billing.application.services;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.in.ProcessarComandoBillingUseCase;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.application.ports.out.MensagensProcessadasPort;
import com.fiap.billing.application.ports.out.OrcamentoRepositoryPort;
import com.fiap.billing.application.ports.out.PagamentoRepositoryPort;
import com.fiap.billing.domain.model.ItemOrcamento;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.Pagamento;
import com.fiap.billing.domain.model.StatusOrcamento;
import com.fiap.billing.domain.model.TipoItem;
import com.fiap.billing.domain.model.TipoOrcamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.*;

/**
 * Executa os comandos que o orquestrador (os-service) manda para o billing e responde com
 * eventos no SNS. Idempotente pelo messageId.
 */
@Service
public class ComandosBillingService implements ProcessarComandoBillingUseCase {

    private static final Logger log = LoggerFactory.getLogger(ComandosBillingService.class);

    private final OrcamentoRepositoryPort orcamentoRepository;
    private final PagamentoRepositoryPort pagamentoRepository;
    private final MensagensProcessadasPort mensagensProcessadas;
    private final EventoSagaPublisherPort publisher;
    private final GatewayPagamentoPort gateway;

    public ComandosBillingService(OrcamentoRepositoryPort orcamentoRepository,
                                  PagamentoRepositoryPort pagamentoRepository,
                                  MensagensProcessadasPort mensagensProcessadas,
                                  EventoSagaPublisherPort publisher,
                                  GatewayPagamentoPort gateway) {
        this.orcamentoRepository = orcamentoRepository;
        this.pagamentoRepository = pagamentoRepository;
        this.mensagensProcessadas = mensagensProcessadas;
        this.publisher = publisher;
        this.gateway = gateway;
    }

    @Override
    @Transactional
    public void processar(MensagemSaga comando) {
        if (!mensagensProcessadas.registrarSeNova(comando.messageId())) {
            log.info("Comando repetido ignorado | {} | {}", comando.tipo(), comando.messageId());
            return;
        }
        switch (comando.tipo()) {
            case GERAR_ORCAMENTO -> gerarOrcamento(comando);
            case CANCELAR_ORCAMENTO -> cancelarOrcamentos(comando);
            case ESTORNAR_PAGAMENTOS -> estornarPagamentos(comando);
            default -> log.warn("Comando desconhecido ignorado | {} | OS {}", comando.tipo(), comando.osId());
        }
    }

    private void gerarOrcamento(MensagemSaga comando) {
        TipoOrcamento tipo = "ADICIONAL".equals(comando.texto("tipo")) ? TipoOrcamento.ADICIONAL : TipoOrcamento.INICIAL;
        String clienteId = comando.texto("clienteId");
        Orcamento orcamento = Orcamento.gerar(comando.osId(), comando.sagaId(), comando.correlationId(), tipo,
                clienteId != null ? UUID.fromString(clienteId) : null,
                comando.texto("emailCliente"), comando.texto("nomeCliente"), itens(comando.itens()));
        orcamentoRepository.salvar(orcamento);
        log.info("Orçamento gerado | OS {} | {} | {} | R$ {}", orcamento.getOsId(), orcamento.getId(), tipo,
                orcamento.getValorTotal());
        publicar(ORCAMENTO_GERADO, comando, Map.of(
                "orcamentoId", orcamento.getId().toString(),
                "tipo", tipo.name(),
                "valorTotal", orcamento.getValorTotal()));
    }

    private void cancelarOrcamentos(MensagemSaga comando) {
        String motivo = comando.texto("motivo");
        orcamentoRepository.listarPorOs(comando.osId()).stream()
                .filter(o -> o.cancelar(motivo))
                .forEach(orcamentoRepository::salvar);
        publicar(ORCAMENTO_CANCELADO, comando, Map.of());
    }

    private void estornarPagamentos(MensagemSaga comando) {
        String motivo = comando.texto("motivo");
        BigDecimal total = BigDecimal.ZERO;
        for (Pagamento pagamento : pagamentoRepository.listarPagamentosDaOs(comando.osId())) {
            if (!pagamento.isAprovado()) {
                continue;
            }
            gateway.estornar(pagamento.getGatewayPagamentoId());
            pagamento.estornar();
            pagamentoRepository.salvar(pagamento);
            total = total.add(pagamento.getValor());
        }
        for (Orcamento orcamento : orcamentoRepository.listarPorOs(comando.osId())) {
            if (orcamento.getStatus() == StatusOrcamento.PAGO) {
                orcamento.registrarEstorno(motivo);
                orcamentoRepository.salvar(orcamento);
            } else if (orcamento.cancelar(motivo)) {
                orcamentoRepository.salvar(orcamento);
            }
        }
        log.info("Pagamentos estornados | OS {} | R$ {}", comando.osId(), total);
        publicar(PAGAMENTOS_ESTORNADOS, comando, Map.of("valor", total));
    }

    private void publicar(String tipo, MensagemSaga comando, Map<String, Object> dados) {
        publisher.publicar(MensagemSaga.evento(tipo, comando.sagaId(), comando.osId(), comando.correlationId(), dados));
    }

    static List<ItemOrcamento> itens(List<Map<String, Object>> brutos) {
        return brutos.stream()
                .map(m -> new ItemOrcamento(
                        TipoItem.valueOf(String.valueOf(m.get("tipo"))),
                        m.get("itemId") != null ? m.get("itemId").toString() : null,
                        m.get("descricao") != null ? m.get("descricao").toString() : null,
                        m.get("quantidade") != null ? Integer.parseInt(m.get("quantidade").toString()) : 1,
                        MensagemSaga.decimal(m.get("precoUnitario"))))
                .toList();
    }
}
