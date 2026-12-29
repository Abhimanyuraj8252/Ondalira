Android 8+ development preview for manual evaluation. Most recent phones use the arm64-v8a APK. Choose universal if unsure. Check SHA256SUMS and verification.txt before installing.

- Create, import and export local bookmark and elapsed-time actions under Settings → Plugins. The attached JSON examples install disabled.
- Filter Downloads by transfer source, sort completed titles and retry failed jobs by source.
- Undo a skip within six seconds. Lower-memory devices use smaller thumbnail batches.

This is a debuggable build with a temporary CI certificate. Use test data only. A previous debug installation may have a different signer. Export your settings before uninstalling because uninstalling clears app data. The stable app will have a separate ID.

Known limits include incomplete script runtime support, download recovery coverage and device testing. See docs/GUIDE.md and docs/STATUS.md in the matching source.

## Preview 02 additions

- Edit local player actions and review a one-step rollback. Both require fresh enablement.
- Export bookmark titles and timestamps as Markdown or JSON from Chapters.
- Select restore categories and verify the integrity of new manual settings backups.
- Retain completed yt-dlp transfers across restarts and check file identity on removal.

## Preview 03 additions

Each plugin has its own card. Tap it for permissions, controls, version information and removal. Quick Scene now keeps the package hash behind Package details. Find the plugin shortcut under the Settings search field. This preview updates the default palette, shared surfaces, TV logo, wide library toolbar and Downloads controls.

## Preview 04 additions

Profile → Tools opens Downloads and Plugins. You can add a Plugins shortcut to the folders toolbar, filter by active or disabled state, sort local actions by title and pin frequent actions in Chapters.

## Preview 05 additions

Hidden files and dot folders now share a switch independent of .nomedia in folder settings. Open folders refresh when visibility changes. Dot-prefixed local media, descendants of dot folders and files under readable .nomedia markers stay out of Recently Played. Old matching history entries are removed when history is first read. Playback resume positions and bookmarks remain separate.

## Preview 06 additions

Direct and Jellyfin transfers can be paused and resumed. Find paused jobs under Needs attention. Safe byte-range resume requires an unchanged resource URL and strong ETag. Otherwise the file restarts from zero. Extractor and torrent transfers do not offer Pause.

Custom player actions now have an Allow once option and a slider for testing a timestamp without affecting your library. Pausing plugins clears single-use grants.

## Preview 07 additions

Downloads includes an offline storage planner. Set a budget, check an expected download against free space and review large tracked files. Pins exclude files from the cleanup estimate. This tool does not delete files.

## Preview 08 additions

Open a folder's three-dot menu → Folder tools to resume playback, browse new or pinned items, review episode gaps and alternate versions, or run a read-only duplicate scan. Episode corrections are temporary. Copies excludes document-only sources and archives.

## Preview 09 additions

- Choose Plugins → Create → JavaScript formatter or import clock.json. Inspect the source, install disabled, and run a sample time before granting access. Requires a compatible Android System WebView sandbox. This experimental action returns text only. Runtime isolation and failure recovery still need device testing.
- Open Downloads → Offline storage planner to estimate several files in order under a 1 GiB or custom budget.
- Open Folder tools → Unwatched to include videos below the watched threshold regardless of age.

## Preview 10 additions

Open Plugins → Discover to try five built-in player actions offline. Choose Install file to review a local JSON action or unsigned .vqp action package. Confirm the file hash with its author and read the source before installing. Updates require a new grant. Tap a plugin card to export JSON or VQP. Intro start and end create bookmarks only.

## Preview 11 additions

- Folder tools → Inbox combines new and partially watched videos for the current folder. Snooze for a day, mute, undo or restore from Later. Playback positions and NEW badges stay intact.
- Plugins → Discover can cache one signed catalog from a public raw.githubusercontent.com URL. Confirm the publisher key SHA-256 independently. Refresh is manual. Review each installation and update, then grant access separately. Use Fork to edit a signed action under another ID.

## Preview 13 · Interface update

Open Plugins, then tap Quick Scene. The action now has a fixed close control, an access switch, a bookmark preview, labeled preset controls and a separate uninstall confirmation. Local actions use the same management layout. The attached screenshots show the actual plugin screen on an API 35 emulator with Quick Scene enabled for the test.

Also updated navigation, library cards, settings, download categories, scene notebook exports and shared app typography. User-selected themes are retained. Export settings and custom actions before changing debug builds.

## Preview 15 · Compact screens

Use the All plugins menu for status filters and the alphabet icon to sort. Discover stays visible beside these controls. Downloads uses a source menu beside Completed A–Z. Player sheets allow more room for long headings. Compare quick-scene.png and quick-scene-dark.png for the default and Coral AMOLED palettes.

## Preview 16 · Downloads

Open Downloads → Add links for a single URL, multiple URLs or a UTF-8 list. Review shows the host and download engine, with Select all and Clear. Storage plan and Save folder are beside each other. Pause, resume and retry controls apply to eligible transfers matching the current source, status and search. Queue submission is separate from successful transfer completion.

## About, controls and video downloads

Open Settings → About for Legal, device details and links. Hall of Fame starts empty. Use Select all or Deselect all under mpv.conf controls, or open a group to choose individual options. Downloads → Download video accepts a single video URL with an optional display title. Add links is still available for lists.

New clips are saved under Movies/Ondalira/Clips. Existing clips stay in their original folders. Media services may list the client as Ondalira.

## Preview 21 · Library and playback

Tap the profile card to edit your name or photo. The shortcut grid includes Downloads and Plugins. In Bookmarks or audiobook chapters, tap Search and type part of a title or displayed time. The original numbering stays visible. Close search to return to the previous scroll position and plugin actions. The profile and positions images show sample data in an isolated UI test.

## Preview 22 · Navigation and library controls

The shared theme updates navigation, browser headers, cards, text fields, menus, dialogs and playback overlays. Custom palettes and system fonts stay selectable.

Open Sort → Library filters to check dot files and .nomedia separately. Disabled browser modes are listed. Folder tools includes Watched, file search and sorting by name, duration or size in playback lists. The folder-tools image uses sample media.

## Preview 23 · Shared headers and privacy checks

The browser, preferences, editors, media information and compressor share a new header treatment. Use the search icon from a settings page to find another preference. The image viewer and snapshot viewer share darker control backgrounds. Turning on .nomedia from Library filters keeps previously inactive custom markers hidden.

## Preview 24 · Private playback

Hidden audio and video are excluded from Most played, Recent, playlist play history and folder playback lists. Direct browsing and saved resume positions remain available. The chart now offers Play time and Sessions. Previous records with a known hidden source are removed on statistics access. Old statistics without a source stay out of rankings. Older anonymous daily totals cannot always be attributed to individual files.
