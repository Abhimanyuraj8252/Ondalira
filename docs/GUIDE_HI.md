# Ondalira — Hindi / Hinglish Owner Walkthrough

Yeh short guide **Abhimanyu Raj** ke liye hai taaki har key workflow khud independently test kiya ja sake.

## 1. First Launch & Branding Check
1. App install karke launch karein — dragon icon aur `Ondalira` branding check karein.
2. **About → Legal** me `TRADEMARK.md` aur upstream notices check karein.
3. Official artwork integrity check: `sha256sum -c docs/branding.sha256` (7/7 `OK` hona chahiye).

## 2. Hidden Files & `A–Z` Menu Contract
1. **Home → A–Z** open karein. Order: **Sort → View Mode → Layout → Filters → Fields → Done**.
2. **Filters** ke andar teen independent switches check karein:
   - `Audio Files`
   - `Show hidden folders and files`
   - `Show .nomedia Folders`
3. Hidden video ya dot-prefixed folder ko play karke check karein ki **Recents**, **Watch Inbox**, **Media Breakdown**, aur **Command Search** me wo kabhi show nahi hota (even jab `Show hidden` ON ho).

## 3. NEW State & Bulk Clear / Undo
1. Kisi naye video ko 2 seconds play karein — `NEW` clear hona chahiye, lekin resume/watched status safe rahe.
2. Multi-select se multiple items choose karke **Clear NEW** / **Mark watched** / **Undo** test karein.

## 4. Watch Inbox (Pin, Timed Snooze, Mute & Undo)
1. **Home → Watch Inbox** (ya **Profile → Quick Access → Watch Inbox**) open karein.
2. **Pin** button se important items top par pin karein.
3. **Snooze** tap karke `1 hour`, `24 hours`, ya `Until restored` choose karein.
4. **Mute folder source** (`VisibilityOff` icon) se noisy folder hide karein aur bottom bar se **Restore / Unmute** check karein.

## 5. Profiles & Kids Safe Allow-List
1. **Tools → Profiles & Guest Mode** open karein.
2. `Protect Profile Switching` ON karke device screen-lock prompt verify karein.
3. **Kids Safe Allowed Folders** me folder name (jaise `Cartoons`) add karein — Kids mode me bahar ki files `Watch Inbox`, `Command Search`, aur external intents me block ho jaati hain.
4. **Guest** mode history-free rehta hai aur wapas switch karne par guest session clear ho jaata hai.

## 6. Encrypted Backup v2 (Export, Preview, Merge/Replace & Rollback)
1. **Tools → Encrypted Backup** open karein, min 6-char passphrase enter karein.
2. Categories choose karein (Settings, Bookmarks, Playlists without credentials, Watch State, Watch Inbox, Profiles).
3. **Export .ondbak** karke save karein — API keys, passwords, screen-lock flags, aur plugin grants automatically strip ho jaate hain.
4. **Inspect & Preview Backup File** se schema version, item counts, conflicts, aur **Merge vs Replace** choose karke restore karein. Galat passphrase ya future schema data ko touch kiye bina reject hoga.
5. Zarurat ho to **Rollback Last Restore** use karein.

## 7. Podcasts & Scheduled Download Subscriptions
1. **Tools → Podcasts & Lectures** me RSS URL ya OPML import karein, **Auto-Refresh (`Off` / `6h` / `12h` / `Daily`)** + **Wi-Fi only** set karein, aur har feed par **Retain 1/3/5/10** choose karein (`played` flags safe rehte hain).
2. **Tools → Download Templates** me HTTPS subscriptions add karein (credentials reject hote hain), schedule set karein, aur clean **Export JSON** copy karein.

## 8. Plugins & Recovery
1. **Tools → Plugins & Extensions** me **Import Plugin** (`.vqp`, `.json`, `.zip`, `.lua`, `.js`, `.mjs`) se inspect karke install karein — sab kuch **disabled** install hota hai.
2. Unsafe calls (`eval`, `require('fs')`, `os.execute`, `io.popen`, `ffi`) automatically static sandbox reject karta hai.
3. Guide modal (**How to Build & Connect Plugins**) aur **Recovery** tab check karein.

## 9. Liquid Glass Modes
1. **Settings → Appearance → Liquid Glass** open karein.
2. Top par **Effective mode** pill aur **Auto / Full / Balanced / Solid** presets check karein. Low-end device aur Android < 13 par automatic safe fallback reason dikhta hai.
