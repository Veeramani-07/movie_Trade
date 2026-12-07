-- Tamil Cinema Battle - MySQL Database Setup
-- Run this script once to create the database

CREATE DATABASE IF NOT EXISTS tamil_cinema_battle
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE tamil_cinema_battle;

-- Tables are auto-created by Spring Boot JPA (ddl-auto=update)
-- This file is for reference and manual setup if needed

-- Verify database created
SELECT 'Database tamil_cinema_battle created successfully' AS status;
