ALTER TABLE customers
    ADD COLUMN password_hash VARCHAR(255) NULL,
    ADD COLUMN updated_at DATETIME(6) NULL;

UPDATE customers
SET email = LOWER(TRIM(email))
WHERE email IS NOT NULL;

UPDATE customers
SET updated_at = COALESCE(created_at, CURRENT_TIMESTAMP(6));

ALTER TABLE customers
    MODIFY COLUMN email VARCHAR(150) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL,
    ADD UNIQUE INDEX uq_customers_email (email);

ALTER TABLE pending_customer_registrations
    ADD COLUMN active_email VARCHAR(150) NULL,
    ADD COLUMN active_mobile_number VARCHAR(20) NULL;

UPDATE pending_customer_registrations
SET email = LOWER(TRIM(email))
WHERE email IS NOT NULL;

UPDATE pending_customer_registrations
SET status = 'INVALIDATED'
WHERE status = 'PENDING';

ALTER TABLE pending_customer_registrations
    MODIFY COLUMN email VARCHAR(150) NOT NULL,
    ADD UNIQUE INDEX uq_pending_customer_active_email (active_email),
    ADD UNIQUE INDEX uq_pending_customer_active_mobile
        (active_mobile_number),
    ADD INDEX idx_pending_customer_email_status (email, status);

ALTER TABLE customer_otp_challenges
    DROP INDEX uq_customer_otp_active_mobile,
    DROP INDEX idx_customer_otp_mobile_purpose_status,
    ADD COLUMN email VARCHAR(150) NULL,
    ADD COLUMN active_email VARCHAR(150) NULL,
    ADD COLUMN otp_hash BINARY(32) NULL,
    ADD COLUMN customer_id BIGINT NULL;

UPDATE customer_otp_challenges c
LEFT JOIN pending_customer_registrations p
    ON p.registration_request_id = c.registration_request_id
LEFT JOIN customers cu
    ON cu.mobile_number = c.mobile_number
SET c.email = COALESCE(
        NULLIF(LOWER(TRIM(p.email)), ''),
        NULLIF(LOWER(TRIM(cu.email)), '')
    ),
    c.status = 'INVALIDATED',
    c.active_mobile_number = NULL,
    c.otp_expires_at = NULL,
    c.locked_until = NULL,
    c.updated_at = CURRENT_TIMESTAMP(6);

ALTER TABLE customer_otp_challenges
    DROP COLUMN mobile_number,
    DROP COLUMN active_mobile_number,
    DROP COLUMN provider_request_id,
    ADD CONSTRAINT fk_customer_otp_customer
        FOREIGN KEY (customer_id)
        REFERENCES customers(customer_id)
        ON DELETE CASCADE,
    ADD UNIQUE INDEX uq_customer_otp_active_email (active_email),
    ADD INDEX idx_customer_otp_email_purpose_status
        (email, purpose, status),
    ADD INDEX idx_customer_otp_customer_status (customer_id, status);
