package com.fiap.billing.adapters.in.web;

import com.fiap.billing.adapters.out.pagamento.MercadoPagoProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Valida o header {@code x-signature} do webhook do Mercado Pago: HMAC-SHA256 da chave secreta
 * sobre o manifest {@code id:<data.id>;request-id:<x-request-id>;ts:<ts>;}, comparado em tempo constante.
 */
@Component
public class AssinaturaWebhookMercadoPago {

    private final String segredo;

    public AssinaturaWebhookMercadoPago(MercadoPagoProperties properties) {
        this.segredo = properties.webhookSecret();
    }

    public boolean validacaoAtiva() {
        return segredo != null && !segredo.isBlank();
    }

    public boolean valida(String xSignature, String xRequestId, String dataId) {
        if (!validacaoAtiva()) {
            return true;
        }
        if (xSignature == null) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : xSignature.split(",")) {
            String[] kv = parte.split("=", 2);
            if (kv.length == 2) {
                if ("ts".equals(kv[0].trim())) {
                    ts = kv[1].trim();
                } else if ("v1".equals(kv[0].trim())) {
                    v1 = kv[1].trim();
                }
            }
        }
        if (ts == null || v1 == null) {
            return false;
        }
        StringBuilder manifest = new StringBuilder();
        if (dataId != null) {
            manifest.append("id:").append(dataId.toLowerCase()).append(';');
        }
        if (xRequestId != null) {
            manifest.append("request-id:").append(xRequestId).append(';');
        }
        manifest.append("ts:").append(ts).append(';');
        return MessageDigest.isEqual(hmac(manifest.toString()).getBytes(StandardCharsets.UTF_8),
                v1.getBytes(StandardCharsets.UTF_8));
    }

    String hmac(String manifest) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC indisponível", e);
        }
    }
}
