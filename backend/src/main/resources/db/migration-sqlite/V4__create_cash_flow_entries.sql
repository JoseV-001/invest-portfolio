-- V4__create_cash_flow_entries.sql
-- Módulo de Fluxo Mensal, Controle de Assinaturas, Parcelamentos e Alertas de Orçamento (SQLite)

CREATE TABLE IF NOT EXISTS cash_flow_entries (
    id                   INTEGER PRIMARY KEY AUTOINCREMENT,
    competence           VARCHAR(7)     NOT NULL,
    description          VARCHAR(160)   NOT NULL,
    category             VARCHAR(60)    NOT NULL,
    entry_type           VARCHAR(30)    NOT NULL,
    amount               NUMERIC(19, 4) NOT NULL,
    entry_date           DATE           NOT NULL,
    due_day              INTEGER,
    status               VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    recurring            BOOLEAN        NOT NULL DEFAULT 0,
    active_recurrence    BOOLEAN        NOT NULL DEFAULT 0,
    installment_group_id VARCHAR(36),
    installment_number   INTEGER,
    total_installments   INTEGER,
    created_at           TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_cash_flow_competence ON cash_flow_entries (competence);
CREATE INDEX IF NOT EXISTS idx_cash_flow_competence_type ON cash_flow_entries (competence, entry_type);
CREATE INDEX IF NOT EXISTS idx_cash_flow_installment_group ON cash_flow_entries (installment_group_id);
