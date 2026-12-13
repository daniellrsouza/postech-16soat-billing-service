package com.fiap.billing.application.dto;

/** Quem chamou a API: subject do JWT e se é da oficina (ADMIN/FUNCIONARIO). */
public record SolicitanteDTO(String subject, boolean oficina) {
}
