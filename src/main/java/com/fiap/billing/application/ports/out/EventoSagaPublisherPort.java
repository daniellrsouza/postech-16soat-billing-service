package com.fiap.billing.application.ports.out;

import com.fiap.billing.application.dto.MensagemSaga;

/** Publica os eventos do billing no tópico SNS billing-events. */
public interface EventoSagaPublisherPort {
    void publicar(MensagemSaga evento);
}
