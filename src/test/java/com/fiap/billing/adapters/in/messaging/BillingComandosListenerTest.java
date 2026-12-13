package com.fiap.billing.adapters.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.in.ProcessarComandoBillingUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("BillingComandosListener")
class BillingComandosListenerTest {

    private final ProcessarComandoBillingUseCase useCase = mock(ProcessarComandoBillingUseCase.class);
    private final BillingComandosListener listener =
            new BillingComandosListener(useCase, new ObjectMapper().registerModule(new JavaTimeModule()));

    @Test
    @DisplayName("lê o envelope e processa com o correlationId no MDC")
    void processa() throws Exception {
        doAnswer(i -> {
            assertThat(MDC.get("correlationId")).isEqualTo("c-9");
            return null;
        }).when(useCase).processar(any());

        listener.receber("{\"messageId\":\"m\",\"tipo\":\"GerarOrcamento\",\"osId\":3,\"correlationId\":\"c-9\","
                + "\"ocorridoEm\":\"2026-12-13T10:00:00Z\",\"dados\":{\"tipo\":\"INICIAL\"}}");

        ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(useCase).processar(captor.capture());
        assertThat(captor.getValue().texto("tipo")).isEqualTo("INICIAL");
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    @DisplayName("sem correlationId e com JSON inválido")
    void bordas() throws Exception {
        listener.receber("{\"messageId\":\"m\",\"tipo\":\"CancelarOrcamento\",\"osId\":3}");
        verify(useCase).processar(any());
        assertThatThrownBy(() -> listener.receber("{")).isInstanceOf(Exception.class);
    }
}
