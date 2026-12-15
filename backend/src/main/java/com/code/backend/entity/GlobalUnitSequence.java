package com.code.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "global_unit_sequence")
public class GlobalUnitSequence {

    @Id
    private Long id;

    @Column(nullable = false)
    private Long lastSequenceNumber;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getLastSequenceNumber() {
        return lastSequenceNumber;
    }

    public void setLastSequenceNumber(Long lastSequenceNumber) {
        this.lastSequenceNumber = lastSequenceNumber;
    }
}