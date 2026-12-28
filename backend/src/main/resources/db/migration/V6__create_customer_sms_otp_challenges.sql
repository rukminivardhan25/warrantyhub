CREATE TABLE pending_customer_registrations (
    registration_request_id CHAR(36) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    email VARCHAR(150),
    house_number VARCHAR(100) NOT NULL,
    street VARCHAR(150) NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    pin_code VARCHAR(10) NOT NULL,
    country VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6),
    PRIMARY KEY (registration_request_id),
    INDEX idx_pending_customer_mobile_status (mobile_number, status)
) ENGINE=InnoDB;

CREATE TABLE customer_otp_challenges (
    challenge_id CHAR(36) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    active_mobile_number VARCHAR(20),
    purpose VARCHAR(30) NOT NULL,
    registration_request_id CHAR(36),
    provider_request_id VARCHAR(100),
    otp_expires_at DATETIME(6),
    failed_attempts INT NOT NULL DEFAULT 0,
    resend_available_at DATETIME(6),
    resend_count INT NOT NULL DEFAULT 0,
    locked_until DATETIME(6),
    status VARCHAR(20) NOT NULL,
    verified_at DATETIME(6),
    completed_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (challenge_id),
    CONSTRAINT fk_customer_otp_pending_registration
        FOREIGN KEY (registration_request_id)
        REFERENCES pending_customer_registrations(registration_request_id)
        ON DELETE CASCADE,
    UNIQUE INDEX uq_customer_otp_active_mobile (active_mobile_number),
    INDEX idx_customer_otp_mobile_purpose_status
        (mobile_number, purpose, status),
    INDEX idx_customer_otp_expiry (status, otp_expires_at)
) ENGINE=InnoDB;
