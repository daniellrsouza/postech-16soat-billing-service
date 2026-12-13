package com.fiap.billing.adapters.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "mensagens_processadas")
@Getter
@NoArgsConstructor
public class MensagemProcessadaJpaEntity {

    @Id
    @Column(name = "message_id", length = 64)
    private String messageId;

    @Column(name = "processada_em", nullable = false)
    private LocalDateTime processadaEm;
}
