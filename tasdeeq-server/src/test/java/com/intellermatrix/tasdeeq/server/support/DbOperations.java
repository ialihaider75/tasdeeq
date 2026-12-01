package com.intellermatrix.tasdeeq.server.support;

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
}
