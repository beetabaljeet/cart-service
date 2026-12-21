-- Takes what an order bought out of the customer's cart, once per event, for order.confirmed.
-- KEYS[1] = cart:user:{customerId}, KEYS[2] = cart:processed:{eventId}
-- ARGV[1] = how long to remember the event id, in seconds; ARGV[2], ARGV[3], ... = item id, quantity bought, ...
-- The bought quantity is subtracted rather than the line deleted, so items the customer added after checking out
-- stay. Returns -1 if this event was already applied, else how many lines were removed.
if not redis.call('SET', KEYS[2], '1', 'NX', 'EX', tonumber(ARGV[1])) then
  return -1
end
local key = KEYS[1]
local removed = 0
for i = 2, #ARGV, 2 do
  local id, bought = ARGV[i], tonumber(ARGV[i + 1])
  local current = tonumber(redis.call('HGET', key, 'q:' .. id) or '0')
  if current > 0 then
    if current - bought <= 0 then
      redis.call('HDEL', key, 'q:' .. id, 'p:' .. id)
      removed = removed + 1
    else
      redis.call('HSET', key, 'q:' .. id, current - bought)
    end
  end
end
if redis.call('HLEN', key) <= 1 then
  redis.call('DEL', key)
end
return removed
