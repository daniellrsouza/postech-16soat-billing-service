package com.fiap.billing.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Pagamento recebido do Mercado Pago para um orçamento. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Pagamento {

    private UUID id;
    private UUID orcamentoId;
    private Long osId;
    /** Id do pagamento no Mercado Pago (usado no estorno). */
    private String gatewayPagamentoId;
    private BigDecimal valor;
    private StatusPagamento status;
    private String detalhe;
    private LocalDateTime criadoEm;
    private LocalDateTime atualizadoEm;

    public static Pagamento registrar(Orcamento orcamento, String gatewayPagamentoId, BigDecimal valor,
                                      StatusPagamento status, String detalhe) {
        LocalDateTime agora = LocalDateTime.now();
        return Pagamento.builder()
                .id(UUID.randomUUID())
                .orcamentoId(orcamento.getId())
                .osId(orcamento.getOsId())
                .gatewayPagamentoId(gatewayPagamentoId)
                .valor(valor)
                .status(status)
                .detalhe(detalhe)
                .criadoEm(agora)
                .atualizadoEm(agora)
                .build();
    }

    public void estornar() {
        this.status = StatusPagamento.ESTORNADO;
        this.atualizadoEm = LocalDateTime.now();
    }

    public boolean isAprovado() {
        return status == StatusPagamento.APROVADO;
    }
}
