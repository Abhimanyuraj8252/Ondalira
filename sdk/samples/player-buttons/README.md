# Ondalira player controls

These five optional Lua controls use the existing trusted mpv Custom buttons feature. They do not run inside the declarative Plugins host. They start disabled and use no external services. Only import script sources you trust. The Plugins pause switch has no effect on legacy Lua controls.

1. Open Settings and search for Custom buttons. Export your existing slots first.
2. Choose Import and select Ondalira-Controls.xml. Deselect slots you want to keep. Import replaces selected slots.
3. Enable only the controls you want, then reopen the player.

| Control | Tap | Hold |
| --- | --- | --- |
| Chapter | Next chapter | Previous chapter |
| Intro | Mark start, then end. Tap again inside that range to skip. | Undo the skip or clear the range |
| Study | Display the current primary and secondary subtitle for five seconds | Replay from just before the primary cue |
| Anime at Night | Cap volume at 45 and enlarge subtitles. Tap again to restore. | Restore without overwriting a manual volume change |
| Stream info | Show codec, hardware decoder and dropped frames | Show buffer duration and bitrate |

Intro markers reset on file change. Study needs active text subtitle tracks. The player must support seeking. Decoder values depend on the underlying stream. The XML has been exercised with a Lua fake host. Physical-device controls and renderer behavior are unverified.

Run the harness on a trusted checkout using Python 3 and texlua with `python3 sdk/test_controls.py`.
