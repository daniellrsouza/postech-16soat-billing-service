package com.fiap.billing.adapters.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrcamentoJpaRepository extends JpaRepository<OrcamentoJpaEntity, UUID> {
    List<OrcamentoJpaEntity> findByOsIdOrderByCriadoEmAsc(Long osId);
}
