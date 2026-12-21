-- Adds to or sets the quantity of one cart line in one step, so two pods changing the same cart can't lose a change.
-- KEYS[1] = cart:user:{userId} or cart:guest:{guestId}
-- ARGV[1] = catalog item id, ARGV[2] = quantity, ARGV[3] = 'add' or 'set',
-- ARGV[4] = most of one item, ARGV[5] = most lines in a cart, ARGV[6] = expiry in seconds (0 = none)
-- Fields: q:{id} = quantity, p:{id} = position (order first added), seq = last position used.
-- Returns the new quantity, -1 if it would go over the most of one item, -2 if the cart already has the most lines.
local key, id = KEYS[1], ARGV[1]
local n, mode = tonumber(ARGV[2]), ARGV[3]
local maxQty, maxLines, ttl = tonumber(ARGV[4]), tonumber(ARGV[5]), tonumber(ARGV[6])
local qField, pField = 'q:' .. id, 'p:' .. id

local current = tonumber(redis.call('HGET', key, qField) or '0')
local new = n
if mode == 'add' then
  new = current + n
end

if new <= 0 then
  redis.call('HDEL', key, qField, pField)
  if redis.call('HLEN', key) <= 1 then
    redis.call('DEL', key)
  elseif ttl > 0 then
    redis.call('EXPIRE', key, ttl)
  end
  return 0
end
if new > maxQty then
  return -1
end
if current == 0 then
  local lines = (redis.call('HLEN', key) - redis.call('HEXISTS', key, 'seq')) / 2
  if lines >= maxLines then
    return -2
  end
  redis.call('HSET', key, pField, redis.call('HINCRBY', key, 'seq', 1))
end
redis.call('HSET', key, qField, new)
if ttl > 0 then
  redis.call('EXPIRE', key, ttl)
end
return new
