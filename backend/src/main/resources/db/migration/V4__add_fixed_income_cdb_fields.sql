-- Campos opcionais para ativos e lancamentos de Renda Fixa pos-fixada (CDB atrelado ao CDI)
ALTER TABLE assets
    ALTER COLUMN ticker TYPE VARCHAR(40),
    ADD COLUMN IF NOT EXISTS issuer VARCHAR(150),
    ADD COLUMN IF NOT EXISTS cdi_percentage NUMERIC(8, 2),
    ADD COLUMN IF NOT EXISTS purchase_date DATE,
    ADD COLUMN IF NOT EXISTS invested_amount NUMERIC(19, 4);

ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS issuer VARCHAR(150),
    ADD COLUMN IF NOT EXISTS cdi_percentage NUMERIC(8, 2),
    ADD COLUMN IF NOT EXISTS purchase_date DATE,
    ADD COLUMN IF NOT EXISTS invested_amount NUMERIC(19, 4);
