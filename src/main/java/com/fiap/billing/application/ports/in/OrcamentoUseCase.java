package com.fiap.billing.application.ports.in;

import com.fiap.billing.application.dto.OrcamentoResponseDTO;
import com.fiap.billing.application.dto.SolicitanteDTO;

import java.util.List;
import java.util.UUID;

public interface OrcamentoUseCase {
    OrcamentoResponseDTO buscar(UUID id, SolicitanteDTO solicitante);

    List<OrcamentoResponseDTO> listarPorOs(Long osId);

    OrcamentoResponseDTO aprovar(UUID id, SolicitanteDTO solicitante);

    OrcamentoResponseDTO recusar(UUID id, String motivo, SolicitanteDTO solicitante);
}
