-- Use on an existing MySQL 8 instance. Compose and scripts/local.ps1 already create this database.
-- Start the application after granting the application account privileges on civrs.*.
-- Flyway installs all tables and views, including the migration history.
CREATE DATABASE IF NOT EXISTS civrs CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
