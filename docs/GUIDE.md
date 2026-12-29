# Ondalira test guide

Use a disposable Android device or emulator and media you have permission to use. The standard debug application ID is `io.github.abhimanyuraj8252.ondalira.debug`. This build requires Android 8.0 or later. Different CI runs may use different debug keys. Keep local settings backed up before testing an upgrade.

| Check | What to do | Expected result |
| --- | --- | --- |
| Library visibility | Extract the filter fixture with dot-prefixed paths intact. Open Library → A–Z → Filters. Try both switches off, hidden only, .nomedia only, and both on. | The fixture shows 1, 3, 2, and 5 clips respectively in modes with access to the files. Audio Files is independent. The marker itself is never displayed. |
| NEW and resume | Play the 20-minute clip for two seconds. Return to Library, then reopen the clip. | NEW clears with the default policy. The clip retains its resume position and stays unwatched. |
| Batch edit | Import the 50-item fixture separately. Select the clips, open Watch status, choose Clear NEW, and then Undo. | Undo restores the previous NEW state. Clearing the badge keeps the saved playback position. |
| Download links | Open Downloads → Add links. Paste one URL per line or choose a UTF-8 text file. Review supported links and deselect any you wish to skip. | Invalid lines are identified by number. Duplicate lines are skipped. Selected links join the existing queue. |
| Failed jobs | Open Downloads → Needs attention → Retry failed. | Failed jobs return to the queue. Completed and cancelled jobs stay as they were. |
| Quick Scene | Open Settings → Plugins, install Quick Scene, read its permissions, and enable it. Open a local video → Bookmarks → Save current scene. | A timestamped bookmark appears. Pause or disable the extension to remove its action. Existing bookmarks remain. |
| Bookmark preset | With Quick Scene installed, edit its label and export the JSON. Import the preset and review the sample bookmark before saving. | The selected label appears on the next saved bookmark. The recipe describes a single host action and contains no executable code. |
| Settings restore | Open Settings → Advanced → Backup & Restore. Export selected categories and then open the XML through Import Settings. | Review shows the version and eligible setting count before applying a merge. Server entries are optional and credentials must be entered again. |

Record the build revision, device model, Android version and observed result for each check. See [status](STATUS.md), [verification matrix](TEST_MATRIX.md), and [release gates](RELEASE.md).

## Create a player action

Open Settings → Plugins → Player actions → Create. Enter a unique ID such as study-note, a button title and a timestamp label. Choose Save bookmark or Show timestamp only. Review the example, install, then enable the switch. During playback open Chapters and tap the title. Pause all extensions temporarily suppresses every action. Removing an action keeps saved bookmarks.

Export writes one unsigned API 1 JSON file without grants. Install file accepts files up to 4096 bytes. Try sdk/samples/actions/study-note.json and elapsed.json. Up to 24 local actions can be installed. Preview 09 also supports an experimental isolated JavaScript time formatter. General JS, Lua, WASM and Kotlin packages cannot run here.

## Download sources

Filter by direct and server transfers or yt-dlp. Retry failed applies to the selected source and current search. Cancelled and paused jobs are excluded. Completed A–Z sorts titles within each source while series retain their episode order.

## Skip recovery

After a skip, tap Undo skip within six seconds to return to the previous position. The skipped marker stays suppressed for this playback. Changing media clears Undo. Preview markers require a manual tap.

## Action revisions

Edit a local action to change its button title, timestamp label or operation. The ID stays fixed. Review changes and explicitly enable the new version. Roll back offers the last saved version and also resets its permissions. Export shares only the current definition.

## Scene notebook

Once the current item has bookmarks, open Chapters and choose Export Markdown or Export JSON. Each entry includes playback time and the title you entered. Check your titles before sharing. Exports omit source locations and database identifiers.

## Settings integrity

Manual version 3 exports have a SHA-256 checksum. Restore verifies it before showing the category list. Older exports display a legacy notice. A checksum detects damage and does not identify the sender or encrypt the file. Only import trusted backups. Uncheck a category to leave its existing settings alone.

## Completed web transfers

