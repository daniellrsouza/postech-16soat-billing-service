package com.fiap.billing.application.ports.out;

import com.fiap.billing.domain.model.Orcamento;

import java.math.BigDecimal;

/** Integração de pagamento (Mercado Pago Checkout Pro, D8). */
public interface GatewayPagamentoPort {

    record Cobranca(String preferenciaId, String linkPagamento) {
    }

    enum SituacaoPagamento { APROVADO, RECUSADO, PENDENTE }

    record PagamentoGateway(String id, SituacaoPagamento situacao, BigDecimal valor, String referenciaExterna,
                            String detalhe) {
    }

    /** Cria a preferência do Checkout Pro com o orçamento como external_reference. */
    Cobranca criarCobranca(Orcamento orcamento);

    PagamentoGateway consultarPagamento(String pagamentoId);

    /** Estorno total do pagamento. */
    void estornar(String pagamentoId);
}
