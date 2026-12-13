package com.fiap.billing.domain.model;

import com.fiap.billing.domain.exceptions.OrcamentoStatusException;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Orçamento de uma OS. Nasce do comando GerarOrcamento da saga, é respondido pelo cliente
 * e pago pelo Checkout Pro do Mercado Pago.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Orcamento {

    private UUID id;
    private Long osId;
    private UUID sagaId;
    private String correlationId;
    private TipoOrcamento tipo;
    private StatusOrcamento status;
    private UUID clienteId;
    private String emailCliente;
    private String nomeCliente;
    @Builder.Default
    private List<ItemOrcamento> itens = new ArrayList<>();
    private BigDecimal valorTotal;
    private String preferenciaId;
    private String linkPagamento;
    private String motivo;
    private LocalDateTime criadoEm;
    private LocalDateTime atualizadoEm;

    public static Orcamento gerar(Long osId, UUID sagaId, String correlationId, TipoOrcamento tipo,
                                  UUID clienteId, String emailCliente, String nomeCliente, List<ItemOrcamento> itens) {
        LocalDateTime agora = LocalDateTime.now();
        List<ItemOrcamento> copia = itens == null ? new ArrayList<>() : new ArrayList<>(itens);
        return Orcamento.builder()
                .id(UUID.randomUUID())
                .osId(osId)
                .sagaId(sagaId)
                .correlationId(correlationId)
                .tipo(tipo == null ? TipoOrcamento.INICIAL : tipo)
                .status(StatusOrcamento.PENDENTE)
                .clienteId(clienteId)
                .emailCliente(emailCliente)
                .nomeCliente(nomeCliente)
                .itens(copia)
                .valorTotal(copia.stream().map(ItemOrcamento::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add))
                .criadoEm(agora)
                .atualizadoEm(agora)
                .build();
    }

    public void aprovar(String preferenciaId, String linkPagamento) {
        exigir(StatusOrcamento.PENDENTE, "aprovar");
        this.preferenciaId = preferenciaId;
        this.linkPagamento = linkPagamento;
        mudar(StatusOrcamento.APROVADO, null);
    }

    public void recusar(String motivo) {
        exigir(StatusOrcamento.PENDENTE, "recusar");
        mudar(StatusOrcamento.RECUSADO, motivo);
    }

    public void registrarPagamento() {
        exigir(StatusOrcamento.APROVADO, "registrar pagamento");
        mudar(StatusOrcamento.PAGO, null);
    }

    public void registrarPagamentoRecusado(String motivo) {
        exigir(StatusOrcamento.APROVADO, "recusar pagamento");
        mudar(StatusOrcamento.PAGAMENTO_RECUSADO, motivo);
    }

    /** Compensação: só orçamentos ainda em aberto (pendente ou aguardando pagamento). */
    public boolean cancelar(String motivo) {
        if (!isEmAberto()) {
            return false;
        }
        mudar(StatusOrcamento.CANCELADO, motivo);
        return true;
    }

    public void registrarEstorno(String motivo) {
        exigir(StatusOrcamento.PAGO, "estornar");
        mudar(StatusOrcamento.ESTORNADO, motivo);
    }

    public boolean isEmAberto() {
        return Set.of(StatusOrcamento.PENDENTE, StatusOrcamento.APROVADO).contains(status);
    }

    /** O cliente dono do orçamento: o token do app traz o e-mail, o da Lambda traz o id do cliente. */
    public boolean pertenceA(String subject) {
        if (subject == null) {
            return false;
        }
        return subject.equalsIgnoreCase(emailCliente)
                || (clienteId != null && subject.equals(clienteId.toString()));
    }

    private void exigir(StatusOrcamento esperado, String acao) {
        if (status != esperado) {
            throw new OrcamentoStatusException(
                    "Não é possível " + acao + " o orçamento " + id + " com status " + status);
        }
    }

    private void mudar(StatusOrcamento novo, String motivo) {
        this.status = novo;
        if (motivo != null) {
            this.motivo = motivo;
        }
        this.atualizadoEm = LocalDateTime.now();
    }
}
