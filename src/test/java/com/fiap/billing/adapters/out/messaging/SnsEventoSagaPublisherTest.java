package com.fiap.billing.adapters.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fiap.billing.application.dto.MensagemSaga;
import io.awspring.cloud.sns.core.SnsTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.Message;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("SnsEventoSagaPublisher")
class SnsEventoSagaPublisherTest {

    private final SnsTemplate sns = mock(SnsTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("publica JSON no tópico com tipo e correlationId como atributos")
    void publica() throws Exception {
        new SnsEventoSagaPublisher(sns, mapper, "billing-events")
                .publicar(MensagemSaga.evento("OrcamentoGerado", UUID.randomUUID(), 1L, "c-1", Map.of("valorTotal", 10)));

        ArgumentCaptor<Message<String>> captor = ArgumentCaptor.forClass(Message.class);
        verify(sns).send(eq("billing-events"), captor.capture());
        Message<String> msg = captor.getValue();
        assertThat(msg.getHeaders()).containsEntry("tipo", "OrcamentoGerado").containsEntry("correlationId", "c-1");
        assertThat(mapper.readTree(msg.getPayload()).get("tipo").asText()).isEqualTo("OrcamentoGerado");
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("sem correlationId não manda o atributo")
    void semCorrelation() {
        new SnsEventoSagaPublisher(sns, mapper, "t").publicar(MensagemSaga.evento("X", null, 1L, null, null));
        ArgumentCaptor<Message<String>> captor = ArgumentCaptor.forClass(Message.class);
        verify(sns).send(eq("t"), captor.capture());
        assertThat(captor.getValue().getHeaders()).doesNotContainKey("correlationId");
    }

    @Test
    @DisplayName("falha de serialização não publica")
    void falha() throws Exception {
        ObjectMapper quebrado = mock(ObjectMapper.class);
        when(quebrado.writeValueAsString(any())).thenThrow(new JsonProcessingException("x") { });
        SnsEventoSagaPublisher publisher = new SnsEventoSagaPublisher(sns, quebrado, "t");
        assertThatThrownBy(() -> publisher.publicar(MensagemSaga.evento("X", null, 1L, null, null)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(sns);
    }
}
