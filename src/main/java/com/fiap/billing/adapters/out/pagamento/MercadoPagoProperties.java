package com.fiap.billing.adapters.out.pagamento;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração do Mercado Pago (D8: Checkout Pro em sandbox). As credenciais de teste vêm
 * só do ambiente (Secret do Kubernetes / .env), nunca do repositório.
 *
 * @param modo            {@code mercadopago} (API real, credenciais de teste) ou {@code simulado} (dev local sem credenciais)
 * @param baseUrl         URL da API
 * @param accessToken     access token de teste
 * @param notificationUrl URL pública do webhook (/api/public/pagamentos/webhook)
 * @param backUrl         para onde o comprador volta depois de pagar (opcional)
 * @param webhookSecret   assinatura secreta do webhook; vazia desliga a validação
 */
@ConfigurationProperties(prefix = "app.mercadopago")
public record MercadoPagoProperties(
        String modo,
        String baseUrl,
        String accessToken,
        String notificationUrl,
        String backUrl,
        String webhookSecret
) {
    public boolean simulado() {
        return "simulado".equalsIgnoreCase(modo);
    }
}
