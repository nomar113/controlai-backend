-- Responsavel por gasto e divisao de contas no grupo (prd-divisao-de-gastos).
-- responsible_user_id NULL = Compartilhado. Sem backfill: compras existentes viram Compartilhadas (RF1.9).
-- installments nao ganha coluna: a parcela sempre usa o responsavel da compra de origem (RF1.3).
ALTER TABLE payment_notifications
    ADD COLUMN responsible_user_id BIGINT NULL,
    ADD CONSTRAINT fk_pn_responsible_user FOREIGN KEY (responsible_user_id) REFERENCES users (id),
    ADD INDEX idx_pn_group_responsible (group_id, responsible_user_id);

ALTER TABLE purchase_invoices
    ADD COLUMN responsible_user_id BIGINT NULL,
    ADD CONSTRAINT fk_pi_responsible_user FOREIGN KEY (responsible_user_id) REFERENCES users (id),
    ADD INDEX idx_pi_group_responsible (group_id, responsible_user_id);

-- default_responsible_user_id NULL = Compartilhado (RF2.1).
-- payer_user_id NULL = membro mais antigo do grupo, resolvido na leitura (RF4.2).
ALTER TABLE payment_methods
    ADD COLUMN default_responsible_user_id BIGINT NULL,
    ADD COLUMN payer_user_id BIGINT NULL,
    ADD CONSTRAINT fk_pm_default_responsible_user FOREIGN KEY (default_responsible_user_id) REFERENCES users (id),
    ADD CONSTRAINT fk_pm_payer_user FOREIGN KEY (payer_user_id) REFERENCES users (id);

-- Sem linhas para o grupo = partes iguais (RF3.2). Quando existe, ha uma linha por membro e a soma e 100.
CREATE TABLE group_split_shares (
    group_id   BIGINT        NOT NULL,
    user_id    BIGINT        NOT NULL,
    percentage DECIMAL(5, 2) NOT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (group_id, user_id),
    CONSTRAINT fk_gss_group FOREIGN KEY (group_id) REFERENCES `groups` (id),
    CONSTRAINT fk_gss_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_gss_percentage CHECK (percentage >= 0 AND percentage <= 100)
);
