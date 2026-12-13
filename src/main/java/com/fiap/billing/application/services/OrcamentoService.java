package com.fiap.billing.application.services;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.dto.OrcamentoResponseDTO;
import com.fiap.billing.application.dto.SolicitanteDTO;
import com.fiap.billing.application.exceptions.AcessoNegadoException;
import com.fiap.billing.application.exceptions.OrcamentoNaoEncontradoException;
import com.fiap.billing.application.ports.in.OrcamentoUseCase;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.application.ports.out.OrcamentoRepositoryPort;
import com.fiap.billing.domain.exceptions.OrcamentoStatusException;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.StatusOrcamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.ORCAMENTO_APROVADO;
import static com.fiap.billing.application.dto.TiposMensagem.ORCAMENTO_RECUSADO;

/** Consulta e resposta do cliente ao orçamento (aprovar gera a cobrança no Mercado Pago). */
@Service
public class OrcamentoService implements OrcamentoUseCase {

    private static final Logger log = LoggerFactory.getLogger(OrcamentoService.class);

    private final OrcamentoRepositoryPort orcamentoRepository;
    private final GatewayPagamentoPort gateway;
    private final EventoSagaPublisherPort publisher;

    public OrcamentoService(OrcamentoRepositoryPort orcamentoRepository, GatewayPagamentoPort gateway,
                            EventoSagaPublisherPort publisher) {
        this.orcamentoRepository = orcamentoRepository;
        this.gateway = gateway;
        this.publisher = publisher;
    }

    @Override
    @Transactional(readOnly = true)
    public OrcamentoResponseDTO buscar(UUID id, SolicitanteDTO solicitante) {
        return OrcamentoResponseDTO.from(carregar(id, solicitante));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrcamentoResponseDTO> listarPorOs(Long osId) {
        return orcamentoRepository.listarPorOs(osId).stream().map(OrcamentoResponseDTO::from).toList();
    }

    @Override
    @Transactional
    public OrcamentoResponseDTO aprovar(UUID id, SolicitanteDTO solicitante) {
        Orcamento orcamento = carregar(id, solicitante);
        if (orcamento.getStatus() != StatusOrcamento.PENDENTE) {
            throw new OrcamentoStatusException("Orçamento " + id + " não está pendente (status " + orcamento.getStatus() + ")");
        }
        GatewayPagamentoPort.Cobranca cobranca = gateway.criarCobranca(orcamento);
        orcamento.aprovar(cobranca.preferenciaId(), cobranca.linkPagamento());
        orcamentoRepository.salvar(orcamento);
        log.info("Orçamento aprovado | OS {} | {} | cobrança {}", orcamento.getOsId(), id, cobranca.preferenciaId());
        publicar(ORCAMENTO_APROVADO, orcamento, null);
        return OrcamentoResponseDTO.from(orcamento);
    }

    @Override
    @Transactional
    public OrcamentoResponseDTO recusar(UUID id, String motivo, SolicitanteDTO solicitante) {
        Orcamento orcamento = carregar(id, solicitante);
        orcamento.recusar(motivo);
        orcamentoRepository.salvar(orcamento);
        log.info("Orçamento recusado | OS {} | {}", orcamento.getOsId(), id);
        publicar(ORCAMENTO_RECUSADO, orcamento, motivo);
        return OrcamentoResponseDTO.from(orcamento);
    }

    private Orcamento carregar(UUID id, SolicitanteDTO solicitante) {
        Orcamento orcamento = orcamentoRepository.buscarPorId(id)
                .orElseThrow(() -> new OrcamentoNaoEncontradoException("Orçamento não encontrado: " + id));
        if (!solicitante.oficina() && !orcamento.pertenceA(solicitante.subject())) {
            throw new AcessoNegadoException("O orçamento " + id + " não pertence a este cliente");
        }
        return orcamento;
    }

    private void publicar(String tipo, Orcamento orcamento, String motivo) {
        Map<String, Object> dados = new HashMap<>();
        dados.put("orcamentoId", orcamento.getId().toString());
        dados.put("tipo", orcamento.getTipo().name());
        if (motivo != null) {
            dados.put("motivo", motivo);
        }
        publisher.publicar(MensagemSaga.evento(tipo, orcamento.getSagaId(), orcamento.getOsId(),
                orcamento.getCorrelationId(), dados));
    }
}
