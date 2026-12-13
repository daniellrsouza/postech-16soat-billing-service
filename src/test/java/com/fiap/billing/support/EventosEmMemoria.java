package com.fiap.billing.support;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Publisher de testes: guarda os eventos em vez de mandar para o SNS. */
@Component
@ConditionalOnProperty(name = "app.saga.mensageria", havingValue = "memoria")
public class EventosEmMemoria implements EventoSagaPublisherPort {

    private final List<MensagemSaga> eventos = new CopyOnWriteArrayList<>();

    @Override
    public void publicar(MensagemSaga evento) {
        eventos.add(evento);
    }

    public List<MensagemSaga> daOs(Long osId) {
        return eventos.stream().filter(e -> osId.equals(e.osId())).toList();
    }

    public void limpar() {
        eventos.clear();
    }
}
