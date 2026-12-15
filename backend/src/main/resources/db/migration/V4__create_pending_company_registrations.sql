CREATE TABLE pending_company_registrations (
    registration_id CHAR(36) NOT NULL,
    company_name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NOT NULL,
    contact_number VARCHAR(20),
    otp_hmac BINARY(32),
    otp_expires_at DATETIME(6),
    failed_attempts INT NOT NULL DEFAULT 0,
    resend_available_at DATETIME(6),
    locked_until DATETIME(6),
    client_id VARCHAR(100) NOT NULL,
    client_ip VARCHAR(45) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    verified_at DATETIME(6),
    completed_at DATETIME(6),
    status VARCHAR(20) NOT NULL,
    PRIMARY KEY (registration_id),
    INDEX idx_pending_company_email_client_status (email, client_id, status),
    INDEX idx_pending_company_created_at (created_at)
) ENGINE=InnoDB;

CREATE TABLE company_registration_rate_limits (
    bucket_key CHAR(64) NOT NULL,
    window_started_at DATETIME(6) NOT NULL,
    request_count INT NOT NULL,
    PRIMARY KEY (bucket_key),
    INDEX idx_company_registration_rate_window (window_started_at)
) ENGINE=InnoDB;
