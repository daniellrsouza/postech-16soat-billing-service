package com.fiap.billing.domain.model;

public enum StatusOrcamento {
    /** Gerado, esperando o cliente aprovar ou recusar. */
    PENDENTE,
    /** Aprovado pelo cliente, esperando o pagamento no Mercado Pago. */
    APROVADO,
    RECUSADO,
    /** Pagamento confirmado. */
    PAGO,
    /** Pagamento recusado pelo Mercado Pago. */
    PAGAMENTO_RECUSADO,
    /** Compensação da saga ou estorno. */
    CANCELADO,
    ESTORNADO
}
