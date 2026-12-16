package com.intellermatrix.tasdeeq.server.verification.internal.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Redis-backed registry of plain (unencrypted) verification codes, keyed {@code tsq:code:{code}}
 * (spec §7.3, "Approach A" in M1-design.md -- global scope, no gateway number yet since one
 * doesn't exist until M2).
 *
 * <p>This is where a code's <b>plaintext</b> value lives: Postgres only ever stores it AES-GCM
 * encrypted ({@code verification.code_enc}), because the code is a secret (spec §7.3). Redis is
 * the only place a channel can match an inbound message's code against a verification, and it
 * holds that mapping only for the verification's TTL -- after that, both the code and the row it
 * points at are no longer valid for matching anyway.
 *
 * <p>Two callers, two different reasons to touch this registry:
 * <ul>
 *   <li>{@link CodeGenerator} calls {@link #reserve} to both generate-and-claim a fresh code in
 *       one step: a {@code SETNX} is how it atomically finds out whether a candidate is already
 *       taken and, if not, claims it in the same Redis round trip -- no separate exists-check,
 *       no race between checking and claiming.</li>
 *   <li>{@link VerificationCodeRegistryRebuilder} calls {@link #reserve} again at startup for
 *       every still-{@code PENDING} row, to restore entries Redis lost (a restart, a flush, an
 *       eviction) -- Postgres is the durable source of truth; this registry is a rebuildable
 *       cache over it, never the only record of a pending code.</li>
 * </ul>
 *
 * {@link #release} exists so cancelling a verification frees its code immediately rather than
 * leaving it unmatchable-but-reserved until the TTL expires on its own -- not required by the
 * spec, but a cheap way to avoid an avoidable collision window for the next caller of {@link
 * CodeGenerator}.
 */
@Component
public class VerificationCodeRegistry {

    private final StringRedisTemplate redisTemplate;

    public VerificationCodeRegistry(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Atomically claims {@code code} for {@code verificationId} if nothing already holds it.
     *
     * @return {@code true} if this call claimed the code, {@code false} if another verification
     *     already holds it (the caller should try a different candidate)
     */
    public boolean reserve(String code, String verificationId, Duration ttl) {
        Boolean reserved = redisTemplate.opsForValue().setIfAbsent(key(code), verificationId, ttl);
        return Boolean.TRUE.equals(reserved);
    }

    /** Frees {@code code} immediately, before its TTL would otherwise expire it. */
    public void release(String code) {
        redisTemplate.delete(key(code));
    }

    private static String key(String code) {
        return String.format("tsq:code:%s", code);
    }
}
