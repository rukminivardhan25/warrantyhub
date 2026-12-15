
CREATE TABLE customers (
                           customer_id BIGINT NOT NULL AUTO_INCREMENT,

                           full_name VARCHAR(150) NOT NULL,

                           mobile_number VARCHAR(20) NOT NULL UNIQUE,

                           email VARCHAR(150),

                           house_number VARCHAR(100) NOT NULL,

                           street VARCHAR(150) NOT NULL,

                           city VARCHAR(100) NOT NULL,

                           state VARCHAR(100) NOT NULL,

                           pin_code VARCHAR(10) NOT NULL,

                           country VARCHAR(100) NOT NULL,

                           created_at DATETIME,

                           PRIMARY KEY (customer_id)
);
