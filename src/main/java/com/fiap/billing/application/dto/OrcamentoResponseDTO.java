package com.fiap.billing.application.dto;

import com.fiap.billing.domain.model.ItemOrcamento;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.StatusOrcamento;
import com.fiap.billing.domain.model.TipoOrcamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record OrcamentoResponseDTO(
        UUID id,
        Long osId,
        TipoOrcamento tipo,
        StatusOrcamento status,
        List<ItemOrcamento> itens,
        BigDecimal valorTotal,
        String linkPagamento,
        String motivo,
        LocalDateTime criadoEm,
        LocalDateTime atualizadoEm
) {
    public static OrcamentoResponseDTO from(Orcamento o) {
        return new OrcamentoResponseDTO(o.getId(), o.getOsId(), o.getTipo(), o.getStatus(), List.copyOf(o.getItens()),
                o.getValorTotal(), o.getLinkPagamento(), o.getMotivo(), o.getCriadoEm(), o.getAtualizadoEm());
    }
}
