package com.fiap.billing.adapters.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PagamentoJpaRepository extends JpaRepository<PagamentoJpaEntity, UUID> {
    List<PagamentoJpaEntity> findByOsIdOrderByCriadoEmAsc(Long osId);

    Optional<PagamentoJpaEntity> findByGatewayPagamentoId(String gatewayPagamentoId);
}
