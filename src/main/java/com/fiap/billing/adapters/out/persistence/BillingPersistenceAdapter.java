package com.fiap.billing.adapters.out.persistence;

import com.fiap.billing.application.ports.out.MensagensProcessadasPort;
import com.fiap.billing.application.ports.out.OrcamentoRepositoryPort;
import com.fiap.billing.application.ports.out.PagamentoRepositoryPort;
import com.fiap.billing.domain.model.ItemOrcamento;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.Pagamento;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class BillingPersistenceAdapter implements OrcamentoRepositoryPort, PagamentoRepositoryPort, MensagensProcessadasPort {

    private final OrcamentoJpaRepository orcamentos;
    private final PagamentoJpaRepository pagamentos;
    private final MensagemProcessadaJpaRepository mensagens;

    public BillingPersistenceAdapter(OrcamentoJpaRepository orcamentos, PagamentoJpaRepository pagamentos,
                                     MensagemProcessadaJpaRepository mensagens) {
        this.orcamentos = orcamentos;
        this.pagamentos = pagamentos;
        this.mensagens = mensagens;
    }

    @Override
    public Orcamento salvar(Orcamento orcamento) {
        return toDomain(orcamentos.save(toEntity(orcamento)));
    }

    @Override
    public Optional<Orcamento> buscarPorId(UUID id) {
        return orcamentos.findById(id).map(BillingPersistenceAdapter::toDomain);
    }

    @Override
    public List<Orcamento> listarPorOs(Long osId) {
        return orcamentos.findByOsIdOrderByCriadoEmAsc(osId).stream().map(BillingPersistenceAdapter::toDomain).toList();
    }

    @Override
    public Pagamento salvar(Pagamento pagamento) {
        return toDomain(pagamentos.save(toEntity(pagamento)));
    }

    @Override
    public List<Pagamento> listarPagamentosDaOs(Long osId) {
        return pagamentos.findByOsIdOrderByCriadoEmAsc(osId).stream().map(BillingPersistenceAdapter::toDomain).toList();
    }

    @Override
    public Optional<Pagamento> buscarPorGatewayId(String gatewayPagamentoId) {
        return pagamentos.findByGatewayPagamentoId(gatewayPagamentoId).map(BillingPersistenceAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean registrarSeNova(String messageId) {
        return mensagens.inserirSeNova(messageId) > 0;
    }

    static OrcamentoJpaEntity toEntity(Orcamento o) {
        return OrcamentoJpaEntity.builder()
                .id(o.getId()).osId(o.getOsId()).sagaId(o.getSagaId()).correlationId(o.getCorrelationId())
                .tipo(o.getTipo()).status(o.getStatus()).clienteId(o.getClienteId())
                .emailCliente(o.getEmailCliente()).nomeCliente(o.getNomeCliente())
                .valorTotal(o.getValorTotal()).preferenciaId(o.getPreferenciaId())
                .linkPagamento(o.getLinkPagamento()).motivo(o.getMotivo())
                .criadoEm(o.getCriadoEm()).atualizadoEm(o.getAtualizadoEm())
                .itens(new ArrayList<>(o.getItens().stream()
                        .map(i -> new ItemOrcamentoEmbeddable(i.tipo(), i.itemId(), i.descricao(), i.quantidade(),
                                i.precoUnitario()))
                        .toList()))
                .build();
    }

    static Orcamento toDomain(OrcamentoJpaEntity e) {
        return Orcamento.builder()
                .id(e.getId()).osId(e.getOsId()).sagaId(e.getSagaId()).correlationId(e.getCorrelationId())
                .tipo(e.getTipo()).status(e.getStatus()).clienteId(e.getClienteId())
                .emailCliente(e.getEmailCliente()).nomeCliente(e.getNomeCliente())
                .valorTotal(e.getValorTotal()).preferenciaId(e.getPreferenciaId())
                .linkPagamento(e.getLinkPagamento()).motivo(e.getMotivo())
                .criadoEm(e.getCriadoEm()).atualizadoEm(e.getAtualizadoEm())
                .itens(new ArrayList<>(e.getItens().stream()
                        .map(i -> new ItemOrcamento(i.getTipo(), i.getItemId(), i.getDescricao(), i.getQuantidade(),
                                i.getPrecoUnitario()))
                        .toList()))
                .build();
    }

    static PagamentoJpaEntity toEntity(Pagamento p) {
        return PagamentoJpaEntity.builder()
                .id(p.getId()).orcamentoId(p.getOrcamentoId()).osId(p.getOsId())
                .gatewayPagamentoId(p.getGatewayPagamentoId()).valor(p.getValor()).status(p.getStatus())
                .detalhe(p.getDetalhe()).criadoEm(p.getCriadoEm()).atualizadoEm(p.getAtualizadoEm())
                .build();
    }

    static Pagamento toDomain(PagamentoJpaEntity e) {
        return Pagamento.builder()
                .id(e.getId()).orcamentoId(e.getOrcamentoId()).osId(e.getOsId())
                .gatewayPagamentoId(e.getGatewayPagamentoId()).valor(e.getValor()).status(e.getStatus())
                .detalhe(e.getDetalhe()).criadoEm(e.getCriadoEm()).atualizadoEm(e.getAtualizadoEm())
                .build();
    }
}
