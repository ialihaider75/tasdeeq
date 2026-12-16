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

    public void insertPendingVerification(String id, String clientAppId, String codeEnc, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO verification (id, client_app_id, code_enc, status, expires_at, created_at)
                VALUES (?, ?, ?, 'PENDING', ?, ?)
                """,
                id, clientAppId, codeEnc, Timestamp.from(expiresAt), Timestamp.from(Instant.now()));
    }
}
