# SPDX-License-Identifier: AGPL-3.0-or-later
"""Exercise the XML button bodies with a small local fake mpv host."""
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET

source = Path(__file__).parent/'samples/player-buttons/Ondalira-Controls.xml'
buttons = ET.parse(source).getroot().findall('button')
assert len(buttons) == 5
code = """
local props={chapter=0,chapters=2,seekable=true,volume=80,['sub-scale']=1,['sub-start']=10,
 ['sub-text']='A',['secondary-sub-text']='B'}
local events={}
local message=''
local function get(k,d) if props[k]==nil then return d end return props[k] end
function is_active_instance() return true end
mp={get_property=get,get_property_number=get,get_property_bool=get,
 set_property_number=function(k,v) props[k]=v end,
 register_event=function(k,v) events[k]=v end,
 commandv=function(k,v) assert(k=='seek') props['time-pos']=tonumber(v) end,
 osd_message=function(v) message=v end}
"""
for i,b in enumerate(buttons):
    assert b.attrib['slot']==str(i) and b.findtext('enabled')=='false'
    code += b.findtext('onStartup')+'\n'
    for name,tag in [('tap','content'),('hold','longPressContent')]:
        code += f'function {name}{i}()\n{b.findtext(tag)}\nend\n'
code += """
tap0();tap0();assert(props.chapter==1);hold0();assert(props.chapter==0)
props['time-pos']=5;tap1();props['time-pos']=40;tap1();props['time-pos']=12;tap1()
assert(props['time-pos']==40);hold1();assert(props['time-pos']==12)
events['start-file']();tap1();assert(props['time-pos']==12)
tap2();assert(message=='A\\nB');hold2();assert(props['time-pos']==9.85)
tap3();assert(props.volume==45);hold3();assert(props.volume==80)
tap3();props.volume=30;events['end-file']();assert(props.volume==30 and props['sub-scale']==1)
tap4();assert(message:match('Dropped'));hold4();assert(message:match('Buffered'))
print('PASS five controls, tap, hold, reset, user volume override')
"""
with tempfile.TemporaryDirectory() as tmp:
    path=Path(tmp)/'controls.lua'
    path.write_text(code,encoding='utf-8')
    subprocess.run(['texlua',str(path)],check=True,timeout=8)
