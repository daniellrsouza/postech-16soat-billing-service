-- V1__billing_inicial.sql
-- billing-service (Fase 4): orçamentos, itens, pagamentos do Mercado Pago e idempotência da saga.
-- Banco próprio do serviço (D5: mesmo RDS, database e usuário por serviço).

CREATE TABLE IF NOT EXISTS orcamentos (
    id UUID PRIMARY KEY,
    os_id BIGINT NOT NULL,
    saga_id UUID NULL,
    correlation_id VARCHAR(128) NULL,
    tipo VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    cliente_id UUID NULL,
    email_cliente VARCHAR(255) NULL,
    nome_cliente VARCHAR(255) NULL,
    valor_total NUMERIC(12, 2) NOT NULL DEFAULT 0,
    preferencia_id VARCHAR(100) NULL,
    link_pagamento VARCHAR(500) NULL,
    motivo VARCHAR(500) NULL,
    criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_orcamento_tipo CHECK (tipo IN ('INICIAL', 'ADICIONAL')),
    CONSTRAINT ck_orcamento_status CHECK (status IN ('PENDENTE', 'APROVADO', 'RECUSADO', 'PAGO',
        'PAGAMENTO_RECUSADO', 'CANCELADO', 'ESTORNADO')),
    CONSTRAINT ck_orcamento_valor CHECK (valor_total >= 0)
);

CREATE INDEX IF NOT EXISTS idx_orcamentos_os ON orcamentos (os_id);

CREATE TABLE IF NOT EXISTS orcamento_itens (
    orcamento_id UUID NOT NULL,
    ordem INTEGER NOT NULL,
    tipo VARCHAR(10) NOT NULL,
    item_id VARCHAR(64) NULL,
    descricao VARCHAR(255) NULL,
    quantidade INTEGER NOT NULL,
    preco_unitario NUMERIC(12, 2) NOT NULL,

    PRIMARY KEY (orcamento_id, ordem),
    CONSTRAINT fk_itens_orcamento FOREIGN KEY (orcamento_id) REFERENCES orcamentos(id) ON DELETE CASCADE,
    CONSTRAINT ck_item_tipo CHECK (tipo IN ('SERVICO', 'PECA')),
    CONSTRAINT ck_item_quantidade CHECK (quantidade > 0),
    CONSTRAINT ck_item_preco CHECK (preco_unitario >= 0)
);

CREATE TABLE IF NOT EXISTS pagamentos (
    id UUID PRIMARY KEY,
    orcamento_id UUID NOT NULL,
    os_id BIGINT NOT NULL,
    gateway_pagamento_id VARCHAR(64) NOT NULL UNIQUE,
    valor NUMERIC(12, 2) NOT NULL,
    status VARCHAR(20) NOT NULL,
    detalhe VARCHAR(500) NULL,
    criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_pagamentos_orcamento FOREIGN KEY (orcamento_id) REFERENCES orcamentos(id),
    CONSTRAINT ck_pagamento_status CHECK (status IN ('APROVADO', 'RECUSADO', 'ESTORNADO'))
);

CREATE INDEX IF NOT EXISTS idx_pagamentos_os ON pagamentos (os_id);

CREATE TABLE IF NOT EXISTS mensagens_processadas (
    message_id VARCHAR(64) PRIMARY KEY,
    processada_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
