package com.fiap.billing.adapters.in.web;

import com.fiap.billing.adapters.out.pagamento.MercadoPagoProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Assinatura do webhook do Mercado Pago")
class AssinaturaWebhookMercadoPagoTest {

    private static AssinaturaWebhookMercadoPago com(String segredo) {
        return new AssinaturaWebhookMercadoPago(new MercadoPagoProperties("mercadopago", null, null, null, null, segredo));
    }

    @Test
    @DisplayName("aceita a assinatura correta do manifest e recusa adulterada")
    void valida() {
        AssinaturaWebhookMercadoPago a = com("segredo");
        String v1 = a.hmac("id:123;request-id:req-1;ts:1700000000;");

        assertThat(a.valida("ts=1700000000,v1=" + v1, "req-1", "123")).isTrue();
        assertThat(a.valida("ts=1700000000, v1=" + v1, "req-1", "123")).isTrue();
        assertThat(a.valida("ts=1700000001,v1=" + v1, "req-1", "123")).isFalse();
        assertThat(a.valida("ts=1700000000,v1=" + v1, "req-2", "123")).isFalse();
        assertThat(a.valida(null, "req-1", "123")).isFalse();
        assertThat(a.valida("v1=" + v1, "req-1", "123")).isFalse();
        assertThat(a.valida("ts=1,lixo", "req-1", "123")).isFalse();
    }

    @Test
    @DisplayName("data.id alfanumérico vai em minúsculas; partes ausentes saem do manifest")
    void manifestParcial() {
        AssinaturaWebhookMercadoPago a = com("segredo");
        assertThat(a.valida("ts=5,v1=" + a.hmac("id:abc;ts:5;"), null, "ABC")).isTrue();
        assertThat(a.valida("ts=5,v1=" + a.hmac("ts:5;"), null, null)).isTrue();
    }

    @Test
    @DisplayName("sem segredo configurado a validação fica desligada")
    void desligada() {
        assertThat(com(null).valida(null, null, null)).isTrue();
        assertThat(com(" ").validacaoAtiva()).isFalse();
    }
}
