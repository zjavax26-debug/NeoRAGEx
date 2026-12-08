-- license:BSD-3-Clause
-- NeoRAGEx frame-based combo recorder and internal player for MAME 0.289.
--
-- Recordings are portable neoragex.combo JSON files stored in the shared
-- app-private neoragex-combos directory. Playback injects digital I/O field
-- values at completed machine-frame boundaries and restores regular inputs
-- when it stops.

local exports = {
    name = "neoragexcombo",
    version = "0.5.1",
    description = "Record and play Neo Geo button sequences by emulated frame",
    license = "BSD-3-Clause",
    author = { name = "NeoRAGEx contributors" }
}

local frame_subscription
local stop_subscription

function exports.startplugin()
    local recording = false
    local capture_failed = false
    local capture_error
    local selected_player = 1
    local ioport
    local screen
    local mapped_inputs = {}
    local events = {}
    local first_frame
    local last_frame
    local last_state_key
    local game_id
    local frame_rate_hz
    local frame_count = 0
    local frame_index = 0
    local current_phase = "idle"

    local saved_combos = {}
    -- stop_recording() is defined before the directory scanner below; forward
    -- declare it so the callback closes over this local, not a nil global.
    local refresh_saved_combos
    local playback
    local current_game_id = "neogeo"
    local MAX_SAVED_COMBOS = 50
    local PLAYBACK_START_GRACE_FRAMES = 3

    local BUTTON_BITS = {
        UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8,
        A = 16, B = 32, C = 64, D = 128,
        START = 256, SELECT = 512, COIN = 1024
    }

    local function find_type(tokens)
        for _, token in ipairs(tokens) do
            for _, input_type in pairs(ioport.types) do
                if input_type.token == token then
                    return input_type
                end
            end
        end
        return nil
    end

    local function map_player_inputs(player)
        local prefix = "P" .. tostring(player) .. "_"
        local definitions = {
            { "UP", { prefix .. "JOYSTICK_UP" } },
            { "DOWN", { prefix .. "JOYSTICK_DOWN" } },
            { "LEFT", { prefix .. "JOYSTICK_LEFT" } },
            { "RIGHT", { prefix .. "JOYSTICK_RIGHT" } },
            { "A", { prefix .. "BUTTON1" } },
            { "B", { prefix .. "BUTTON2" } },
            { "C", { prefix .. "BUTTON3" } },
            { "D", { prefix .. "BUTTON4" } }
        }

        if player == 1 then
            definitions[#definitions + 1] = {
                "START", { "START1", "START", "P1_START" }
            }
            definitions[#definitions + 1] = {
                "SELECT", { "SELECT", "SELECT1", "P1_SELECT" }
            }
        else
            definitions[#definitions + 1] = {
                "START", { "START2", "P2_START" }
            }
            definitions[#definitions + 1] = {
                "SELECT", { "SELECT2", "P2_SELECT" }
            }
        end

        -- Keep arcade Coin separate from the AES controller's SELECT input.
        if player == 1 then
            definitions[#definitions + 1] = { "COIN", { "COIN1" } }
        else
            definitions[#definitions + 1] = { "COIN", { "COIN2" } }
        end

        local result = {}
        for _, definition in ipairs(definitions) do
            local entry = find_type(definition[2])
            if entry then
                result[#result + 1] = {
                    name = definition[1],
                    bit = BUTTON_BITS[definition[1]],
                    input_type = entry.type,
                    player = entry.player,
                    token = entry.token
                }
            end
        end
        return result
    end

    local function map_player_fields(player)
        local result = {}
        local definitions = map_player_inputs(player)

        for _, item in ipairs(definitions) do
            for _, port in pairs(ioport.ports) do
                for _, field in pairs(port.fields) do
                    if field.type == item.input_type
                            and field.player == item.player
                            and not field.is_analog then
                        item.field = field
                        item.input_sequence = field:input_seq("standard")
                        result[item.name] = item
                        break
                    end
                end
                if item.field then
                    break
                end
            end
        end

        return result
    end

    local function current_buttons()
        local buttons = {}
        for _, item in ipairs(mapped_inputs) do
            current_phase = "reading " .. tostring(item.token)
            if ioport:type_pressed(item.input_type, item.player) then
                buttons[#buttons + 1] = item.name
            end
        end
        return buttons
    end

    local function combo_directory()
        local homepath = manager.machine.options.entries.homepath:value()
        local base = homepath and homepath:match("([^;]+)")
        if not base or base == "" then
            base = "."
        end
        return base .. "/neoragex-combos"
    end

    local function ensure_directory(path)
        local attributes = lfs.attributes(path)
        if attributes then
            return attributes.mode == "directory"
        end
        return lfs.mkdir(path) ~= nil
    end

    local function make_filename(directory)
        local timestamp = os.date("%Y%m%d_%H%M%S")
        local base = game_id .. "_" .. timestamp
        local suffix = 1
        local filename = directory .. "/" .. base .. ".ngcombo.json"
        while lfs.attributes(filename) do
            suffix = suffix + 1
            filename = directory .. "/" .. base .. "_" .. tostring(suffix) .. ".ngcombo.json"
        end
        return filename
    end

    local function save_recording()
        if first_frame == nil or last_frame == nil or last_frame < first_frame then
            manager.machine:popmessage("NeoRAGEx: no frames were captured.")
            return false
        end

        local directory = combo_directory()
        if not ensure_directory(directory) then
            manager.machine:popmessage("NeoRAGEx: cannot create combo folder.")
            return false
        end

        local duration = last_frame - first_frame + 1
        local document = {
            format = "neoragex.combo",
            schemaVersion = 1,
            system = "neogeo",
            gameId = game_id,
            name = game_id .. " combo " .. os.date("%Y-%m-%d %H:%M:%S"),
            player = selected_player,
            frameRateHz = frame_rate_hz,
            durationFrames = duration,
            events = events
        }

        local json = require("json")
        local path = make_filename(directory)
        local temporary_path = path .. ".tmp"
        local file, err = io.open(temporary_path, "w")
        if not file then
            manager.machine:popmessage("NeoRAGEx: cannot write combo: " .. tostring(err))
            return false
        end

        local ok, write_error = pcall(function()
            file:write(json.stringify(document, { indent = true }))
            file:close()
        end)
        if not ok then
            pcall(function() file:close() end)
            os.remove(temporary_path)
            manager.machine:popmessage("NeoRAGEx: combo save failed.")
            emu.print_error("[NeoRAGEx Combo Recorder] save failed: " .. tostring(write_error))
            return false
        end

        local renamed, rename_error = os.rename(temporary_path, path)
        if not renamed then
            os.remove(temporary_path)
            manager.machine:popmessage("NeoRAGEx: could not finalize combo: " .. tostring(rename_error))
            emu.print_error("[NeoRAGEx Combo Recorder] rename failed: " .. tostring(rename_error))
            return false
        end

        manager.machine:popmessage(
            string.format("NeoRAGEx: saved %d frames / %d input changes.", duration, #events))
        return true
    end

    local function clear_capture_data()
        events = {}
        first_frame = nil
        last_frame = nil
        last_state_key = nil
        frame_count = 0
        frame_index = 0
    end

    local function reset_recording()
        recording = false
        capture_failed = false
        capture_error = nil
        current_phase = "idle"
        clear_capture_data()
    end

    local function report_error(phase, err)
        local detail = tostring(err):gsub("[%c]", " ")
        capture_error = (tostring(phase) .. ": " .. detail):sub(1, 132)
        if recording then
            -- Keep the session in the recording state until the user
            -- acknowledges it with Stop/Save or Discard. The menu may still
            -- be displaying the item list built before the frame callback.
            capture_failed = true
        end

        local diagnostic = "[NeoRAGEx Combo Recorder] " .. capture_error
        emu.print_error(diagnostic)
        pcall(function()
            manager.machine:logerror(diagnostic .. "\n")
        end)
        manager.machine:popmessage(
            "NeoRAGEx: capture failed (" .. tostring(phase) .. "). Check MAME log.")
    end

    local function start_recording()
        if playback then
            manager.machine:popmessage("NeoRAGEx: stop combo playback before recording.")
            return
        end

        capture_error = nil
        capture_failed = false
        clear_capture_data()

        mapped_inputs = map_player_inputs(selected_player)
        if #mapped_inputs == 0 then
            manager.machine:popmessage("NeoRAGEx: no controller inputs found for this player.")
            return
        end

        -- MAME exposes screens as a device enumerator, not a Lua table.
        screen = nil
        for _, candidate in pairs(manager.machine.screens) do
            screen = candidate
            break
        end
        if not screen then
            manager.machine:popmessage("NeoRAGEx: no emulated screen was found.")
            return
        end

        game_id = string.lower(tostring(emu.romname() or "neogeo"))
        game_id = game_id:gsub("[^a-z0-9_-]", "")
        if game_id == "" then
            game_id = "neogeo"
        end

        frame_rate_hz = tonumber(screen.refresh) or 59.1856
        if frame_rate_hz <= 0 then
            frame_rate_hz = 59.1856
        end

        current_phase = "starting capture"
        recording = true
        manager.machine:popmessage(
            string.format("NeoRAGEx: recording Player %d. Open Combo Recorder to stop and save.", selected_player))
    end

    local function stop_recording(save)
        if not recording then
            manager.machine:popmessage("NeoRAGEx: no active recording.")
            return
        end

        recording = false
        if capture_failed then
            manager.machine:popmessage("NeoRAGEx: failed capture discarded. Check MAME log.")
        elseif save then
            save_recording()
        else
            manager.machine:popmessage("NeoRAGEx: recording discarded.")
        end

        capture_failed = false
        current_phase = "idle"
        clear_capture_data()

        -- Saving has already completed at this point. A list-refresh problem
        -- must not turn a successful recording into a misleading capture error.
        local refreshed, refresh_error = pcall(refresh_saved_combos)
        if not refreshed then
            emu.print_error("[NeoRAGEx Combo Recorder] saved combo list refresh failed: "
                .. tostring(refresh_error))
            manager.machine:popmessage(
                "NeoRAGEx: recording saved, but combo list refresh failed. Use Refresh Saved Combos.")
        end
    end

    local function process_frame()
        current_phase = "checking emulation state"
        if manager.machine.paused then
            return
        end

        current_phase = "sampling controller inputs"
        local buttons = current_buttons()

        current_phase = "building frame state"
        local frame = frame_index
        local state_key = table.concat(buttons, ",")
        if first_frame == nil then
            first_frame = frame
        end

        if state_key ~= last_state_key then
            events[#events + 1] = {
                frame = frame - first_frame,
                buttons = buttons
            }
            last_state_key = state_key
        end

        last_frame = frame
        frame_count = frame_count + 1
        frame_index = frame_index + 1
        current_phase = "idle"
    end

    local function decode_combo_file(path, filename)
        local file, err = io.open(path, "r")
        if not file then
            return nil, tostring(err)
        end

        local raw = file:read("*a")
        file:close()
        if not raw or raw == "" then
            return nil, "empty combo file"
        end

        local json = require("json")
        local document, _, decode_error = json.decode(raw)
        if type(document) ~= "table" then
            return nil, tostring(decode_error or "invalid JSON")
        end
        if document.format ~= "neoragex.combo" or document.schemaVersion ~= 1
                or document.system ~= "neogeo" then
            return nil, "unsupported combo format"
        end
        if type(document.gameId) ~= "string"
                or not document.gameId:match("^[a-z0-9][a-z0-9_-]*$") then
            return nil, "invalid game ID"
        end
        if document.gameId ~= current_game_id then
            return nil, "combo belongs to another game"
        end
        if document.player ~= 1 and document.player ~= 2 then
            return nil, "invalid player number"
        end
        if type(document.durationFrames) ~= "number"
                or document.durationFrames < 1
                or document.durationFrames % 1 ~= 0 then
            return nil, "invalid combo duration"
        end
        if type(document.frameRateHz) ~= "number"
                or document.frameRateHz <= 0 then
            return nil, "invalid frame rate"
        end
        if type(document.events) ~= "table" or #document.events == 0 then
            return nil, "combo has no input events"
        end

        local parsed_events = {}
        local previous_frame = -1
        for _, encoded_event in ipairs(document.events) do
            if type(encoded_event) ~= "table"
                    or type(encoded_event.frame) ~= "number"
                    or encoded_event.frame % 1 ~= 0
                    or encoded_event.frame <= previous_frame
                    or encoded_event.frame >= document.durationFrames
                    or type(encoded_event.buttons) ~= "table" then
                return nil, "invalid event timing or button state"
            end

            local buttons = {}
            local seen = {}
            for _, button in ipairs(encoded_event.buttons) do
                if type(button) ~= "string" or not BUTTON_BITS[button] or seen[button] then
                    return nil, "unknown or duplicate button name"
                end
                seen[button] = true
                buttons[#buttons + 1] = button
            end

            parsed_events[#parsed_events + 1] = {
                frame = encoded_event.frame,
                buttons = buttons
            }
            previous_frame = encoded_event.frame
        end

        if parsed_events[1].frame ~= 0 then
            return nil, "first event must start at frame zero"
        end

        local name = document.name
        if type(name) ~= "string" or name == "" then
            name = filename:gsub("%.ngcombo%.json$", "")
        end

        return {
            file = filename,
            name = name,
            gameId = document.gameId,
            player = document.player,
            frameRateHz = document.frameRateHz,
            durationFrames = document.durationFrames,
            events = parsed_events
        }
    end

    refresh_saved_combos = function()
        saved_combos = {}
        local directory = combo_directory()
        local attributes = lfs.attributes(directory)
        if not attributes or attributes.mode ~= "directory" then
            return
        end

        local filenames = {}
        for filename in lfs.dir(directory) do
            if filename ~= "." and filename ~= ".."
                    and filename:lower():match("%.ngcombo%.json$") then
                filenames[#filenames + 1] = filename
            end
        end
        table.sort(filenames, function(a, b) return a > b end)

        for _, filename in ipairs(filenames) do
            local combo, err = decode_combo_file(directory .. "/" .. filename, filename)
            if combo then
                saved_combos[#saved_combos + 1] = combo
                if #saved_combos >= MAX_SAVED_COMBOS then
                    break
                end
            elseif err ~= "combo belongs to another game" then
                emu.print_error("[NeoRAGEx Combo Player] Skipping "
                    .. filename .. ": " .. tostring(err))
            end
        end
    end

    local function clear_playback_inputs()
        if not playback then
            return
        end
        for button in pairs(playback.active_buttons) do
            local item = playback.input_map[button]
            if item and item.field then
                item.field:clear_value()
            end
        end
        playback.active_buttons = {}
    end

    local function stop_playback(reason)
        if not playback then
            return
        end

        clear_playback_inputs()
        playback = nil

        if reason == "completed" then
            manager.machine:popmessage("NeoRAGEx: combo playback completed.")
        elseif reason == "manual input" then
            manager.machine:popmessage("NeoRAGEx: playback stopped by manual input.")
        elseif reason == "stopped" then
            manager.machine:popmessage("NeoRAGEx: playback stopped.")
        elseif reason == "error" then
            manager.machine:popmessage("NeoRAGEx: playback stopped after an input error.")
        end
    end

    -- Forward declaration: playback startup applies frame-zero input before
    -- the frame callback, so this function must be in lexical scope here.
    local apply_playback_event

    local function start_playback(combo)
        if recording then
            manager.machine:popmessage("NeoRAGEx: save or discard the recording before playback.")
            return false
        end
        if playback then
            manager.machine:popmessage("NeoRAGEx: another combo is already playing.")
            return false
        end
        if combo.gameId ~= current_game_id then
            manager.machine:popmessage("NeoRAGEx: this combo belongs to another game.")
            return false
        end

        local input_map = map_player_fields(combo.player)
        for _, event in ipairs(combo.events) do
            for _, button in ipairs(event.buttons) do
                local item = input_map[button]
                if not item or not item.field then
                    manager.machine:popmessage(
                        "NeoRAGEx: this game does not expose the recorded " .. button .. " input.")
                    return false
                end
            end
        end

        playback = {
            combo = combo,
            input_map = input_map,
            event_index = 2,
            -- The menu callback runs between emulated frames. Apply frame zero
            -- now; count only frames that have actually completed afterwards.
            frames_completed = 0,
            grace_frames = PLAYBACK_START_GRACE_FRAMES,
            active_buttons = {}
        }

        capture_error = nil
        apply_playback_event(combo.events[1])
        manager.machine:popmessage(
            string.format("NeoRAGEx: selected %s (%d frames). Press GAME to close the MAME menu and start playback.",
                combo.name, combo.durationFrames))
        return true
    end

    local function playback_has_manual_input()
        local input = manager.machine.input
        for _, item in pairs(playback.input_map) do
            local sequence = item.input_sequence
            if sequence and not sequence.empty and input:seq_pressed(sequence) then
                return true
            end
        end
        return false
    end

    apply_playback_event = function(event)
        local desired = {}
        for _, button in ipairs(event.buttons) do
            desired[button] = true
        end

        for button in pairs(playback.active_buttons) do
            if not desired[button] then
                playback.input_map[button].field:clear_value()
                playback.active_buttons[button] = nil
            end
        end

        for button in pairs(desired) do
            if not playback.active_buttons[button] then
                playback.input_map[button].field:set_value(1)
                playback.active_buttons[button] = true
            end
        end
    end

    local function process_playback_frame()
        if not playback or manager.machine.paused then
            return
        end

        if playback.grace_frames > 0 then
            playback.grace_frames = playback.grace_frames - 1
        elseif playback_has_manual_input() then
            stop_playback("manual input")
            return
        end

        local sequence = playback.combo
        playback.frames_completed = playback.frames_completed + 1
        if playback.frames_completed >= sequence.durationFrames then
            stop_playback("completed")
            return
        end

        -- The next frame's offset equals the number of frames just completed.
        while playback.event_index <= #sequence.events
                and sequence.events[playback.event_index].frame <= playback.frames_completed do
            apply_playback_event(sequence.events[playback.event_index])
            playback.event_index = playback.event_index + 1
        end
    end

    local function menu_populate()
        local status
        if capture_error then
            status = "Error: " .. capture_error:sub(1, 84)
        elseif recording then
            status = capture_failed and "Capture failed - stop or discard" or "Recording"
        elseif playback and manager.ui.menu_active then
            status = "Close MAME menu with GAME to play"
        elseif playback then
            status = "Playing " .. playback.combo.name:sub(1, 42)
        else
            status = "Ready"
        end

        local player_option = (recording or playback) and "off" or "lr"
        local combo_option = (recording or playback) and "off" or ""
        local items = {
            { "NeoRAGEx Combo Recorder", "", "off" },
            { "---", "", "off" },
            {
                recording and "Stop and Save Recording" or "Start Recording",
                "",
                (playback and not recording) and "off" or ""
            },
            { "Discard Recording", "", recording and "" or "off" },
            {
                "Stop Playback",
                playback and "Playing" or "Not playing",
                playback and "" or "off"
            },
            { "Recorded frames", tostring(frame_count), "off" },
            { "Input changes", tostring(#events), "off" },
            { "Mapped controls", tostring(#mapped_inputs), "off" },
            { "Player", tostring(selected_player), player_option },
            { "Status", status, "off" },
            { "---", "", "off" },
            { "Saved Combos - " .. current_game_id, tostring(#saved_combos), "off" },
            { "Refresh Saved Combos", "", combo_option }
        }

        if #saved_combos == 0 then
            items[#items + 1] = { "No saved combos for this game", "", "off" }
        else
            for _, combo in ipairs(saved_combos) do
                local label = combo.name:sub(1, 48)
                    .. " (" .. tostring(combo.durationFrames) .. "f)"
                items[#items + 1] = { label, "Player " .. tostring(combo.player), combo_option }
            end
        end

        return items
    end

    local function menu_callback_impl(index, event)
        if event == "back" then
            return false
        end

        if index == 3 and event == "select" then
            if recording then
                stop_recording(true)
            elseif not playback then
                local ok, err = pcall(start_recording)
                if not ok then
                    recording = false
                    capture_failed = false
                    report_error("start", err)
                end
            end
            return true
        elseif index == 4 and event == "select" then
            if recording then
                stop_recording(false)
            end
            return true
        elseif index == 5 and event == "select" then
            stop_playback("stopped")
            return true
        elseif index == 9 and not recording and not playback
                and (event == "left" or event == "right" or event == "select") then
            selected_player = (selected_player == 1) and 2 or 1
            return true
        elseif index == 13 and event == "select" then
            refresh_saved_combos()
            manager.machine:popmessage(
                "NeoRAGEx: found " .. tostring(#saved_combos) .. " saved combo(s) for " .. current_game_id .. ".")
            return true
        elseif index >= 14 and event == "select" and not recording and not playback then
            local combo = saved_combos[index - 13]
            if combo then
                local ok, result = pcall(start_playback, combo)
                if not ok then
                    stop_playback("error")
                    report_error("playback start", result)
                end
            end
            return true
        end
        return false
    end

    local function menu_callback(index, event)
        local ok, result = pcall(menu_callback_impl, index, event)
        if not ok then
            report_error("menu action", result)
            return true
        end
        return result
    end

    local function machine_start()
        ioport = manager.machine.ioport
        current_game_id = string.lower(tostring(emu.romname() or "neogeo"))
        current_game_id = current_game_id:gsub("[^a-z0-9_-]", "")
        if current_game_id == "" then
            current_game_id = "neogeo"
        end
        reset_recording()
        playback = nil
        refresh_saved_combos()
    end

    local function machine_stop()
        if playback then
            stop_playback("stopped")
        end
        if recording then
            stop_recording(true)
        end
        ioport = nil
        screen = nil
        mapped_inputs = {}
        saved_combos = {}
    end

    local function process_frame_guarded()
        if recording and not capture_failed then
            local ok, err = pcall(process_frame)
            if not ok then
                report_error(current_phase, err)
            end
        elseif playback then
            local ok, err = pcall(process_playback_frame)
            if not ok then
                stop_playback("error")
                report_error("playback", err)
            end
        end
    end

    frame_subscription = emu.add_machine_frame_notifier(process_frame_guarded)
    stop_subscription = emu.add_machine_stop_notifier(machine_stop)
    emu.register_prestart(machine_start)
    emu.register_menu(menu_callback, menu_populate, "NeoRAGEx Combo Recorder")
end

return exports
