package com.code.backend.repository;

import com.code.backend.entity.GlobalUnitSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface GlobalUnitSequenceRepository
        extends JpaRepository<GlobalUnitSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM GlobalUnitSequence s WHERE s.id = :id")
    Optional<GlobalUnitSequence> findByIdForUpdate(@Param("id") Long id);
}
