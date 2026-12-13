package com.fiap.billing.application.exceptions;

public class GatewayPagamentoException extends RuntimeException {
    public GatewayPagamentoException(String message, Throwable cause) {
        super(message, cause);
    }
}
