-- license:BSD-3-Clause
-- NeoRAGEx frame-based combo recorder for MAME 0.289.
--
-- This plugin records the actual emulated input state once per completed
-- emulation frame. It writes the portable neoragex.combo JSON format.

local exports = {
    name = "neoragexcombo",
    version = "0.3.0",
    description = "NeoRAGEx frame-based combo recorder",
    license = "BSD-3-Clause",
    author = { name = "NeoRAGEx contributors" }
}

local frame_subscription
local stop_subscription

function exports.startplugin()
    local recording = false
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
            local input_type = find_type(definition[2])
            if input_type then
                result[#result + 1] = {
                    name = definition[1],
                    bit = BUTTON_BITS[definition[1]],
                    input_type = input_type
                }
            end
        end
        return result
    end

    local function current_buttons()
        local buttons = {}
        for _, item in ipairs(mapped_inputs) do
            if ioport:type_pressed(item.input_type) then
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
        if not first_frame or not last_frame or last_frame < first_frame then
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
            return false
        end

        local renamed, rename_error = os.rename(temporary_path, path)
        if not renamed then
            os.remove(temporary_path)
            manager.machine:popmessage("NeoRAGEx: could not finalize combo: " .. tostring(rename_error))
            return false
        end

        manager.machine:popmessage(
            string.format("NeoRAGEx: saved %d frames / %d input changes.", duration, #events))
        return true
    end

    local function reset_recording()
        recording = false
        events = {}
        first_frame = nil
        last_frame = nil
        last_state_key = nil
        frame_count = 0
    end

    local function start_recording()
        mapped_inputs = map_player_inputs(selected_player)
        if #mapped_inputs == 0 then
            manager.machine:popmessage("NeoRAGEx: no controller inputs found for this player.")
            return
        end

        -- MAME exposes screens as a device enumerator, not a Lua table.
        -- Device enumerators must be traversed with pairs(); next() cannot
        -- iterate them directly and raises an error in MAME 0.289.
        screen = nil
        local screen_tag
        for tag, candidate in pairs(manager.machine.screens) do
            screen_tag = tag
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

        events = {}
        first_frame = nil
        last_frame = nil
        last_state_key = nil
        frame_count = 0
        recording = true
        manager.machine:popmessage(
            string.format("NeoRAGEx: recording Player %d. Open Combo Recorder to stop and save.", selected_player))
    end

    local function stop_recording(save)
        if not recording then
            return
        end
        recording = false
        if save then
            save_recording()
        else
            manager.machine:popmessage("NeoRAGEx: recording discarded.")
        end
        reset_recording()
    end

    local function process_frame()
        if not recording or manager.machine.paused then
            return
        end

        local frame = screen.frame_number
        if last_frame and frame <= last_frame then
            return
        end

        local buttons = current_buttons()
        local state_key = table.concat(buttons, ",")
        if not first_frame then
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
    end

    local function menu_populate()
        local items = {
            { "NeoRAGEx Combo Recorder", "", "off" },
            { "---", "", "off" }
        }

        if recording then
            items[#items + 1] = { "Stop and Save Recording", "", "" }
            items[#items + 1] = { "Discard Recording", "", "" }
            items[#items + 1] = {
                "Recorded frames", tostring(frame_count), "off"
            }
            items[#items + 1] = {
                "Input changes", tostring(#events), "off"
            }
            items[#items + 1] = {
                "Player", tostring(selected_player), "off"
            }
        else
            items[#items + 1] = { "Start Recording", "", "" }
            items[#items + 1] = {
                "Player", tostring(selected_player), "lr"
            }
        end
        return items
    end

    local function menu_callback_impl(index, event)
        if event == "back" then
            return false
        end

        if recording then
            if index == 3 and event == "select" then
                stop_recording(true)
                return true
            elseif index == 4 and event == "select" then
                stop_recording(false)
                return true
            end
            return false
        end

        if index == 3 and event == "select" then
            local ok, err = pcall(start_recording)
            if not ok then
                recording = false
                local detail = tostring(err):gsub("[%c]", " ")
                emu.print_error("[NeoRAGEx Combo Recorder] start failed: " .. tostring(err))
                manager.machine:popmessage("NeoRAGEx start error: " .. detail:sub(1, 112))
            end
            return true
        elseif index == 4 and ((event == "left") or (event == "right") or (event == "select")) then
            selected_player = (selected_player == 1) and 2 or 1
            return true
        end
        return false
    end

    local function menu_callback(index, event)
        local ok, result = pcall(menu_callback_impl, index, event)
        if not ok then
            recording = false
            emu.print_error("[NeoRAGEx Combo Recorder] menu callback failed: " .. tostring(result))
            manager.machine:popmessage("NeoRAGEx: menu action failed. Check the MAME log.")
            return true
        end
        return result
    end

    local function machine_start()
        ioport = manager.machine.ioport
        reset_recording()
    end

    local function machine_stop()
        if recording then
            stop_recording(true)
        end
        ioport = nil
        screen = nil
        mapped_inputs = {}
    end

    local function process_frame_guarded()
        if not recording then
            return
        end

        local ok, err = pcall(process_frame)
        if not ok then
            recording = false
            emu.print_error("[NeoRAGEx Combo Recorder] frame capture failed: " .. tostring(err))
            manager.machine:popmessage("NeoRAGEx: recording stopped because of an input error. Check the MAME log.")
        end
    end

    frame_subscription = emu.add_machine_frame_notifier(process_frame_guarded)
    stop_subscription = emu.add_machine_stop_notifier(machine_stop)
    emu.register_prestart(machine_start)
    emu.register_menu(menu_callback, menu_populate, "NeoRAGEx Combo Recorder")
end

return exports
