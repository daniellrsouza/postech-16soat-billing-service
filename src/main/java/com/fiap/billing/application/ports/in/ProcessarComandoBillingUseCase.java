package com.fiap.billing.application.ports.in;

import com.fiap.billing.application.dto.MensagemSaga;

public interface ProcessarComandoBillingUseCase {
    void processar(MensagemSaga comando);
}
