CREATE TABLE respostas_pendentes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    correlation_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(255) NOT NULL,
    texto MEDIUMTEXT NOT NULL,
    erro BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_respostas_pendentes_correlation_id (correlation_id),
    KEY idx_respostas_pendentes_user_created (user_id, created_at),
    KEY idx_respostas_pendentes_expiry (expires_at)
);
