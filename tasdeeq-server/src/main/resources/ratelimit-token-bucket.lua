-- Fixed-window counter. KEYS[1] = bucket key, ARGV[1] = window seconds. The limit itself is
-- compared against the returned count on the Java side, not here, so a caller timing requests
-- around a window boundary can get up to ~2x the configured limit across the boundary (half
-- in the old window, half in the new one) -- accepted for M1's abuse-dampening buckets.
-- Returns {count, ttlMillis}: ttlMillis is how long until the window resets.
local count = redis.call('INCR', KEYS[1])
if count == 1 then
    redis.call('EXPIRE', KEYS[1], ARGV[1])
end

local ttl = redis.call('PTTL', KEYS[1])
if ttl < 0 then
    redis.call('EXPIRE', KEYS[1], ARGV[1])
    ttl = tonumber(ARGV[1]) * 1000
end

return {count, ttl}
