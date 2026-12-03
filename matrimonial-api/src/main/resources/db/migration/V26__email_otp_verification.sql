CREATE TABLE email_otps (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    code VARCHAR(10) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    used BIT(1) NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_email_otps_user_id UNIQUE (user_id)
);