New yt-dlp completions have private receipts for the output path, size, digest and completion time. After restart, the list displays filenames. Removal checks the saved digest before deleting a file. Receipts exclude extractor arguments and source URLs. Interrupted yt-dlp jobs are still session-only.

## Plugin cards and shortcuts

Tap a plugin card to open its management dialog. Use Active or Disabled to narrow the list. Pin a local action to prioritize it in Chapters. Quick Scene's checksum is under Package details. Profile → Tools opens Plugins and Downloads. To add a shortcut to the folder toolbar, use the switch below the plugin cards.

## Private local history

Show hidden folders and files works independently of Show .nomedia Folders in both folder settings and A–Z → Filters. Dot-prefixed local media and files under detectable .nomedia markers stay out of Recently Played. Old private entries are removed before the first history read. This leaves bookmarks and resume points intact. A document provider may hide the real path or marker, so this filter cannot guarantee privacy for every provider. It is not a vault.

## Additional player controls

See sdk/samples/player-buttons/README.md for five optional Lua controls. Export existing Custom buttons before selecting any slots to replace.

## Pause a direct download

Tap Pause next to a queued or running direct or Jellyfin download. Once the stream closes the job moves to Needs attention. Tap the play arrow to return it to the queue. Retry all failed leaves paused jobs alone. The X removes the job and its partial data. Resume needs a server that supports ranges and supplies a matching strong validator. Some servers restart the transfer. A changed file may require an explicit retry. Torrents and yt-dlp jobs have separate controls.

## Single-use player permissions

Select a disabled local action and move the sample-time slider to preview its result. Allow once permits one tap in Chapters. It expires on the first attempt even if playback is unavailable. It also expires when plugins are paused, the definition changes, the action is removed or the app process ends. No persistent grant is exported.

## Storage plan

Open Downloads → Storage plan. Enter the desired budget and expected file size in MB. Use Refresh after changing storage. This is a planning estimate for tracked completed files under the active folder. It excludes temporary files, other folders and untracked originals. Merging can require extra space. Pins take effect immediately and exclude files from the cleanup estimate. They do not prevent a manual deletion. No cleanup runs automatically.

## Folder tools

Open a regular folder and choose the three-dot menu → Folder tools. Continue shows unfinished items with playback progress. New follows the library's NEW badge. Pin or unpin a title from any of these lists and tap its name to play it.

Episodes groups recognized filenames by series and season. Season zero appears as Special. Gaps only cover numbers between known episodes. Files starting at the same number remain separate. Edit changes the grouping temporarily until the folder list changes or the dialog closes.

Copies checks readable local files in this folder only. It compares equal-size candidates using SHA-256. Close the dialog or switch tabs to stop. The estimate counts extra matching files and cannot guarantee reclaimed space. No files are changed or removed.

## Folder inbox and signed actions

Open Folder tools → Inbox. Snooze a video, select Later and restore it. Undo reverses the last mute, snooze or restore while the inbox remains open. The folder's ordinary playback list remains available. This view covers local library videos, while unfinished transfers remain in Downloads.

Open Plugins → Discover. Enter a public GitHub raw catalog URL and the publisher fingerprint received through an independent trusted channel. Tap Verify and cache. Check the code and requested access before installing. Updates and rollbacks require a new grant. Remove cache to disconnect.

## Choosing which settings control playback

Open mpv.conf controls from Advanced. Leave all options unchecked to use the on-screen settings. If you maintain a custom mpv.conf, expand a group and check the options that should be controlled by the file. An option left out of the file may use the engine default. Select all transfers control of all available options. Deselect all returns control to the app without deleting your file.

## Download a video

Open Downloads → Download video. Paste one HTTP or HTTPS link and optionally enter a display title. Check the host and engine before tapping Download. A direct file goes to the transfer queue. Supported pages and manifests use the extractor in sideload builds. The display title does not rename a direct file. A submitted job may still fail if the server requires a login or refuses access. Use only videos you have permission to save.

## Privacy and credit details

The SHA-256 under Quick Scene → Package details identifies the expected sample archive. The app compares it locally when importing the sample. It contains no GitHub credential. About → Device info shows local diagnostics and offers an explicit copy action. About → Legal contains the trademark policy and source attribution. The Hall of Fame is a separate, locally curated list.
