package com.fiap.billing.adapters.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.billing.adapters.out.pagamento.GatewayPagamentoSimulado;
import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.in.ProcessarComandoBillingUseCase;
import com.fiap.billing.support.EventosEmMemoria;
import com.fiap.billing.support.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fluxo do billing de ponta a ponta no serviço: comando da saga, API REST, pagamento e compensação. */
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("billing-service: fluxo com PostgreSQL real")
class FluxoBillingTest extends PostgresTestBase {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private ProcessarComandoBillingUseCase comandos;
    @Autowired private EventosEmMemoria eventos;
    @Autowired private GatewayPagamentoSimulado gatewaySimulado;

    private final UUID sagaId = UUID.randomUUID();
    private long osId;

    @BeforeEach
    void setUp() {
        osId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L);
        eventos.limpar();
    }

    private static JwtRequestPostProcessor cliente(String email) {
        return jwt().jwt(j -> j.subject(email).claim("role", "CLIENTE"))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENTE"));
    }

    private static JwtRequestPostProcessor funcionario() {
        return jwt().jwt(j -> j.subject("func@oficina.com").claim("role", "FUNCIONARIO"))
                .authorities(new SimpleGrantedAuthority("ROLE_FUNCIONARIO"));
    }

    private void comando(String tipo, Map<String, Object> dados) {
        comandos.processar(new MensagemSaga(UUID.randomUUID().toString(), tipo, sagaId, osId, "corr-it", Instant.now(), dados));
    }

    private String gerarOrcamento(String tipo) {
        comando(GERAR_ORCAMENTO, Map.of("tipo", tipo, "emailCliente", "ana@email.com", "itens", List.of(
                Map.of("tipo", "SERVICO", "itemId", "s1", "descricao", "Troca de pastilhas", "quantidade", 1, "precoUnitario", 150),
                Map.of("tipo", "PECA", "itemId", "p1", "descricao", "Pastilha", "quantidade", 2, "precoUnitario", 100))));
        List<MensagemSaga> gerados = eventos.daOs(osId).stream().filter(e -> ORCAMENTO_GERADO.equals(e.tipo())).toList();
        return gerados.get(gerados.size() - 1).texto("orcamentoId");
    }

    private List<String> tiposPublicados() {
        return eventos.daOs(osId).stream().map(MensagemSaga::tipo).toList();
    }

    @Test
    @DisplayName("gera, cliente aprova, paga no Mercado Pago (simulado) e a saga recebe PagamentoConfirmado")
    void fluxoCompleto() throws Exception {
        String id = gerarOrcamento("INICIAL");

        mvc.perform(get("/api/v1/orcamentos/{id}", id).with(cliente("ana@email.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.valorTotal").value(350.0))
                .andExpect(jsonPath("$.itens.length()").value(2));

        mvc.perform(post("/api/v1/orcamentos/{id}/aprovar", id).with(cliente("ana@email.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.linkPagamento").exists());

        mvc.perform(post("/api/v1/pagamentos/simulador").param("orcamentoId", id).with(cliente("ana@email.com")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/orcamentos").param("osId", String.valueOf(osId)).with(funcionario()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PAGO"));

        assertThat(tiposPublicados()).containsExactly(ORCAMENTO_GERADO, ORCAMENTO_APROVADO, PAGAMENTO_CONFIRMADO);
        MensagemSaga confirmado = eventos.daOs(osId).get(2);
        assertThat(MensagemSaga.decimal(confirmado.dados().get("valor"))).isEqualByComparingTo("350");
        assertThat(confirmado.correlationId()).isEqualTo("corr-it");

        comando(ESTORNAR_PAGAMENTOS, Map.of("motivo", "falha no reparo"));
        MensagemSaga estorno = eventos.daOs(osId).get(3);
        assertThat(estorno.tipo()).isEqualTo(PAGAMENTOS_ESTORNADOS);
        assertThat(MensagemSaga.decimal(estorno.dados().get("valor"))).isEqualByComparingTo("350");
    }

    @Test
    @DisplayName("webhook: pagamento recusado vira PagamentoRecusado; notificação repetida é ignorada")
    void webhookRecusado() throws Exception {
        String id = gerarOrcamento("ADICIONAL");
        mvc.perform(post("/api/v1/orcamentos/{id}/aprovar", id).with(funcionario())).andExpect(status().isOk());
        String pagamentoId = gatewaySimulado.simular(UUID.fromString(id), new BigDecimal("350.00"), false);

        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/public/pagamentos/webhook").param("type", "payment").param("data.id", pagamentoId))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/public/pagamentos/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"merchant_order\",\"data\":{\"id\":\"1\"}}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/public/pagamentos/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"payment\",\"data\":{\"id\":\"" + pagamentoId + "\"}}"))
                .andExpect(status().isOk());

        assertThat(tiposPublicados()).containsExactly(ORCAMENTO_GERADO, ORCAMENTO_APROVADO, PAGAMENTO_RECUSADO);
    }

    @Test
    @DisplayName("cliente recusa; outro cliente não acessa; compensação cancela os abertos")
    void recusaEAcesso() throws Exception {
        String id = gerarOrcamento("INICIAL");

        mvc.perform(get("/api/v1/orcamentos/{id}", id).with(cliente("bob@email.com")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/orcamentos").param("osId", "1").with(cliente("ana@email.com")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/orcamentos/{id}", UUID.randomUUID()).with(funcionario()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/orcamentos/{id}", "nao-e-uuid").with(funcionario()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/orcamentos/{id}", id)).andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/orcamentos/{id}/recusar", id).with(cliente("ana@email.com"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"vou pensar\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"));
        mvc.perform(post("/api/v1/orcamentos/{id}/aprovar", id).with(cliente("ana@email.com")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/orcamentos/{id}/recusar", id).with(cliente("ana@email.com"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());

        String outro = gerarOrcamento("ADICIONAL");
        comando(CANCELAR_ORCAMENTO, Map.of("motivo", "OS cancelada"));
        JsonNode cancelado = mapper.readTree(mvc.perform(get("/api/v1/orcamentos/{id}", outro).with(funcionario()))
                .andReturn().getResponse().getContentAsString());
        assertThat(cancelado.get("status").asText()).isEqualTo("CANCELADO");
        assertThat(tiposPublicados()).contains(ORCAMENTO_RECUSADO, ORCAMENTO_CANCELADO);
    }

    @Test
    @DisplayName("comando repetido (mesmo messageId) gera um orçamento só")
    void idempotencia() {
        MensagemSaga m = new MensagemSaga("repetida-" + osId, GERAR_ORCAMENTO, sagaId, osId, null, Instant.now(), Map.of());
        comandos.processar(m);
        comandos.processar(m);
        assertThat(tiposPublicados()).containsExactly(ORCAMENTO_GERADO);
    }
}
