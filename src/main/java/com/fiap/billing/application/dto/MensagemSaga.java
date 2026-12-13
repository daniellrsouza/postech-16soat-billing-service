package com.fiap.billing.application.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Envelope das mensagens da saga (SAGA_CONTRATOS.md), igual para comandos e eventos. */
public record MensagemSaga(
        String messageId,
        String tipo,
        UUID sagaId,
        Long osId,
        String correlationId,
        Instant ocorridoEm,
        Map<String, Object> dados
) {

    /** Evento em resposta a uma saga: novo messageId, mesma saga/OS/correlationId. */
    public static MensagemSaga evento(String tipo, UUID sagaId, Long osId, String correlationId, Map<String, Object> dados) {
        return new MensagemSaga(UUID.randomUUID().toString(), tipo, sagaId, osId, correlationId, Instant.now(),
                dados != null ? dados : Map.of());
    }

    public Map<String, Object> dados() {
        return dados != null ? dados : Map.of();
    }

    public String texto(String chave) {
        Object valor = dados().get(chave);
        return valor != null ? valor.toString() : null;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> itens() {
        Object valor = dados().get("itens");
        return valor instanceof List<?> lista ? (List<Map<String, Object>>) lista : List.of();
    }

    public static BigDecimal decimal(Object valor) {
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        return valor instanceof BigDecimal b ? b : new BigDecimal(valor.toString());
    }
}
