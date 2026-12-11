-- V6__create_dividends_history.sql
-- Agenda e histórico dedicado de proventos (recebidos e provisionados)

CREATE TABLE IF NOT EXISTS dividends_history (
    id              BIGSERIAL PRIMARY KEY,
    ticker          VARCHAR(40)    NOT NULL,
    asset_class     VARCHAR(30)    NOT NULL,
    dividend_type   VARCHAR(20)    NOT NULL,
    amount_brl      NUMERIC(19, 4) NOT NULL,
    original_amount NUMERIC(19, 4) NOT NULL,
    currency        VARCHAR(10)    NOT NULL,
    payment_date    DATE           NOT NULL,
    competence      VARCHAR(7)     NOT NULL,
    status          VARCHAR(20)    NOT NULL DEFAULT 'RECEIVED',
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_dividends_competence ON dividends_history (competence);
CREATE INDEX IF NOT EXISTS idx_dividends_competence_status ON dividends_history (competence, status);
CREATE INDEX IF NOT EXISTS idx_dividends_ticker ON dividends_history (ticker);
