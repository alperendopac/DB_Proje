# Market Stock and Inventory Management System (CENG454)

A PostgreSQL + Java Spring Boot + Thymeleaf (HTML/CSS) web application for managing market products, categories, suppliers, stock movements, sales, and role-based system administration.

> **Manual SQL Compliance:** All database queries (`DDL`, `DML`, `DQL`) are written manually in `schema.sql` and the `JdbcTemplate` repository classes. No ORM (Hibernate/JPA) or automatic query builders are used.

## Group Members
- Alperen DOPAÇ – 22118080080
- Feyza SAPAN – 22118080090
- Oğuzhan ATAK – 22118080075

## Features & Controlling User Access (RBAC + GRANT / REVOKE)

Implements the **CENG454 Controlling User Access** concepts (System Privileges vs Object Privileges, `CREATE ROLE`, `GRANT`, `REVOKE`, and PostgreSQL Data Dictionary inspection via `information_schema.role_table_grants` & `pg_roles`):

### Default Roles & Permissions
- **Çalışan (`CALISAN` / `role_calisan`):** Read-only product stock check (`SELECT` on `products` and `stock_movements`). Cannot add/edit/delete products or view the employees table.
- **Reyon Şefi (`REYON_SEFI` / `role_reyon_sefi`):** Can add, update, and remove products (`SELECT`, `INSERT`, `UPDATE`, `DELETE` on `products`), read/manage stock (`stock_movements`), and read categories/suppliers/reports. No access to `calisanlar` by default.
- **Müdür (`MUDUR` / `role_mudur`):** Full inventory, stock, category, supplier, sales, and report access **plus** access to the **Employees (`calisanlar`)** table (`calisan_id`, `isim`, `soyisim`, `gorev`, `yas`, `maas`) with ability to view, add (`INSERT`), and update (`UPDATE`) employees.
- **Admin (`ADMIN` / `role_admin`):**
  - **Role & Privilege Control (`/admin/privileges`):**
    - Interactive Role-Table Privilege Matrix to dynamically `GRANT` or `REVOKE` `SELECT`, `INSERT`, `UPDATE`, `DELETE` object privileges and system privileges (`VIEW_REPORTS`) for any role (e.g. granting `SELECT ON calisanlar` to `REYON_SEFI`), synced live with real PostgreSQL `GRANT`/`REVOKE` DCL statements and taking effect immediately without re-login.
    - Direct SQL DCL Console (`GRANT` / `REVOKE`) with live SQL preview, `CREATE ROLE` / `DROP ROLE` custom role management, and live PostgreSQL Data Dictionary view (`information_schema.role_table_grants`).
  - **User Management (`/admin/users`):** Create, edit, assign roles, activate/deactivate, reset passwords, and delete users with BCrypt hashing.
  - **System Operations (`/admin/operations`):** Live system parameters (`market_name`, `currency_symbol`, `default_low_stock_threshold`, `sales_enabled`), global stock thresholds, Excel import, and PostgreSQL table stats.
  - **Audit Logs (`/admin/audit-logs`):** Full audit trail including logins, employee changes, and `GRANT`/`REVOKE` DCL changes.

## Database & Run Setup

> **Windows note (Turkish locale):** The PostgreSQL 19 installer fails at `initdb` on Turkish Windows
> (`locale name "Turkish_Türkiye.utf8" contains non-ASCII characters`), so no service gets created.
> This project uses a local cluster in `.pgdata/` created with `initdb --locale=C --encoding=UTF8 -U postgres`
> (password: `postgres`). Start/stop it with:
> ```powershell
> .\start-postgres.ps1   # starts PostgreSQL 19 on localhost:5432
> .\stop-postgres.ps1
> ```

1. Ensure PostgreSQL is running on `localhost:5432` (see note above) and the database exists:
   ```sql
   CREATE DATABASE market_db;
   ```
2. Configure credentials if different from `postgres` / `postgres` via environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) or `src/main/resources/application.properties`.
3. Run the application:
   ```bash
   mvn spring-boot:run
   ```
   On startup, `src/main/resources/schema.sql` executes all manual `DDL` statements (`CREATE TABLE IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`), and `DataSeeder` automatically imports `supermarket_inventory_data2.xlsx` (9 categories, 8,641 suppliers, 10,000 products, stock movements, and historical sales) via `ExcelDatasetImporter` using manual SQL batch inserts if `products` is empty. Admins can also trigger or sync the Excel dataset anytime from **Admin -> System Operations**.
4. (Optional) Run the end-to-end tests against the real database (all changes are rolled back):
   ```bash
   mvn test -Dtest=LiveDatabaseIT
   ```
5. Open `http://localhost:8080` and sign in:
   - **Admin:** `admin` / `admin123` (`ADMIN`)
   - **Müdür:** `mudur` / `mudur123` (`MUDUR`)
   - **Reyon Şefi:** `reyon` / `reyon123` (`REYON_SEFI`)
   - **Çalışan:** `calisan` / `calisan123` (`CALISAN`)
