package com.code.backend.service;

import com.code.backend.entity.GlobalUnitSequence;
import com.code.backend.repository.GlobalUnitSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GlobalUnitSequenceService {

    private final GlobalUnitSequenceRepository sequenceRepository;

    public GlobalUnitSequenceService(
            GlobalUnitSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    @Transactional
    public Long reserveSequenceRange(int quantity) {

        GlobalUnitSequence sequence = sequenceRepository
                .findByIdForUpdate(1L)
                .orElseThrow(() -> new IllegalStateException(
                        "Global unit sequence is not initialized"
                ));

        long firstNumber = sequence.getLastSequenceNumber() + 1;

        sequence.setLastSequenceNumber(
                sequence.getLastSequenceNumber() + quantity
        );

        sequenceRepository.save(sequence);

        return firstNumber;
    }
}