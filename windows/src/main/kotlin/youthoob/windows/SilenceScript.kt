package youthoob.windows

/**
 * A small script that mpv runs. It plays quiet parts fast, and needs the filter [SILENCE_FILTER]. This happens inside mpv,
 * because asking over the pipe would notice the end of a pause too late and swallow the first word after it.
 *
 * The app sets `user-data/youthoob-silence` to "yes" or "no" and `user-data/youthoob-speed` to the speed the user chose,
 * and reads the seconds saved in this video from `user-data/youthoob-saved`.
 */
internal val SILENCE_SCRIPT = """
local FAST, WAIT = 5, 0.4
local on, base, fast, saved = false, 1, false, 0
local last_start, last_end

local function speed() return fast and math.max(FAST, base) or base end

local function go(quiet)
  if quiet == fast then return end
  fast = quiet
  mp.set_property_number("speed", speed())
end

mp.observe_property("af-metadata/silence", "native", function(_, found)
  if not found then last_start, last_end = nil, nil; return end
  local s, e = tonumber(found["lavfi.silence_start"]), tonumber(found["lavfi.silence_end"])
  local starts, ends = s ~= nil and s ~= last_start, e ~= nil and e ~= last_end
  if ends and s and e > s and on then
    saved = saved + math.max(0, e - s - WAIT) * (1 / base - 1 / math.max(FAST, base))
    mp.set_property_native("user-data/youthoob-saved", saved)
  end
  last_start, last_end = s, e
  if starts and not (ends and e > s) then go(on) elseif ends then go(false) end
end)
mp.observe_property("user-data/youthoob-silence", "native", function(_, value)
  on = value == "yes"
  if not on then go(false) end
end)
mp.observe_property("user-data/youthoob-speed", "native", function(_, value)
  base = tonumber(value) or 1
  mp.set_property_number("speed", speed())
end)
mp.register_event("seek", function() go(false) end)
mp.register_event("start-file", function()
  saved = 0
  mp.set_property_native("user-data/youthoob-saved", 0)
  go(false)
end)
""".trimIndent()

/** Finds parts that stay below -32 dB for 0.4 seconds. */
const val SILENCE_FILTER = "@silence:lavfi=[silencedetect=n=-32dB:d=0.4]"
