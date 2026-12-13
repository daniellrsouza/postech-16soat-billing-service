package com.fiap.billing.application.dto;

import jakarta.validation.constraints.Size;

public record RecusarOrcamentoRequestDTO(@Size(max = 500) String motivo) {
}
