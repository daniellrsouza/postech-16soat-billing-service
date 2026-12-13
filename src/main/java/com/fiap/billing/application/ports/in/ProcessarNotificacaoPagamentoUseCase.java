package com.fiap.billing.application.ports.in;

public interface ProcessarNotificacaoPagamentoUseCase {
    /** Chamado pelo webhook do Mercado Pago com o id do pagamento. */
    void processar(String gatewayPagamentoId);
}
