
package com.code.backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

@Repository
public class CompanySequenceRepository {

    @PersistenceContext
    private EntityManager entityManager;

    public Long generateNextSequence() {

        // Increment the sequence atomically
        entityManager.createNativeQuery("""
                UPDATE company_sequence
                SET last_sequence_number = last_sequence_number + 1
                WHERE id = 1
                """).executeUpdate();

        // Read the updated sequence
        return ((Number) entityManager.createNativeQuery("""
                SELECT last_sequence_number
                FROM company_sequence
                WHERE id = 1
                """).getSingleResult()).longValue();
    }
}


