-- Moves a guest cart into a customer's cart after login, in one step, then deletes the guest cart.
-- KEYS[1] = cart:guest:{guestId}, KEYS[2] = cart:user:{userId}
-- ARGV[1] = most of one item, ARGV[2] = most lines in a cart, ARGV[3] = expiry of the customer's cart (0 = none)
-- Quantities of an item in both carts are added, up to the most of one item. Guest lines keep their order and go
-- after the customer's own. Returns how many guest lines didn't fit because the cart had the most lines.
local guest, user = KEYS[1], KEYS[2]
local maxQty, maxLines, ttl = tonumber(ARGV[1]), tonumber(ARGV[2]), tonumber(ARGV[3])

local fields = redis.call('HGETALL', guest)
if #fields == 0 then
  return 0
end
local quantities, positions = {}, {}
for i = 1, #fields, 2 do
  local f, v = fields[i], fields[i + 1]
  if string.sub(f, 1, 2) == 'q:' then
    quantities[string.sub(f, 3)] = tonumber(v)
  elseif string.sub(f, 1, 2) == 'p:' then
    positions[string.sub(f, 3)] = tonumber(v)
  end
end
local ids = {}
for id in pairs(quantities) do
  table.insert(ids, id)
end
table.sort(ids, function(a, b) return (positions[a] or 0) < (positions[b] or 0) end)

local dropped = 0
local lines = (redis.call('HLEN', user) - redis.call('HEXISTS', user, 'seq')) / 2
for _, id in ipairs(ids) do
  local qField = 'q:' .. id
  local current = tonumber(redis.call('HGET', user, qField) or '0')
  if current > 0 then
    redis.call('HSET', user, qField, math.min(current + quantities[id], maxQty))
  elseif lines < maxLines then
    redis.call('HSET', user, qField, math.min(quantities[id], maxQty))
    redis.call('HSET', user, 'p:' .. id, redis.call('HINCRBY', user, 'seq', 1))
    lines = lines + 1
  else
    dropped = dropped + 1
  end
end
redis.call('DEL', guest)
if ttl > 0 then
  redis.call('EXPIRE', user, ttl)
end
return dropped
