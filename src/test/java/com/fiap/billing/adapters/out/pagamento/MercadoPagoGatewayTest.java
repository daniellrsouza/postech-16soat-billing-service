package com.fiap.billing.adapters.out.pagamento;

import com.fiap.billing.application.exceptions.GatewayPagamentoException;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.Cobranca;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.PagamentoGateway;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.SituacaoPagamento;
import com.fiap.billing.domain.model.ItemOrcamento;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.TipoItem;
import com.fiap.billing.domain.model.TipoOrcamento;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("MercadoPagoGateway (API REST simulada com WireMock)")
class MercadoPagoGatewayTest {

    private WireMockServer mp;
    private MercadoPagoGateway gateway;
    private Orcamento orcamento;

    @BeforeEach
    void setUp() {
        mp = new WireMockServer(wireMockConfig().dynamicPort());
        mp.start();
        gateway = criar("https://oficina.exemplo/api/public/pagamentos/webhook", "https://oficina.exemplo/obrigado");
        orcamento = Orcamento.gerar(42L, UUID.randomUUID(), null, TipoOrcamento.INICIAL, null, null, null,
                List.of(new ItemOrcamento(TipoItem.SERVICO, "s", "Revisão", 1, new BigDecimal("350.00"))));
    }

    private MercadoPagoGateway criar(String notificationUrl, String backUrl) {
        // HTTP/1.1 puro: o cliente padrão tenta upgrade h2c em http://, que o WireMock não aceita.
        return new MercadoPagoGateway(RestClient.builder().requestFactory(new SimpleClientHttpRequestFactory()), new MercadoPagoProperties("mercadopago", mp.baseUrl(),
                "TEST-token", notificationUrl, backUrl, null));
    }

    @AfterEach
    void tearDown() {
        mp.stop();
    }

    @Test
    @DisplayName("cria a preferência com external_reference, valor e webhook")
    void criaPreferencia() {
        mp.stubFor(post("/checkout/preferences").willReturn(okJson(
                "{\"id\":\"pref-123\",\"init_point\":\"https://mp/init\",\"sandbox_init_point\":\"https://mp/sandbox\"}")));

        Cobranca cobranca = gateway.criarCobranca(orcamento);

        assertThat(cobranca.preferenciaId()).isEqualTo("pref-123");
        assertThat(cobranca.linkPagamento()).isEqualTo("https://mp/init");
        mp.verify(postRequestedFor(urlEqualTo("/checkout/preferences"))
                .withHeader("Authorization", equalTo("Bearer TEST-token"))
                .withHeader("X-Idempotency-Key", equalTo(orcamento.getId().toString()))
                .withRequestBody(matchingJsonPath("$.external_reference", equalTo(orcamento.getId().toString())))
                .withRequestBody(matchingJsonPath("$.items[0].unit_price", equalTo("350.0")))
                .withRequestBody(matchingJsonPath("$.notification_url"))
                .withRequestBody(matchingJsonPath("$.back_urls.success")));
    }

    @Test
    @DisplayName("sem init_point usa o sandbox_init_point; sem URLs opcionais não as envia")
    void preferenciaMinima() {
        gateway = criar(" ", null);
        mp.stubFor(post("/checkout/preferences").willReturn(okJson("{\"id\":\"p\",\"sandbox_init_point\":\"https://mp/sandbox\"}")));

        assertThat(gateway.criarCobranca(orcamento).linkPagamento()).isEqualTo("https://mp/sandbox");
        mp.verify(postRequestedFor(urlEqualTo("/checkout/preferences"))
                .withRequestBody(notContaining("notification_url"))
                .withRequestBody(notContaining("back_urls")));
    }

    @Test
    @DisplayName("consulta o pagamento e traduz o status")
    void consulta() {
        mp.stubFor(get("/v1/payments/1").willReturn(okJson(
                "{\"id\":1,\"status\":\"approved\",\"status_detail\":\"accredited\",\"transaction_amount\":350.0,\"external_reference\":\"ref\"}")));
        mp.stubFor(get("/v1/payments/2").willReturn(okJson("{\"id\":2,\"status\":\"rejected\"}")));
        mp.stubFor(get("/v1/payments/3").willReturn(okJson("{\"id\":3,\"status\":\"in_process\"}")));
        mp.stubFor(get("/v1/payments/4").willReturn(okJson("{\"id\":4}")));

        PagamentoGateway aprovado = gateway.consultarPagamento("1");
        assertThat(aprovado.situacao()).isEqualTo(SituacaoPagamento.APROVADO);
        assertThat(aprovado.valor()).isEqualByComparingTo("350");
        assertThat(aprovado.referenciaExterna()).isEqualTo("ref");
        assertThat(aprovado.detalhe()).isEqualTo("accredited");
        assertThat(gateway.consultarPagamento("2").situacao()).isEqualTo(SituacaoPagamento.RECUSADO);
        assertThat(gateway.consultarPagamento("3").situacao()).isEqualTo(SituacaoPagamento.PENDENTE);
        assertThat(gateway.consultarPagamento("4").valor()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("estorna com chave de idempotência")
    void estorno() {
        mp.stubFor(post("/v1/payments/1/refunds").willReturn(okJson("{\"id\":99,\"status\":\"approved\"}")));

        gateway.estornar("1");

        mp.verify(postRequestedFor(urlEqualTo("/v1/payments/1/refunds"))
                .withHeader("X-Idempotency-Key", equalTo("refund-1")));
    }

    @Test
    @DisplayName("erro da API vira GatewayPagamentoException")
    void erro() {
        mp.stubFor(get("/v1/payments/5").willReturn(serverError()));
        assertThatThrownBy(() -> gateway.consultarPagamento("5")).isInstanceOf(GatewayPagamentoException.class);
    }
}
