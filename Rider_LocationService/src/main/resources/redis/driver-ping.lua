-- Stores one accepted driver location ping atomically, in one round trip.
-- Same keys, values and lifetimes as the earlier one-command-at-a-time writes.
--
-- KEYS[1] filter anchor hash        driver:locfilter:{driverId}
-- KEYS[2] driver's cell pointer     driver:h3cell:{driverId}
-- KEYS[3] new H3 cell set           driver:h3:{cell}
-- KEYS[4] last-known-position hash  driver:loc:{driverId}
-- KEYS[5] heartbeat sorted set      driver:lastping
--
-- ARGV[1] driver id
-- ARGV[2] latitude            ARGV[3] longitude          ARGV[4] ping timestamp (ms)
-- ARGV[5] organization id, '' for none
-- ARGV[6] '1' to move the filter anchor to this position, '0' to leave it as it is
-- ARGV[7] filter anchor lifetime (s)
-- ARGV[8] cell set and pointer lifetime (s)
-- ARGV[9] last-known-position lifetime (s)
-- ARGV[10] heartbeat score: server time the ping arrived (ms)
--
-- The previous cell set's name is read from the pointer, so this script needs a single (non-cluster) Redis,
-- which is what every environment runs.

if ARGV[6] == '1' then
  redis.call('HSET', KEYS[1], 'lat', ARGV[2], 'lng', ARGV[3], 'timestampMs', ARGV[4])
  redis.call('EXPIRE', KEYS[1], ARGV[7])
end

local previousCell = redis.call('GET', KEYS[2])
if previousCell and previousCell ~= KEYS[3] then
  redis.call('SREM', previousCell, ARGV[1])
end
redis.call('SADD', KEYS[3], ARGV[1])
redis.call('EXPIRE', KEYS[3], ARGV[8])
redis.call('SET', KEYS[2], KEYS[3], 'EX', ARGV[8])

redis.call('HSET', KEYS[4], 'lat', ARGV[2], 'lng', ARGV[3], 'timestampMs', ARGV[4])
if ARGV[5] == '' then
  redis.call('HDEL', KEYS[4], 'tenantId')
else
  redis.call('HSET', KEYS[4], 'tenantId', ARGV[5])
end
redis.call('EXPIRE', KEYS[4], ARGV[9])

redis.call('ZADD', KEYS[5], ARGV[10], ARGV[1])
return 1
