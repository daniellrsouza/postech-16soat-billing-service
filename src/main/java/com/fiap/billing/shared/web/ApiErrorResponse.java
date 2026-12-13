package com.fiap.billing.shared.web;

import java.time.LocalDateTime;
import java.util.List;

public record ApiErrorResponse(LocalDateTime timestamp, int status, String error, String code, String message,
                               List<String> details) {
}
