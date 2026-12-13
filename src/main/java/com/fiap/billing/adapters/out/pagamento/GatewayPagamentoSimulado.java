package com.fiap.billing.adapters.out.pagamento;

import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.domain.model.Orcamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gateway para desenvolvimento local sem credenciais do Mercado Pago ({@code app.mercadopago.modo=simulado}).
 * O "pagamento" é feito pelo endpoint do simulador, que segue o mesmo caminho do webhook.
 */
@Component
@ConditionalOnProperty(name = "app.mercadopago.modo", havingValue = "simulado")
public class GatewayPagamentoSimulado implements GatewayPagamentoPort {

    private static final Logger log = LoggerFactory.getLogger(GatewayPagamentoSimulado.class);

    private final Map<String, PagamentoGateway> pagamentos = new ConcurrentHashMap<>();

    @Override
    public Cobranca criarCobranca(Orcamento orcamento) {
        String id = "sim-" + UUID.randomUUID();
        return new Cobranca(id, "/api/v1/pagamentos/simulador?orcamentoId=" + orcamento.getId());
    }

    /** Registra um pagamento simulado e devolve o id, como o Mercado Pago faria. */
    public String simular(UUID orcamentoId, BigDecimal valor, boolean aprovado) {
        String id = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits()));
        pagamentos.put(id, new PagamentoGateway(id, aprovado ? SituacaoPagamento.APROVADO : SituacaoPagamento.RECUSADO,
                valor, orcamentoId.toString(), aprovado ? "accredited" : "cc_rejected_other_reason"));
        return id;
    }

    @Override
    public PagamentoGateway consultarPagamento(String pagamentoId) {
        return Optional.ofNullable(pagamentos.get(pagamentoId))
                .orElse(new PagamentoGateway(pagamentoId, SituacaoPagamento.PENDENTE, BigDecimal.ZERO, null, null));
    }

    @Override
    public void estornar(String pagamentoId) {
        log.info("Estorno simulado do pagamento {}", pagamentoId);
    }
}
