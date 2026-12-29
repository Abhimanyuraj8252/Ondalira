-- Restricted Lua chapter marker sample for Ondalira
local mp = require 'mp'

local function mark_chapter_bookmark()
  local pos = mp.get_property_number('time-pos', 0)
  local title = mp.get_property('media-title', 'Episode')
  mp.osd_message(string.format('Ondalira Chapter Note: %s @ %ds', title, math.floor(pos)), 2.5)
end

mp.add_key_binding('Ctrl+b', 'ondalira-mark-chapter', mark_chapter_bookmark)
