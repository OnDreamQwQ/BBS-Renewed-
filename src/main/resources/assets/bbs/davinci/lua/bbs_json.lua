-- SPDX-License-Identifier: MIT
-- JSON string/number conventions adapted from saadk408/davinci-resolve-lua-mcp,
-- a10acbc33b5fc3976832d575425c7b35ae1432af, bridge/resolve_mcp_bridge.lua.
-- Copyright (c) 2026 Saad Khan. See LICENSE.resolve-lua-mcp.txt. BBS: encoder only.
local function quote(text)
    return '"' .. text:gsub('[%c"\\]', function(c)
        if c == '"' then return '\\"' end
        if c == '\\' then return '\\\\' end
        return string.format('\\u%04x', c:byte())
    end) .. '"'
end

local function encode(value, seen)
    local kind = type(value)
    if value == nil then return 'null' end
    if kind == 'string' then return quote(value) end
    if kind == 'boolean' then return value and 'true' or 'false' end
    if kind == 'number' then
        if value ~= value or value == math.huge or value == -math.huge then return 'null' end
        return string.format('%.17g', value)
    end
    assert(kind == 'table', 'Unsupported JSON value: ' .. kind)
    assert(not seen[value], 'Cyclic JSON value')
    seen[value] = true
    local count, array = 0, true
    for key in pairs(value) do
        count = count + 1
        if type(key) ~= 'number' or key < 1 or key % 1 ~= 0 then array = false end
    end
    for index = 1, count do if value[index] == nil then array = false end end
    local out = {}
    if array and count > 0 then
        for index = 1, count do out[index] = encode(value[index], seen) end
    else
        for key, item in pairs(value) do
            assert(type(key) == 'string', 'Protocol object key must be a string')
            out[#out + 1] = quote(key) .. ':' .. encode(item, seen)
        end
    end
    seen[value] = nil
    return (array and count > 0) and ('[' .. table.concat(out, ',') .. ']') or ('{' .. table.concat(out, ',') .. '}')
end

return function(value) return encode(value, {}) end
