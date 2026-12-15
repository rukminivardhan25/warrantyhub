
-- ==========================================
-- 1. COMPANIES
-- ==========================================

CREATE TABLE companies (
                           company_id BIGINT NOT NULL AUTO_INCREMENT,
                           company_name VARCHAR(150) NOT NULL,
                           email VARCHAR(150) NOT NULL,
                           password VARCHAR(255) NOT NULL,
                           contact_number VARCHAR(20),
                           created_at DATETIME(6),
                           company_code VARCHAR(30) NOT NULL,
                           next_product_number BIGINT NOT NULL,
                           PRIMARY KEY (company_id),
                           CONSTRAINT uk_companies_email UNIQUE (email),
                           CONSTRAINT uk_companies_company_code UNIQUE (company_code)
) ENGINE=InnoDB;


-- ==========================================
-- 2. PRODUCT CATEGORIES
-- ==========================================

CREATE TABLE product_categories (
                                    category_id BIGINT NOT NULL AUTO_INCREMENT,
                                    category_name VARCHAR(100) NOT NULL,
                                    category_code VARCHAR(30) NOT NULL,
                                    description VARCHAR(500),
                                    active BOOLEAN NOT NULL,
                                    PRIMARY KEY (category_id),
                                    CONSTRAINT uk_product_categories_name UNIQUE (category_name),
                                    CONSTRAINT uk_product_categories_code UNIQUE (category_code)
) ENGINE=InnoDB;


-- ==========================================
-- 3. COMPANY PRODUCTS
-- ==========================================

CREATE TABLE company_products (
                                  company_product_id BIGINT NOT NULL AUTO_INCREMENT,
                                  company_id BIGINT NOT NULL,
                                  category_id BIGINT NOT NULL,
                                  product_name VARCHAR(150) NOT NULL,
                                  model_number VARCHAR(100) NOT NULL,
                                  product_code VARCHAR(50) NOT NULL,
                                  description VARCHAR(500),
                                  warranty_duration INT NOT NULL,
                                  warranty_unit VARCHAR(20) NOT NULL,
                                  status VARCHAR(20) NOT NULL,
                                  next_unit_number BIGINT NOT NULL,
                                  PRIMARY KEY (company_product_id),

                                  CONSTRAINT uk_company_product_code
                                      UNIQUE (company_id, product_code),

                                  CONSTRAINT fk_company_products_company
                                      FOREIGN KEY (company_id)
                                          REFERENCES companies(company_id),

                                  CONSTRAINT fk_company_products_category
                                      FOREIGN KEY (category_id)
                                          REFERENCES product_categories(category_id)
) ENGINE=InnoDB;


-- ==========================================
-- 4. PRODUCT BATCHES
-- ==========================================

CREATE TABLE product_batches (
                                 batch_id BIGINT NOT NULL AUTO_INCREMENT,
                                 company_product_id BIGINT NOT NULL,
                                 quantity INT NOT NULL,
                                 manufacturing_date DATE NOT NULL,
                                 created_at DATETIME(6) NOT NULL,
                                 PRIMARY KEY (batch_id),

                                 CONSTRAINT fk_product_batches_company_product
                                     FOREIGN KEY (company_product_id)
                                         REFERENCES company_products(company_product_id)
) ENGINE=InnoDB;


-- ==========================================
-- 5. GLOBAL UNIT SEQUENCE
-- ==========================================

CREATE TABLE global_unit_sequence (
                                      id BIGINT NOT NULL,
                                      last_sequence_number BIGINT NOT NULL,
                                      PRIMARY KEY (id)
) ENGINE=InnoDB;

-- Initial sequence record required by the application
INSERT INTO global_unit_sequence (id, last_sequence_number)
VALUES (1, 0);


-- ==========================================
-- 6. PRODUCT UNITS
-- ==========================================

CREATE TABLE product_units (
                               unit_id BIGINT NOT NULL AUTO_INCREMENT,
                               batch_id BIGINT NOT NULL,
                               global_product_id VARCHAR(100) NOT NULL,
                               serial_number VARCHAR(100),
                               unit_number BIGINT NOT NULL,
                               global_sequence_number BIGINT NOT NULL,
                               warranty_start_date DATE,
                               warranty_end_date DATE,
                               status VARCHAR(20) NOT NULL,
                               PRIMARY KEY (unit_id),

                               CONSTRAINT uk_global_product_id
                                   UNIQUE (global_product_id),

                               CONSTRAINT uk_global_sequence
                                   UNIQUE (global_sequence_number),

                               CONSTRAINT fk_product_units_batch
                                   FOREIGN KEY (batch_id)
                                       REFERENCES product_batches(batch_id)
) ENGINE=InnoDB;


-- ==========================================
-- 7. PRODUCT QR CODES
-- ==========================================

CREATE TABLE product_qr_codes (
                                  qr_id BIGINT NOT NULL AUTO_INCREMENT,
                                  unit_id BIGINT NOT NULL,
                                  qr_identifier VARCHAR(255) NOT NULL,
                                  qr_status VARCHAR(20) NOT NULL,
                                  generated_at DATETIME(6) NOT NULL,
                                  PRIMARY KEY (qr_id),

                                  CONSTRAINT uk_product_qr_codes_unit
                                      UNIQUE (unit_id),

                                  CONSTRAINT uk_product_qr_codes_identifier
                                      UNIQUE (qr_identifier),

                                  CONSTRAINT fk_product_qr_codes_unit
                                      FOREIGN KEY (unit_id)
                                          REFERENCES product_units(unit_id)
) ENGINE=InnoDB;
