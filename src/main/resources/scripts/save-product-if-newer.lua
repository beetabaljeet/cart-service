-- KEYS[1] = cart:product:{id}, ARGV[1] = the copy as JSON, ARGV[2] = its version.
-- Catalog's version only goes up, so an older or repeated item.updated changes nothing.
local current = redis.call('GET', KEYS[1])
if current then
  local ok, decoded = pcall(cjson.decode, current)
  if ok and decoded['version'] ~= nil and tonumber(decoded['version']) >= tonumber(ARGV[2]) then
    return 0
  end
end
-- A plain SET also removes the expiry of a copy that was read straight from catalog.
redis.call('SET', KEYS[1], ARGV[1])
return 1
