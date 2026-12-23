package com.intellermatrix.tasdeeq.server.gateway.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "gateway_device")
public class GatewayDeviceEntity {

    @Id
    private String id;

    @Column(nullable = false)
    private String label;

    @Column(name = "gateway_number", nullable = false)
    private String gatewayNumber;

    @Column(name = "credential_hash", nullable = false, unique = true)
    private String credentialHash;

    @Column(name = "app_version")
    private String appVersion;

    @Column(name = "android_version")
    private String androidVersion;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Column(name = "last_selected_at")
    private Instant lastSelectedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeviceHealth health;

    @Column(name = "paired_at", nullable = false)
    private Instant pairedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected GatewayDeviceEntity() {
    }

    public GatewayDeviceEntity(
            String id, String label, String gatewayNumber, String credentialHash,
            String appVersion, String androidVersion, DeviceHealth health, Instant pairedAt) {
        this.id = id;
        this.label = label;
        this.gatewayNumber = gatewayNumber;
        this.credentialHash = credentialHash;
        this.appVersion = appVersion;
        this.androidVersion = androidVersion;
        this.health = health;
        this.pairedAt = pairedAt;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public String getGatewayNumber() {
        return gatewayNumber;
    }

    public String getCredentialHash() {
        return credentialHash;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public String getAndroidVersion() {
        return androidVersion;
    }

    public Instant getLastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public void setLastHeartbeatAt(Instant lastHeartbeatAt) {
        this.lastHeartbeatAt = lastHeartbeatAt;
    }

    public Instant getLastSelectedAt() {
        return lastSelectedAt;
    }

    public void setLastSelectedAt(Instant lastSelectedAt) {
        this.lastSelectedAt = lastSelectedAt;
    }

    public DeviceHealth getHealth() {
        return health;
    }

    public void setHealth(DeviceHealth health) {
        this.health = health;
    }

    public Instant getPairedAt() {
        return pairedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }
}
