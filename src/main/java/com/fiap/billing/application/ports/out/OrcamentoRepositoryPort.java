package com.fiap.billing.application.ports.out;

import com.fiap.billing.domain.model.Orcamento;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrcamentoRepositoryPort {
    Orcamento salvar(Orcamento orcamento);

    Optional<Orcamento> buscarPorId(UUID id);

    List<Orcamento> listarPorOs(Long osId);
}
