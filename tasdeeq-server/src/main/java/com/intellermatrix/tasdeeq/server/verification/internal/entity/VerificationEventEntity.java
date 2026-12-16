package com.intellermatrix.tasdeeq.server.verification.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "verification_event")
public class VerificationEventEntity {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verification_id", nullable = false)
    private VerificationEntity verification;

    @Column(nullable = false)
    private int seq;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationEventType type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", nullable = false)
    private String payloadJson;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected VerificationEventEntity() {
    }

    public VerificationEventEntity(
            String id, VerificationEntity verification, int seq, VerificationEventType type, String payloadJson,
            Instant occurredAt) {
        this.id = id;
        this.verification = verification;
        this.seq = seq;
        this.type = type;
        this.payloadJson = payloadJson;
        this.occurredAt = occurredAt;
    }

    public String getId() {
        return id;
    }

    public VerificationEntity getVerification() {
        return verification;
    }

    public int getSeq() {
        return seq;
    }

    public VerificationEventType getType() {
        return type;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
