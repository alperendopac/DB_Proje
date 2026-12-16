-- ============================================================================
-- CENG454 - Database Applications
-- Market Stock and Inventory Management System
-- Manual DDL Script (PostgreSQL)
-- ============================================================================

CREATE TABLE IF NOT EXISTS roles (
    role_code    VARCHAR(30)  PRIMARY KEY,
    display_name VARCHAR(80)  NOT NULL,
    pg_role_name VARCHAR(60)  NOT NULL UNIQUE,
    description  VARCHAR(255),
    is_system    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO roles (role_code, display_name, pg_role_name, description, is_system)
VALUES
    ('ADMIN',        'Admin',        'role_admin',        'Full system & object privileges; manages users, roles, and GRANT/REVOKE access control', TRUE),
    ('MANAGER',      'Manager',      'role_manager',      'Full inventory and stock management plus access to view, add, and update records in the employees table', TRUE),
    ('SECTION_LEAD', 'Section Lead', 'role_section_lead', 'Can add, edit, and remove products and read all stock levels and stock movements', TRUE),
    ('EMPLOYEE',     'Employee',     'role_employee',     'Read-only access to check product stocks and stock movements', TRUE)
ON CONFLICT (role_code) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    pg_role_name = EXCLUDED.pg_role_name,
    description  = EXCLUDED.description;

CREATE TABLE IF NOT EXISTS users (
    user_id       SERIAL PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(30)  NOT NULL REFERENCES roles(role_code) ON UPDATE CASCADE ON DELETE RESTRICT,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login_at TIMESTAMP
);

-- Ensure legacy role constraint is removed if upgrading from an older schema
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ALTER COLUMN role TYPE VARCHAR(30);
UPDATE users SET role = 'EMPLOYEE' WHERE role = 'STAFF';

CREATE TABLE IF NOT EXISTS role_table_privileges (
    role_code      VARCHAR(30) NOT NULL REFERENCES roles(role_code) ON DELETE CASCADE,
    table_name     VARCHAR(60) NOT NULL,
    privilege_type VARCHAR(20) NOT NULL CHECK (privilege_type IN ('SELECT', 'INSERT', 'UPDATE', 'DELETE')),
    granted_by     VARCHAR(50) NOT NULL DEFAULT 'system',
    granted_at     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_code, table_name, privilege_type)
);

CREATE TABLE IF NOT EXISTS role_system_privileges (
    role_code      VARCHAR(30) NOT NULL REFERENCES roles(role_code) ON DELETE CASCADE,
    privilege_name VARCHAR(60) NOT NULL,
    description    VARCHAR(255),
    granted_by     VARCHAR(50) NOT NULL DEFAULT 'system',
    granted_at     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_code, privilege_name)
);

CREATE TABLE IF NOT EXISTS employees (
    employee_id SERIAL PRIMARY KEY,
    first_name  VARCHAR(80)    NOT NULL,
    last_name   VARCHAR(80)    NOT NULL,
    job_title   VARCHAR(100)   NOT NULL,
    age         INT            NOT NULL CHECK (age >= 18 AND age <= 100),
    salary      NUMERIC(10, 2) NOT NULL CHECK (salary >= 0),
    created_at  TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS categories (
    category_id SERIAL PRIMARY KEY,
    name        VARCHAR(80)  NOT NULL UNIQUE,
    description VARCHAR(255),
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS suppliers (
    supplier_id    SERIAL PRIMARY KEY,
    name           VARCHAR(120) NOT NULL UNIQUE,
    contact_person VARCHAR(100),
    phone          VARCHAR(30),
    email          VARCHAR(120),
    address        VARCHAR(255),
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS products (
    product_id      SERIAL PRIMARY KEY,
    sku             VARCHAR(40)    NOT NULL UNIQUE,
    name            VARCHAR(120)   NOT NULL,
    category_id     INT            NOT NULL REFERENCES categories(category_id) ON DELETE RESTRICT,
    supplier_id     INT            NOT NULL REFERENCES suppliers(supplier_id)  ON DELETE RESTRICT,
    unit_price      NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0),
    stock_quantity  INT            NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    min_stock_level INT            NOT NULL DEFAULT 10 CHECK (min_stock_level >= 0),
    is_active       BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS stock_movements (
    movement_id   SERIAL PRIMARY KEY,
    product_id    INT         NOT NULL REFERENCES products(product_id) ON DELETE CASCADE,
    user_id       INT         NOT NULL REFERENCES users(user_id)       ON DELETE RESTRICT,
    movement_type VARCHAR(20) NOT NULL CHECK (movement_type IN ('IN', 'OUT', 'ADJUSTMENT')),
    quantity      INT         NOT NULL CHECK (quantity > 0),
    note          VARCHAR(255),
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sales (
    sale_id       SERIAL PRIMARY KEY,
    user_id       INT            NOT NULL REFERENCES users(user_id) ON DELETE RESTRICT,
    customer_name VARCHAR(100)   NOT NULL DEFAULT 'Walk-in Customer',
    total_amount  NUMERIC(12, 2) NOT NULL CHECK (total_amount >= 0),
    sale_date     TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sale_items (
    sale_item_id SERIAL PRIMARY KEY,
    sale_id      INT            NOT NULL REFERENCES sales(sale_id)       ON DELETE CASCADE,
    product_id   INT            NOT NULL REFERENCES products(product_id) ON DELETE RESTRICT,
    quantity     INT            NOT NULL CHECK (quantity > 0),
    unit_price   NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0),
    subtotal     NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0)
);

CREATE TABLE IF NOT EXISTS system_settings (
    setting_key   VARCHAR(60)  PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    description   VARCHAR(255),
    updated_by    INT          REFERENCES users(user_id) ON DELETE SET NULL,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS audit_logs (
    log_id        SERIAL PRIMARY KEY,
    user_id       INT         REFERENCES users(user_id) ON DELETE SET NULL,
    username      VARCHAR(50) NOT NULL,
    action_type   VARCHAR(50) NOT NULL,
    target_entity VARCHAR(50),
    target_id     VARCHAR(50),
    details       TEXT,
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for common DQL lookups and joins
CREATE INDEX IF NOT EXISTS idx_products_category ON products(category_id);
CREATE INDEX IF NOT EXISTS idx_products_supplier ON products(supplier_id);
CREATE INDEX IF NOT EXISTS idx_products_name     ON products(name);
CREATE INDEX IF NOT EXISTS idx_stock_mov_prod    ON stock_movements(product_id);
CREATE INDEX IF NOT EXISTS idx_sales_date        ON sales(sale_date);
CREATE INDEX IF NOT EXISTS idx_audit_created_at  ON audit_logs(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_action_type ON audit_logs(action_type);
CREATE INDEX IF NOT EXISTS idx_employees_job_title ON employees(job_title);
CREATE INDEX IF NOT EXISTS idx_role_tab_privs    ON role_table_privileges(role_code, table_name);
