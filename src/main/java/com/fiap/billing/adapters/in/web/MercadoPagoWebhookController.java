package com.fiap.billing.adapters.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fiap.billing.application.ports.in.ProcessarNotificacaoPagamentoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook do Mercado Pago (público). Só aceita notificação de pagamento com assinatura válida;
 * os dados do pagamento são sempre buscados na API, nunca lidos do corpo.
 */
@RestController
@Tag(name = "Mercado Pago", description = "Notificações de pagamento (webhook)")
public class MercadoPagoWebhookController {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoWebhookController.class);

    private final ProcessarNotificacaoPagamentoUseCase processarNotificacao;
    private final AssinaturaWebhookMercadoPago assinatura;

    public MercadoPagoWebhookController(ProcessarNotificacaoPagamentoUseCase processarNotificacao,
                                        AssinaturaWebhookMercadoPago assinatura) {
        this.processarNotificacao = processarNotificacao;
        this.assinatura = assinatura;
    }

    @PostMapping("/api/public/pagamentos/webhook")
    @Operation(summary = "Recebe a notificação de pagamento do Mercado Pago")
    public ResponseEntity<Void> receber(@RequestParam(name = "data.id", required = false) String dataIdQuery,
                                        @RequestParam(name = "type", required = false) String tipoQuery,
                                        @RequestHeader(name = "x-signature", required = false) String xSignature,
                                        @RequestHeader(name = "x-request-id", required = false) String xRequestId,
                                        @RequestBody(required = false) JsonNode corpo) {
        String tipo = tipoQuery != null ? tipoQuery : texto(corpo, "type");
        String dataId = dataIdQuery != null ? dataIdQuery
                : corpo != null && corpo.has("data") ? texto(corpo.get("data"), "id") : null;

        if (!assinatura.valida(xSignature, xRequestId, dataId)) {
            log.warn("Webhook do Mercado Pago com assinatura inválida (data.id {})", dataId);
            return ResponseEntity.status(401).build();
        }
        if (!"payment".equals(tipo) || dataId == null) {
            log.info("Notificação do Mercado Pago ignorada | tipo {} | data.id {}", tipo, dataId);
            return ResponseEntity.ok().build();
        }
        processarNotificacao.processar(dataId);
        return ResponseEntity.ok().build();
    }

    private static String texto(JsonNode no, String campo) {
        return no != null && no.hasNonNull(campo) ? no.get(campo).asText() : null;
    }
}
