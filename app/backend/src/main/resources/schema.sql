CREATE TABLE IF NOT EXISTS tinh (
    id INT PRIMARY KEY,
    ten VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS loai_dia_diem (
    id INT PRIMARY KEY,
    ten VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS dia_diem (
    id INT PRIMARY KEY,
    ten VARCHAR(200) NOT NULL,
    dia_chi VARCHAR(300) NOT NULL,
    tinh_id INT NOT NULL REFERENCES tinh(id),
    loai_id INT NOT NULL REFERENCES loai_dia_diem(id),
    mo_ta VARCHAR(1000) NOT NULL,
    vi_do DOUBLE PRECISION,
    kinh_do DOUBLE PRECISION,
    hinh_anh VARCHAR(500),
    gia_ve DECIMAL(12, 2)
);

CREATE TABLE IF NOT EXISTS app_account (
    id VARCHAR(36) PRIMARY KEY, email VARCHAR(254) NOT NULL UNIQUE,
    display_name VARCHAR(200) NOT NULL, password_hash VARCHAR(500) NOT NULL,
    reset_hash VARCHAR(100), reset_expires BIGINT
);
CREATE TABLE IF NOT EXISTS app_session (
    token_hash VARCHAR(100) PRIMARY KEY, account_id VARCHAR(36) NOT NULL REFERENCES app_account(id),
    expires BIGINT NOT NULL
);
CREATE TABLE IF NOT EXISTS app_backup (
    account_id VARCHAR(36) PRIMARY KEY REFERENCES app_account(id),
    revision BIGINT NOT NULL, payload CLOB NOT NULL, updated_at BIGINT NOT NULL
);
CREATE TABLE IF NOT EXISTS app_identity (
    provider VARCHAR(20) NOT NULL, subject VARCHAR(255) NOT NULL,
    account_id VARCHAR(36) NOT NULL REFERENCES app_account(id), PRIMARY KEY(provider,subject)
);
