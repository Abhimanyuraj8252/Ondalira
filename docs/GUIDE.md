# Ondalira test guide

Use a disposable Android device or emulator and media you have permission to use. The standard debug application ID is `io.github.abhimanyuraj8252.ondalira.debug`. This build requires Android 8.0 or later. Different CI runs may use different debug keys. Keep local settings backed up before testing an upgrade.

| Check | What to do | Expected result |
| --- | --- | --- |
| Library visibility | Extract the filter fixture with dot-prefixed paths intact. Open Library → A–Z → Filters. Try both switches off, hidden only, .nomedia only, and both on. | The fixture shows 1, 3, 2, and 5 clips respectively in modes with access to the files. Audio Files is independent. The marker itself is never displayed. |
| NEW and resume | Play the 20-minute clip for two seconds. Return to Library, then reopen the clip. | NEW clears with the default policy. The clip retains its resume position and stays unwatched. |
| Batch edit | Import the 50-item fixture separately. Select the clips, open Watch status, choose Clear NEW, and then Undo. | Undo restores the previous NEW state. Clearing the badge keeps the saved playback position. |
| Download links | Open Downloads → Download links in bulk. Paste one URL per line or choose a UTF-8 text file. Review supported links and deselect any you wish to skip. | Invalid lines are identified by number. Duplicate lines are skipped. Selected links join the existing queue. |
| Failed jobs | Open Downloads → Needs attention → Retry all failed. | Failed jobs return to the queue. Completed and cancelled jobs stay as they were. |
| Quick Scene | Open Settings → Plugins, install Quick Scene, read its permissions, and enable it. Open a local video → Bookmarks → Save current scene. | A timestamped bookmark appears. Pause or disable the extension to remove its action. Existing bookmarks remain. |
| Bookmark preset | With Quick Scene installed, edit its label and export the JSON. Import the preset and review the sample bookmark before saving. | The selected label appears on the next saved bookmark. The recipe describes a single host action and contains no executable code. |
| Settings restore | Open Settings → Advanced → Backup & Restore. Export selected categories and then open the XML through Import Settings. | Review shows the version and eligible setting count before applying a merge. Server entries are optional and credentials must be entered again. |

Record the build revision, device model, Android version and observed result for each check. See [status](STATUS.md), [verification matrix](TEST_MATRIX.md), and [release gates](RELEASE.md).

## Create a player action

Open Settings → Plugins → Player actions → Create. Enter a unique ID such as study-note, a button title and a timestamp label. Choose Save bookmark or Show timestamp only. Review the example, install, then enable the switch. During playback open Chapters and tap the title. Pause all extensions temporarily suppresses every action. Removing an action keeps saved bookmarks.

Export writes one unsigned API 1 JSON file without grants. Import JSON accepts files up to 4096 bytes. Try sdk/samples/actions/study-note.json and elapsed.json. Up to 24 local actions can be installed. This host accepts only the two listed operations. JS, Lua, WASM and Kotlin packages cannot run here.

## Download sources

Filter by direct and server transfers or yt-dlp. Retry failed applies to the selected source, including failed jobs outside a text search. Completed A–Z sorts titles within each source while series retain their episode order.

## Skip recovery

After a skip, tap Undo skip within six seconds to return to the previous position. The skipped marker stays suppressed for this playback. Changing media clears Undo. Preview markers require a manual tap.
