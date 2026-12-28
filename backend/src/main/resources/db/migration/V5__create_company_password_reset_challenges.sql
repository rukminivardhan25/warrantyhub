ALTER TABLE companies
    ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE company_password_reset_challenges (
    reset_request_id CHAR(36) NOT NULL,
    company_id BIGINT NOT NULL,
    email VARCHAR(150) NOT NULL,
    otp_hmac BINARY(32),
    otp_expires_at DATETIME(6),
    failed_attempts INT NOT NULL DEFAULT 0,
    locked_until DATETIME(6),
    resend_available_at DATETIME(6),
    status VARCHAR(20) NOT NULL,
    otp_verified_at DATETIME(6),
    reset_token_hmac BINARY(32),
    reset_token_expires_at DATETIME(6),
    completed_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (reset_request_id),
    CONSTRAINT fk_password_reset_company
        FOREIGN KEY (company_id) REFERENCES companies(company_id)
        ON DELETE CASCADE,
    INDEX idx_password_reset_company_status (company_id, status),
    INDEX idx_password_reset_email_created (email, created_at)
) ENGINE=InnoDB;
