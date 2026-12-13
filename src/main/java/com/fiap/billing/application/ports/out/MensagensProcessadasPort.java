package com.fiap.billing.application.ports.out;

/** Idempotência do consumidor (entrega at-least-once do SQS). */
public interface MensagensProcessadasPort {
    /** @return true se o messageId é novo e foi registrado agora */
    boolean registrarSeNova(String messageId);
}
