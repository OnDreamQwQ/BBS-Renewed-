-- SPDX-License-Identifier: MIT
-- Manual Scripts-menu state, never fusion:Execute: that would occupy Fusion's shared executor.
-- Transport architecture: AutoSubs / davinci-resolve-lua-mcp. No idle prefs writes or heartbeat.
return function(app, config)
    assert(app, 'BBS Link: no in-application Resolve object')
    local json = assert(loadfile(config.runtime .. '/bbs_json.lua'))()
    local create_dispatch = assert(loadfile(config.runtime .. '/bbs_objects.lua'))()
    local clients = {}
    local fusion = assert(app:Fusion(), 'BBS Link: Fusion context unavailable')
    local session = tostring(bmd.createuuid())
    local prefix = config.prefix
    local request_path = config.mailbox .. '/request.lua'
    local function hex(text) return (text:gsub('.', function(c) return string.format('%02x', c:byte()) end)) end
    fusion:SetPrefs(prefix .. '.Session', config.token .. ':' .. session)
    assert(fusion:SavePrefs() ~= false, 'BBS Link: cannot publish Lua session')
    print('BBS Link Free: ready, project API ' .. app:GetProductName())
    local last_id, last_error, pending_reply, pending_action, saved_at
    local function publish()
        fusion:SetPrefs(prefix .. '.Reply', pending_reply)
        local ok, result = pcall(function() return fusion:SavePrefs() end)
        if not ok or result == false then print('BBS Link Free: reply flush failed, retrying') end
        saved_at = bmd.gettime()
    end
    while true do
        if fusion:GetPrefs(prefix .. '.Session') ~= config.token .. ':' .. session then return end
        if bmd.fileexists(request_path) then
            local chunk, error_text = loadfile(request_path)
            if chunk then
                if type(setfenv) == 'function' then pcall(setfenv, chunk, {}) end
                local valid, request = pcall(chunk)
                if valid and type(request) == 'table' and request.token == config.token then
                    if request.session ~= session then
                        if fusion:GetPrefs(prefix .. '.Session') ~= config.token .. ':' .. session then return end
                    elseif type(request.id) == 'string' and request.id ~= last_id then
                        last_id = request.id -- an executed mutation is never replayed for a failed disk flush
                        assert(type(request.client) == 'string', 'BBS Link: missing client identity')
                        local dispatch = clients[request.client]
                        if not dispatch then dispatch = create_dispatch(app); clients[request.client] = dispatch end
                        local ok, value, action
                        if request.op == 'close' then clients[request.client] = nil; ok, value = true, true
                        else ok, value, action = pcall(dispatch, request) end
                        local reply = {id = request.id, session = session, ok = ok}
                        if ok then reply.value = value else reply.error = tostring(value) end
                        local encoded, body = pcall(json, reply)
                        if not encoded or #body > 192 * 1024 then
                            body = json({id=request.id, session=session, ok=false, error='Lua reply could not be encoded or exceeds 192 KiB'})
                        end
                        pending_reply = session .. ':' .. request.id .. ':' .. hex(body)
                        pending_action = ok and action or nil
                        publish()
                    elseif request.id == last_id and pending_reply and bmd.gettime() - saved_at >= 0.1 then
                        publish() -- retry only delivery; never repeat a mutation
                    end
                elseif not valid and tostring(request) ~= last_error then
                    last_error = tostring(request)
                    print('BBS Link Free: invalid request: ' .. last_error)
                end
            elseif error_text ~= last_error then
                last_error = error_text
                print('BBS Link Free: cannot load request: ' .. tostring(error_text))
            end
        elseif pending_reply then
            -- Deleting the request acknowledges its reply. Idle means no prefs calls/writes.
            pending_reply = nil
            if pending_action then
                print('BBS Link Free: ' .. pending_action)
                if pending_action == 'quit' then app:Quit() end
                return
            end
        end
        bmd.wait(0.01)
    end
end
