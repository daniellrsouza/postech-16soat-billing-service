package com.fiap.billing.adapters.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.in.ProcessarComandoBillingUseCase;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Consome a fila {@code billing-commands}. Erro devolve a mensagem à fila; depois do limite vai para a DLQ. */
@Component
@ConditionalOnProperty(name = "app.saga.mensageria", havingValue = "aws", matchIfMissing = true)
public class BillingComandosListener {

    private static final Logger log = LoggerFactory.getLogger(BillingComandosListener.class);

    private final ProcessarComandoBillingUseCase processarComando;
    private final ObjectMapper objectMapper;

    public BillingComandosListener(ProcessarComandoBillingUseCase processarComando, ObjectMapper objectMapper) {
        this.processarComando = processarComando;
        this.objectMapper = objectMapper;
    }

    @SqsListener("${app.saga.fila-comandos}")
    public void receber(String corpo) throws Exception {
        MensagemSaga comando = objectMapper.readValue(corpo, MensagemSaga.class);
        if (comando.correlationId() != null) {
            MDC.put("correlationId", comando.correlationId());
        }
        try {
            log.info("Comando da saga recebido | {} | OS {}", comando.tipo(), comando.osId());
            processarComando.processar(comando);
        } finally {
            MDC.remove("correlationId");
        }
    }
}
