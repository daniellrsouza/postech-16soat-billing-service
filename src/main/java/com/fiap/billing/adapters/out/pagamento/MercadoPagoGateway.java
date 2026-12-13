package com.fiap.billing.adapters.out.pagamento;

import com.fasterxml.jackson.databind.JsonNode;
import com.fiap.billing.application.exceptions.GatewayPagamentoException;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.domain.model.Orcamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Checkout Pro do Mercado Pago pela API REST: cria a preferência, consulta o pagamento
 * notificado pelo webhook e faz o estorno total (refund).
 */
@Component
@ConditionalOnProperty(name = "app.mercadopago.modo", havingValue = "mercadopago", matchIfMissing = true)
public class MercadoPagoGateway implements GatewayPagamentoPort {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoGateway.class);

    private final RestClient restClient;
    private final MercadoPagoProperties properties;

    public MercadoPagoGateway(RestClient.Builder builder, MercadoPagoProperties properties) {
        this.properties = properties;
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .defaultHeader("Authorization", "Bearer " + properties.accessToken())
                .build();
    }

    @Override
    public Cobranca criarCobranca(Orcamento orcamento) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("external_reference", orcamento.getId().toString());
        corpo.put("items", List.of(Map.of(
                "id", orcamento.getId().toString(),
                "title", "Orçamento " + orcamento.getTipo().name().toLowerCase() + " da OS " + orcamento.getOsId(),
                "quantity", 1,
                "currency_id", "BRL",
                "unit_price", orcamento.getValorTotal())));
        if (temValor(properties.notificationUrl())) {
            corpo.put("notification_url", properties.notificationUrl());
        }
        if (temValor(properties.backUrl())) {
            corpo.put("back_urls", Map.of("success", properties.backUrl(), "pending", properties.backUrl(),
                    "failure", properties.backUrl()));
        }
        JsonNode resposta = chamar("criar preferência", () -> restClient.post()
                .uri("/checkout/preferences")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Idempotency-Key", orcamento.getId().toString())
                .body(corpo)
                .retrieve()
                .body(JsonNode.class));
        String link = texto(resposta, "init_point");
        if (link == null) {
            link = texto(resposta, "sandbox_init_point");
        }
        log.info("Preferência criada no Mercado Pago | orçamento {} | {}", orcamento.getId(), texto(resposta, "id"));
        return new Cobranca(texto(resposta, "id"), link);
    }

    @Override
    public PagamentoGateway consultarPagamento(String pagamentoId) {
        JsonNode p = chamar("consultar pagamento", () -> restClient.get()
                .uri("/v1/payments/{id}", pagamentoId)
                .retrieve()
                .body(JsonNode.class));
        String status = texto(p, "status");
        SituacaoPagamento situacao = switch (status == null ? "" : status) {
            case "approved" -> SituacaoPagamento.APROVADO;
            case "rejected", "cancelled" -> SituacaoPagamento.RECUSADO;
            default -> SituacaoPagamento.PENDENTE;
        };
        BigDecimal valor = p != null && p.hasNonNull("transaction_amount")
                ? p.get("transaction_amount").decimalValue() : BigDecimal.ZERO;
        return new PagamentoGateway(pagamentoId, situacao, valor, texto(p, "external_reference"),
                texto(p, "status_detail"));
    }

    @Override
    public void estornar(String pagamentoId) {
        chamar("estornar pagamento", () -> restClient.post()
                .uri("/v1/payments/{id}/refunds", pagamentoId)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Idempotency-Key", "refund-" + pagamentoId)
                .body(Map.of())
                .retrieve()
                .body(JsonNode.class));
        log.info("Pagamento {} estornado no Mercado Pago", pagamentoId);
    }

    private JsonNode chamar(String operacao, java.util.function.Supplier<JsonNode> chamada) {
        try {
            return chamada.get();
        } catch (RestClientException e) {
            throw new GatewayPagamentoException("Falha no Mercado Pago ao " + operacao + ": " + e.getMessage(), e);
        }
    }

    private static String texto(JsonNode no, String campo) {
        return no != null && no.hasNonNull(campo) ? no.get(campo).asText() : null;
    }

    private static boolean temValor(String s) {
        return s != null && !s.isBlank();
    }

}
