package com.fiap.billing.adapters.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import io.awspring.cloud.sns.core.SnsTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

/**
 * Publica os eventos do billing no tópico SNS {@code billing-events} (ADR-014). O corpo vai
 * como JSON puro; tipo e correlationId vão também como atributos da mensagem.
 */
@Component
@ConditionalOnProperty(name = "app.saga.mensageria", havingValue = "aws", matchIfMissing = true)
public class SnsEventoSagaPublisher implements EventoSagaPublisherPort {

    private static final Logger log = LoggerFactory.getLogger(SnsEventoSagaPublisher.class);

    private final SnsTemplate snsTemplate;
    private final ObjectMapper objectMapper;
    private final String topico;

    public SnsEventoSagaPublisher(SnsTemplate snsTemplate, ObjectMapper objectMapper,
                                  @Value("${app.saga.topico-eventos}") String topico) {
        this.snsTemplate = snsTemplate;
        this.objectMapper = objectMapper;
        this.topico = topico;
    }

    @Override
    public void publicar(MensagemSaga evento) {
        MessageBuilder<String> mensagem = MessageBuilder.withPayload(serializar(evento))
                .setHeader("tipo", evento.tipo());
        if (evento.correlationId() != null) {
            mensagem.setHeader("correlationId", evento.correlationId());
        }
        snsTemplate.send(topico, mensagem.build());
        log.info("Evento da saga publicado | {} -> {} | OS {}", evento.tipo(), topico, evento.osId());
    }

    private String serializar(MensagemSaga evento) {
        try {
            return objectMapper.writeValueAsString(evento);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar evento " + evento.tipo(), e);
        }
    }
}
