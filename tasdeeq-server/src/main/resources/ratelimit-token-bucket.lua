-- Fixed-window counter. KEYS[1] = bucket key, ARGV[1] = limit, ARGV[2] = window seconds.
-- Returns {count, ttlMillis}: ttlMillis is how long until the window resets.
local count = redis.call('INCR', KEYS[1])
if count == 1 then
    redis.call('EXPIRE', KEYS[1], ARGV[2])
end

local ttl = redis.call('PTTL', KEYS[1])
if ttl < 0 then
    redis.call('EXPIRE', KEYS[1], ARGV[2])
    ttl = tonumber(ARGV[2]) * 1000
end

return {count, ttl}
