package com.intellermatrix.tasdeeq.server.verification.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "verification")
public class VerificationEntity {

    @Id
    private String id;

    // Plain id, not a JPA relationship to tenant's ClientAppEntity -- client_app belongs to a
    // different Spring Modulith module, and verification must never import tenant's internal
    // package (CLAUDE.md). The DB still enforces this as a real FK.
    @Column(name = "client_app_id", nullable = false)
    private String clientAppId;

    @Column(name = "claimed_number")
    private String claimedNumber;

    @Column(name = "verified_number")
    private String verifiedNumber;

    @Column(name = "code_enc", nullable = false)
    private String codeEnc;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus status;

    @Column(name = "channel_verified_by")
    private String channelVerifiedBy;

    @Column(name = "gateway_device_id")
    private String gatewayDeviceId;

    @Column(name = "external_ref")
    private String externalRef;

    @Column
    private String locale;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected VerificationEntity() {
    }

    public VerificationEntity(
            String id, String clientAppId, String claimedNumber, String codeEnc,
            VerificationStatus status, String externalRef, String locale, Instant expiresAt, Instant createdAt) {
        this.id = id;
        this.clientAppId = clientAppId;
        this.claimedNumber = claimedNumber;
        this.codeEnc = codeEnc;
        this.status = status;
        this.externalRef = externalRef;
        this.locale = locale;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getClientAppId() {
        return clientAppId;
    }

    public String getClaimedNumber() {
        return claimedNumber;
    }

    public String getVerifiedNumber() {
        return verifiedNumber;
    }

    public String getCodeEnc() {
        return codeEnc;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public void setStatus(VerificationStatus status) {
        this.status = status;
    }

    public String getChannelVerifiedBy() {
        return channelVerifiedBy;
    }

    public String getGatewayDeviceId() {
        return gatewayDeviceId;
    }

    public String getExternalRef() {
        return externalRef;
    }

    public String getLocale() {
        return locale;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }
}
