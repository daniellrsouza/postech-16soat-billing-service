package com.fiap.billing.adapters.out.persistence;

import com.fiap.billing.domain.model.StatusOrcamento;
import com.fiap.billing.domain.model.TipoOrcamento;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orcamentos")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrcamentoJpaEntity {

    @Id
    private UUID id;

    @Column(name = "os_id", nullable = false)
    private Long osId;

    @Column(name = "saga_id")
    private UUID sagaId;

    @Column(name = "correlation_id", length = 128)
    private String correlationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoOrcamento tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusOrcamento status;

    @Column(name = "cliente_id")
    private UUID clienteId;

    @Column(name = "email_cliente")
    private String emailCliente;

    @Column(name = "nome_cliente")
    private String nomeCliente;

    @Column(name = "valor_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorTotal;

    @Column(name = "preferencia_id", length = 100)
    private String preferenciaId;

    @Column(name = "link_pagamento", length = 500)
    private String linkPagamento;

    @Column(length = 500)
    private String motivo;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Builder.Default
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "orcamento_itens", joinColumns = @JoinColumn(name = "orcamento_id"))
    @OrderColumn(name = "ordem")
    private List<ItemOrcamentoEmbeddable> itens = new ArrayList<>();
}
