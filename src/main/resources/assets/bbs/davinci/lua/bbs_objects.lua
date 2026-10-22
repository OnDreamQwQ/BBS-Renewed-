-- SPDX-License-Identifier: MIT
-- Resolve's supported in-app Lua API; object identities stay inside this script session.
return function(app)
    local objects, reverse = {[0] = app}, {[app] = 0}
    local next_id = 1

    local function pack(value, force_map, seen)
        local kind = type(value)
        if kind == 'userdata' or (kind == 'table' and getmetatable(value) ~= nil) then
            local id = reverse[value]
            if id == nil then
                id, next_id = next_id, next_id + 1
                objects[id], reverse[value] = value, id
            end
            return {_bbs_ref = id}
        end
        if kind ~= 'table' then return value end
        assert(not seen[value], 'Cyclic Resolve API table')
        seen[value] = true
        local count, array = 0, not force_map
        for key in pairs(value) do
            if key ~= '__flags' then
                count = count + 1
                if type(key) ~= 'number' or key < 1 or key % 1 ~= 0 then array = false end
            end
        end
        for index = 1, count do if value[index] == nil then array = false end end
        if count == 0 and value.__flags == nil then array = false end
        local out = {}
        if array then
            for index = 1, count do out[index] = pack(value[index], false, seen) end
        else
            for key, item in pairs(value) do
                if key ~= '__flags' then out[#out + 1] = {pack(key, false, seen), pack(item, false, seen)} end
            end
        end
        seen[value] = nil
        return array and {_bbs_seq = out} or {_bbs_map = out}
    end

    local function unpack_value(value)
        if type(value) ~= 'table' then return value end
        if value._bbs_ref ~= nil then return assert(objects[value._bbs_ref], 'Expired Resolve object') end
        local out = {}
        for key, item in pairs(value) do out[key] = unpack_value(item) end
        return out
    end

    local function dispatch(request)
        for _, id in ipairs(request.release or {}) do
            if id ~= 0 and objects[id] ~= nil then reverse[objects[id]], objects[id] = nil, nil end
        end
        if request.op == 'stop' then
            if request.save then
                local manager = app:GetProjectManager()
                if manager and manager:GetCurrentProject() then assert(manager:SaveProject(), 'Resolve did not save its project') end
            end
            return true, 'stop'
        end
        if request.op == 'stats' then
            local count = 0
            for _ in pairs(objects) do count = count + 1 end
            return {objects = count}
        end
        if request.op == 'get' then
            assert(request.target == 0 and type(request.key) == 'string'
                and request.key:match('^EXPORT_[A-Z0-9_]+$'), 'Invalid Resolve export constant')
            local value = app[request.key]
            assert(type(value) == 'number', 'Resolve export constant unavailable: ' .. request.key)
            return value
        end
        assert(request.op == 'call', 'Unknown BBS Lua operation')
        assert(type(request.method) == 'string' and request.method:match('^[A-Za-z][A-Za-z0-9_]*$'), 'Invalid API method')
        local object = assert(objects[request.target], 'Unknown Resolve object')
        if object == app and request.method == 'Quit' then return true, 'quit' end
        local method = object[request.method]
        assert(type(method) == 'function', 'Resolve API method unavailable: ' .. request.method)
        local args = unpack_value(request.args or {})
        local result = method(object, unpack(args, 1, request.argc or 0))
        return pack(result, request.map == true, {})
    end
    return dispatch
end
