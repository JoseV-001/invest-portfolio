-- Campos opcionais para ativos e lancamentos de Renda Fixa pos-fixada (CDB atrelado ao CDI)
ALTER TABLE assets ADD COLUMN issuer VARCHAR(150);
ALTER TABLE assets ADD COLUMN cdi_percentage NUMERIC(8, 2);
ALTER TABLE assets ADD COLUMN purchase_date DATE;
ALTER TABLE assets ADD COLUMN invested_amount NUMERIC(19, 4);

ALTER TABLE transactions ADD COLUMN issuer VARCHAR(150);
ALTER TABLE transactions ADD COLUMN cdi_percentage NUMERIC(8, 2);
ALTER TABLE transactions ADD COLUMN purchase_date DATE;
ALTER TABLE transactions ADD COLUMN invested_amount NUMERIC(19, 4);
