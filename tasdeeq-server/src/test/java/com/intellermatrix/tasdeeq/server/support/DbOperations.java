package com.intellermatrix.tasdeeq.server.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DbOperations {

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;

    public DbOperations(JdbcTemplate jdbc, StringRedisTemplate redis) {
        this.jdbc = jdbc;
        this.redis = redis;
    }

    /** Empties every application table (incl. event_publication); keeps Flyway history. */
    public void clearDatabase() {
        List<String> tables = jdbc.queryForList("""
                SELECT tablename FROM pg_tables
                WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'
                """, String.class);
        if (!tables.isEmpty()) {
            jdbc.execute("TRUNCATE TABLE " + String.join(", ", tables) + " RESTART IDENTITY CASCADE");
        }
    }

    public void flushRedis() {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    public List<String> publicTables() {
        return jdbc.queryForList("""
                SELECT tablename FROM pg_tables WHERE schemaname = 'public'
                """, String.class);
    }

    public int flywaySchemaHistoryRowCount() {
        return jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history", Integer.class);
    }

    public void insertClientApp(String id, String name) {
        jdbc.update(
                "INSERT INTO client_app (id, name, display_name, status, created_at) VALUES (?, ?, ?, 'ACTIVE', ?)",
                id, name, name, Timestamp.from(Instant.now()));
    }

    public int countVerificationEvents(String verificationId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM verification_event WHERE verification_id = ?", Integer.class, verificationId);
    }

    public List<String> verificationEventTypes(String verificationId) {
        return jdbc.queryForList(
                "SELECT type FROM verification_event WHERE verification_id = ? ORDER BY seq",
                String.class, verificationId);
    }

    public String verificationCodeEnc(String verificationId) {
        return jdbc.queryForObject(
                "SELECT code_enc FROM verification WHERE id = ?", String.class, verificationId);
    }

    public String verificationLocale(String verificationId) {
        return jdbc.queryForObject(
                "SELECT locale FROM verification WHERE id = ?", String.class, verificationId);
    }

    public String verificationEventPayload(String verificationId, int seq) {
        return jdbc.queryForObject(
                "SELECT payload_json FROM verification_event WHERE verification_id = ? AND seq = ?",
                String.class, verificationId, seq);
    }

    public String deviceHealth(String deviceId) {
        return jdbc.queryForObject("SELECT health FROM gateway_device WHERE id = ?", String.class, deviceId);
    }

    public boolean pairingTokenUsed(String tokenHash) {
        Boolean used = jdbc.queryForObject(
                "SELECT used_at IS NOT NULL FROM device_pairing_token WHERE token_hash = ?", Boolean.class, tokenHash);
        return Boolean.TRUE.equals(used);
    }

    public int countGatewayDevices() {
        return jdbc.queryForObject("SELECT count(*) FROM gateway_device", Integer.class);
    }

    /** Seeds a {@code HEALTHY}, never-selected device directly, bypassing the real pairing flow. */
    public void insertHealthyDevice(String id, String gatewayNumber) {
        insertHealthyDevice(id, gatewayNumber, null);
    }

    /** Same as {@link #insertHealthyDevice(String, String)}, with an explicit {@code
     * last_heartbeat_at} so a test can seed a device already stale enough for {@code
     * UnhealthyDeviceSweep} to pick up, or one recent enough that it shouldn't. */
    public void insertHealthyDevice(String id, String gatewayNumber, Instant lastHeartbeatAt) {
        jdbc.update("""
                INSERT INTO gateway_device (id, label, gateway_number, credential_hash, health, last_heartbeat_at, paired_at)
                VALUES (?, ?, ?, ?, 'HEALTHY', ?, ?)
                """,
                id, id, gatewayNumber, id + "-hash",
                lastHeartbeatAt == null ? null : Timestamp.from(lastHeartbeatAt), Timestamp.from(Instant.now()));
    }

    /** Seeds an {@code UNHEALTHY} device directly, bypassing the real pairing/sweep flow. */
    public void insertUnhealthyDevice(String id, String gatewayNumber) {
        jdbc.update("""
                INSERT INTO gateway_device (id, label, gateway_number, credential_hash, health, paired_at)
                VALUES (?, ?, ?, ?, 'UNHEALTHY', ?)
                """,
                id, id, gatewayNumber, id + "-hash", Timestamp.from(Instant.now()));
    }

    public Instant deviceLastHeartbeatAt(String deviceId) {
        Timestamp timestamp = jdbc.queryForObject(
                "SELECT last_heartbeat_at FROM gateway_device WHERE id = ?", Timestamp.class, deviceId);
        return timestamp == null ? null : timestamp.toInstant();
    }

    /** Seeds an already-hashed, unused pairing token directly, bypassing the admin endpoint. */
    public void insertPairingToken(String tokenHash, String label) {
        jdbc.update(
                "INSERT INTO device_pairing_token (token_hash, label, created_at) VALUES (?, ?, ?)",
                tokenHash, label, Timestamp.from(Instant.now()));
    }

    public boolean devicePaired(String label) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM gateway_device WHERE label = ?", Integer.class, label);
        return count != null && count > 0;
    }

    public void insertPendingVerification(String id, String clientAppId, String codeEnc, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO verification (id, client_app_id, code_enc, status, expires_at, created_at)
                VALUES (?, ?, ?, 'PENDING', ?, ?)
                """,
                id, clientAppId, codeEnc, Timestamp.from(expiresAt), Timestamp.from(Instant.now()));
    }
}
