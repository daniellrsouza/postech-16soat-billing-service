package com.fiap.billing.application.ports.out;

import com.fiap.billing.domain.model.Pagamento;

import java.util.List;
import java.util.Optional;

public interface PagamentoRepositoryPort {
    Pagamento salvar(Pagamento pagamento);

    List<Pagamento> listarPagamentosDaOs(Long osId);

    Optional<Pagamento> buscarPorGatewayId(String gatewayPagamentoId);
}
