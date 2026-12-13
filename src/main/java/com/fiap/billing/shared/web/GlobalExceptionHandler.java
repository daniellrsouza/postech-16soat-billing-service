package com.fiap.billing.shared.web;

import com.fiap.billing.application.exceptions.GatewayPagamentoException;
import com.fiap.billing.application.exceptions.AcessoNegadoException;
import com.fiap.billing.application.exceptions.OrcamentoNaoEncontradoException;
import com.fiap.billing.domain.exceptions.OrcamentoStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(OrcamentoNaoEncontradoException.class)
    public ResponseEntity<ApiErrorResponse> naoEncontrado(OrcamentoNaoEncontradoException e) {
        return erro(HttpStatus.NOT_FOUND, "ORCAMENTO_NAO_ENCONTRADO", e.getMessage(), List.of());
    }

    @ExceptionHandler({AcessoNegadoException.class, AccessDeniedException.class})
    public ResponseEntity<ApiErrorResponse> acessoNegado(RuntimeException e) {
        return erro(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", e.getMessage(), List.of());
    }

    @ExceptionHandler(OrcamentoStatusException.class)
    public ResponseEntity<ApiErrorResponse> conflito(OrcamentoStatusException e) {
        return erro(HttpStatus.CONFLICT, "STATUS_INVALIDO", e.getMessage(), List.of());
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> requisicaoInvalida(RuntimeException e) {
        return erro(HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA", e.getMessage(), List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> validacao(MethodArgumentNotValidException e) {
        List<String> detalhes = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage()).toList();
        return erro(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Existem campos inválidos na requisição.", detalhes);
    }

    @ExceptionHandler(GatewayPagamentoException.class)
    public ResponseEntity<ApiErrorResponse> gateway(GatewayPagamentoException e) {
        log.error("Falha no gateway de pagamento: {}", e.getMessage());
        return erro(HttpStatus.BAD_GATEWAY, "GATEWAY_PAGAMENTO", "Mercado Pago indisponível. Tente novamente.", List.of());
    }

    private static ResponseEntity<ApiErrorResponse> erro(HttpStatus status, String codigo, String mensagem,
                                                         List<String> detalhes) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), codigo, mensagem, detalhes));
    }
}
