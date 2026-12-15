
CREATE TABLE company_sequence (
                                  id BIGINT NOT NULL PRIMARY KEY,
                                  last_sequence_number BIGINT NOT NULL
) ENGINE=InnoDB;

INSERT INTO company_sequence (id, last_sequence_number)
VALUES (1, 0);
