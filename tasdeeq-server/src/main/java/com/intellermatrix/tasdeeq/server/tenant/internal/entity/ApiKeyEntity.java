package com.intellermatrix.tasdeeq.server.tenant.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "api_key")
public class ApiKeyEntity {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_app_id", nullable = false)
    private ClientAppEntity clientApp;

    @Column(nullable = false)
    private String prefix;

    @Column(nullable = false)
    private String hash;

    @Column(nullable = false)
    private String scopes = "";

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected ApiKeyEntity() {
    }

    public ApiKeyEntity(String id, ClientAppEntity clientApp, String prefix, String hash) {
        this.id = id;
        this.clientApp = clientApp;
        this.prefix = prefix;
        this.hash = hash;
    }

    public String getId() {
        return id;
    }

    public ClientAppEntity getClientApp() {
        return clientApp;
    }

    /**
     * The owning client app's id without forcing the lazy {@link #getClientApp()} association to
     * load — Hibernate resolves a proxy's identifier from the FK column already held in memory.
     */
    public String getClientAppId() {
        return clientApp.getId();
    }

    public String getPrefix() {
        return prefix;
    }

    public String getHash() {
        return hash;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(Instant lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }
}
