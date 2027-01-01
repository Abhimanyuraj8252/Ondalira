#!/usr/bin/env python3
# Trigger: owner-approved one-shot MPVRX cleanup run.
"""
Ondalira MPVRX-removal cleanup (DRAFT - review PLAN.md before running).

Run from repo root. Default is DRY-RUN (prints plan, changes nothing).
  python3 cleanup.py                      # dry-run report
  python3 cleanup.py --apply              # do it (git mv / git rm / rewrites)
  python3 cleanup.py --apply --delete-website-fastlane
  python3 cleanup.py --apply --rewrite-history   # also scrub CHANGELOG.md
  python3 cleanup.py --apply --new-package app.ondalira.player

Idempotent: a second --apply run is a no-op (already-renamed dirs/files and
already-replaced text simply do not match any rule again).

applicationId (io.github.abhimanyuraj8252.ondalira) is NEVER touched: no rule
matches it. Logo/launcher/mipmap assets are never touched (binary files are
skipped, and asset paths are excluded). LICENSE is never touched. Credit and
copyright-holder files are never rebranded either: CITATION.md and the media
badge artwork LICENSE keep the upstream mpvRx name verbatim (SKIP_FILES), and
website credit lines keep their mpvRx attribution (ATTRIBUTION_FILES).
"""
import argparse, os, re, subprocess, sys

OLD_PKG = "app.gyrolet.mpvrx"
OLD_PATH = "app/gyrolet/mpvrx"

# ---------------------------------------------------------------------------
# PROTECTED substrings: persisted / wire / compat identifiers that a blind
# rename would break. They are placeholder-masked before replacements and
# restored afterwards, and are the ONLY mpvrx occurrences allowed to remain
# (plus AGPL attribution + CHANGELOG history, see PLAN.md).
# Each entry: (regex, why)
# ---------------------------------------------------------------------------
PROTECTED = [
    (r"app\.gyrolet\.mpvlib", "external mpvlib dependency coordinate (libs.versions.toml, settings.gradle.kts) - not ours to rename"),
    (r"mpvrx\.db", "Room DB filename - existing installs' data (owner-approved alias)"),
    (r"user-data/mpvrx", "mpv Lua/JS scripting API namespace - user scripts depend on it (owner-approved alias)"),
    (r"mpvrx_prefs", "SharedPreferences file: ignored-version + auto-install flags"),
    (r"mpvrx-credential:v1:", "stored network-credential ciphertext prefix"),
    (r"mpvrx\.network-credentials\.v1", "AndroidKeyStore alias - renaming orphans the key, credentials undecryptable"),
    (r"mpvrx-zip", "internal URI scheme persisted in playlist DB rows"),
    (r"mpvrx-network", "internal URI scheme persisted in DB / recent items"),
    (r"mpvrx-xtream", "internal URI scheme persisted in DB / recent items"),
    (r"MPVRX_SUBTITLE_HUB", "legacy stored preference value alias (SubtitlesPreferences deserializer)"),
    (r"mpvrx_settings_", "old settings-backup filename recognition on restore"),
    (r"\(\?:mpvrx\|ondalira\)_settings_", "backup timestamp regex accepting old filenames"),
    (r"_mpvrxremote\._tcp", "mDNS service type - phone/TV discovery across versions"),
    (r"_mpvrxsync\._tcp", "mDNS service type - sync discovery across versions"),
    (r"mpvrx-remote-v1", "remote-control wire protocol id"),
    (r"mpvrx_(?:background|quiet|media)_playback", "notification channel id - renaming resets user's channel settings"),
    (r"mpvrx_playback_channel", "notification channel id"),
    (r"mpvrx\.custom-background", "persisted custom-icon shortcut id"),
    (r"mpvrx-google-font-", "downloaded font filename prefix on disk"),
    (r"mpvrx-google-sans-flex\.ttf", "legacy bundled font filename recognition"),
    (r"mpvrx-app-font\.ttf", "legacy active font filename recognition"),
    (r"\.mpvrx-download-", "in-flight download temp-file prefix (orphans partial downloads if renamed)"),
    (r"mpvRx-\$variant-\$tagName\.apk", "legacy release-asset name parser (UpdateModels) - add Ondalira- dual-parse manually"),
    # Narrowed 2026-12-31 (test-copy verification): a bare r"mpvRx-" also masked
    # website's Riteshp2001/mpvRx-updates link (blocking its rebrand to
    # Abhimanyuraj8252/Ondalira-updates), a thread name and a comment. Only the
    # exact UpdateModels parser literals are compat identifiers.
    (r'"mpvRx-"', "legacy release-asset name parser prefix literal (UpdateModels removePrefix)"),
    (r"mpvRx-arm64-v8a-v3\.1\.1\.apk", "legacy release-asset example in UpdateModels comment"),
    (r"Based on mpvRx by Ritesh Pandit and contributors", "AGPL attribution (AboutScreen) - legally/ethically kept"),
    (r"Modified by Abhimanyu Raj, 2026 — based on mpvRx", "AGPL modification notice (README/About) - must keep naming the upstream"),
]
# Files where upstream repo URLs / credit lines are attribution and must stay:
# README + UPSTREAM, plus the website pages that credit mpvRx by name
# (website/README.md, support-and-contributing, and the site footer in
# pages/index.astro, whose credit is an HTML anchor, not a Markdown link).
ATTRIBUTION_FILES = {
    "README.md",
    "docs/UPSTREAM.md",
    "website/README.md",
    "website/content/docs/reference/support-and-contributing.mdx",
    "website/pages/index.astro",
}
ATTRIBUTION_RE = (
    r"Riteshp2001/mpvRx"
    r"|mpvRx\]\(https://github\.com/Riteshp2001/mpvRx\)"
    r"|\[mpvRx\]"
    r'|<a href="https://github\.com/Riteshp2001/mpvRx"[^>]*>mpvRx</a>'
    r"|mpvRx artwork contributors"
    r"|mpvRx Media Badge Artwork License"
    r"|original mpvRx artwork"
)
# Files never rewritten: the AGPL text itself, the upstream credits page
# (every mpvRx mention there is a credit/citation, not branding), and the
# media badge artwork license (its copyright holder is the "mpvRx artwork
# contributors" -- renaming them to Ondalira would falsify the notice).
SKIP_FILES = {
    "LICENSE",
    "CITATION.md",
    "app/src/main/assets/media_format_logos/LICENSE.txt",
}
# Asset paths never touched (logo/launcher):
# NB: only asset files, NOT LauncherIconManager.kt (its aliasName FQCN must be rewritten)
SKIP_PATH_RE = re.compile(r"^\.github/workflows/|(^|/)(mipmap|branding)/|res/drawable/ic_launcher|ondalira.*\.(png|webp|svg)$", re.I)  # workflows: GITHUB_TOKEN push touching them is rejected

# Dead files: zero references from code/workflows/README (proof in PLAN.md).
DELETE_CORE = [
    "docs/mpvRx-README.md",            # verbatim upstream README copy
    "docs/issues.csv",                 # 3.6 MB upstream issue dump, unreferenced
    "docs/UI_MATRIX.csv",              # generated screen matrix w/ old paths; regenerate if wanted
    "docs/upstream-build.yml.txt",     # copy of upstream workflow
    "docs/upstream-release.yml.txt",   # copy of upstream workflow
    "app/src/main/java/app/gyrolet/mpvrx/ui/browser/music/mpvRx.code-workspace",  # stray VSCode file in source tree
    "CITATION.cff",                    # upstream citation metadata (GitHub 'Cite this repository')
    ".github/FUNDING.yml",             # upstream author's funding links
    ".github/readme/hero-dark.svg",    # mpvRx wordmark, unreferenced by README
    ".github/readme/hero-light.svg",
    "scripts/deliver-ci-update.sh",    # dead: asserts applicationId app.gyrolet.mpvrx, no workflow calls it
    # Premium-visualizer redesign stubs: 4-line files saying "Removed in the
    # premium visualizer redesign; file deleted in the MPVRX cleanup stage.",
    # zero references (verified 2026-12-31). Paths are pre-rename; step 3
    # rewrites OLD_PATH -> new_path before git rm.
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/BlobRenderer.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/BlobVisualizerView.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/CuboidComposable.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/GalaxyRenderer.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/GalaxyVisualizerView.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/Icosphere.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/TrackballRotation.kt",
    "app/src/main/java/app/gyrolet/mpvrx/ui/player/controls/components/sheets/VisualizerStyleSheet.kt",
    # Orphaned shader assets of the removed Blob/Galaxy GL views: no code
    # loads shaders/visualizer/blob/* or galaxy/* (only particle/* is used).
    "app/src/main/assets/shaders/visualizer/blob",
    "app/src/main/assets/shaders/visualizer/galaxy",
]
# Only with --delete-website-fastlane (website is Vercel-wired; see PLAN.md):
DELETE_WEBSITE_FASTLANE = ["website", "vercel.json", "fastlane"]

SOURCE_ROOTS = [
    "app/src/main/java", "app/src/test/java", "app/src/androidTest/java",
    "app/src/sideload/java", "app/src/playstore/java",
]
BASENAME_RENAMES = [
    ("MpvRxDatabase.kt", "OndaliraDatabase.kt"),
    ("MpvRxSubtitleHubApiSources.kt", "SubtitleHubApiSources.kt"),
    ("MpvRxSubtitleHubRepository.kt", "SubtitleHubRepository.kt"),
    ("MpvRxSubtitleHubSources.kt", "SubtitleHubSources.kt"),
    ("MpvRxCastOptionsProvider.kt", "OndaliraCastOptionsProvider.kt"),
    ("mpvrx_splash_main.xml", "ondalira_splash_main.xml"),  # animator only; splash art untouched
    ("mpvrx_splash_tip.xml", "ondalira_splash_tip.xml"),
    ("MPVRX_CUSTOM_COMMANDS.md", "ONDALIRA_CUSTOM_COMMANDS.md"),
    # NOT a stub despite the name: holds live ParticleOverlay /
    # rememberAudioVisualizerFeatures / PaletteConsumer used by
    # AudioPlayerControls. Rename only, never delete.
    ("BlobComposable.kt", "VisualizerOverlay.kt"),
]

def git(root, *args, check=True):
    return subprocess.run(["git", "-C", root, *args], capture_output=True, text=True, check=check)

def tracked_files(root):
    return git(root, "ls-files").stdout.splitlines()

def replacements(new_pkg):
    new_path = new_pkg.replace(".", "/")
    # Ordered: specific first, generic last.
    return [
        ("Riteshp2001/mpvRx", "Abhimanyuraj8252/Ondalira"),   # non-attribution files only (attribution masked)
        ('owner: "Riteshp2001"', 'owner: "Abhimanyuraj8252"'),  # website/blume.config.ts (repo: becomes Ondalira below)
        ("github.com/Riteshp2001)", "github.com/Abhimanyuraj8252)"),  # maintainer link; Riteshp2001/mpvlibAndroid stays (upstream dep)
        ("riteshp2001.github.io/mpvRx", "github.com/Abhimanyuraj8252/Ondalira"),
        (OLD_PKG, new_pkg),
        (OLD_PATH, new_path),
        ("Theme.mpvrx", "Theme.ondalira"),
        ("Theme_mpvrx", "Theme_ondalira"),
        ("ui_mpvrx_", "ui_ondalira_"),
        ("mpvrx_splash", "ondalira_splash"),
        ("MpvRxDatabase", "OndaliraDatabase"),
        ("MpvRxSubtitleHub", "SubtitleHub"),
        ("MpvRxCastOptionsProvider", "OndaliraCastOptionsProvider"),
        ("MpvrxTheme", "OndaliraTheme"),
        ("MPVRX_ENABLE_YTDLP", "ONDALIRA_ENABLE_YTDLP"),      # build.gradle.kts + CMakeLists.txt together
        ("mpvrx_native", "ondalira_native"),                  # CMake project() name only
        ("mpvrxweb", "ondaliraweb"),                          # website package name (+lockfile)
        ("MpvRx", "Ondalira"),
        ("MpvRX", "Ondalira"),                                # locale string values
        ("mpvRx", "Ondalira"),
        ("MPVRX", "ONDALIRA"),
        ("mpvrx", "ondalira"),                                # generic last: strings, tags, filenames in code
    ]

def mask(text, path):
    """Replace protected substrings with placeholders; return (text, store)."""
    store = []
    pats = [p for p, _ in PROTECTED]
    if path in ATTRIBUTION_FILES:
        pats.append(ATTRIBUTION_RE)
    for pat in pats:
        def sub(m):
            store.append(m.group(0))
            return f"\x00{len(store)-1}\x00"
        text = re.sub(pat, sub, text)
    return text, store

def unmask(text, store):
    for i, orig in enumerate(store):
        text = text.replace(f"\x00{i}\x00", orig)
    return text

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="actually change files (default: dry-run)")
    ap.add_argument("--root", default=".")
    ap.add_argument("--new-package", default="io.github.abhimanyuraj8252.ondalira",
                    help="default = applicationId (conventional namespace); alternative: app.ondalira.player")
    ap.add_argument("--delete-website-fastlane", action="store_true")
    ap.add_argument("--rewrite-history", action="store_true", help="also scrub CHANGELOG.md (default: keep history)")
    ap.add_argument("--strict", action="store_true", help="exit 1 if unexpected mpvrx/gyrolet remains")
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    new_path = a.new_package.replace(".", "/")
    mode = "APPLY" if a.apply else "DRY-RUN"
    print(f"== mpvrx-cleanup [{mode}] root={root} new_package={a.new_package}")

    def do(cmd, desc):
        print(("  DO  " if a.apply else "  WOULD ") + desc)
        if a.apply:
            r = git(root, *cmd, check=False)
            if r.returncode != 0:
                print(f"    !! git {' '.join(cmd)} failed: {r.stderr.strip()}")

    # 1. Directory renames (git mv preserves history)
    for sr in SOURCE_ROOTS:
        old, new = f"{sr}/{OLD_PATH}", f"{sr}/{new_path}"
        if os.path.isdir(os.path.join(root, old)):
            os.makedirs(os.path.join(root, os.path.dirname(new)), exist_ok=True) if a.apply else None
            do(["mv", old, new], f"git mv {old} -> {new}")
    old_schema = f"app/schemas/{OLD_PKG}.database.MpvRxDatabase"
    new_schema = f"app/schemas/{a.new_package}.database.OndaliraDatabase"
    if os.path.isdir(os.path.join(root, old_schema)):
        do(["mv", old_schema, new_schema], f"git mv {old_schema} -> {new_schema} (Room schema export dir)")

    # 2. Basename renames (search after dir rename; in dry-run search current tree)
    for p in tracked_files(root):
        base = os.path.basename(p)
        for ob, nb in BASENAME_RENAMES:
            if base == ob:
                # path as it will be after step 1
                p2 = p.replace(OLD_PATH, new_path)
                do(["mv", p2 if a.apply else p, os.path.join(os.path.dirname(p2), nb)],
                   f"git mv {p2} -> {os.path.join(os.path.dirname(p2), nb)}")

    # 3. Deletes
    deletes = list(DELETE_CORE)
    if a.delete_website_fastlane:
        deletes += DELETE_WEBSITE_FASTLANE
    for d in deletes:
        # path as after step 1 (code-workspace lives under renamed tree)
        d2 = d.replace(OLD_PATH, new_path)
        target = d2 if a.apply else d
        if os.path.exists(os.path.join(root, target)):
            do(["rm", "-rf", "--quiet", target], f"git rm -rf {target}")  # -f: file may be a staged rename

    # 4. Text replacements over tracked text files
    rules = replacements(a.new_package)
    changed = 0
    for p in tracked_files(root):
        if p in SKIP_FILES or SKIP_PATH_RE.search(p):
            continue
        if p == "CHANGELOG.md" and not a.rewrite_history:
            continue
        if any(p == d or p.startswith(d + "/") for d in deletes):
            continue
        fp = os.path.join(root, p)
        if not os.path.isfile(fp):
            continue
        raw = open(fp, "rb").read()
        if b"\x00" in raw[:8192]:
            continue  # binary (icons, screenshots, fonts) - never touched
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError:
            continue
        if "mpvrx" not in text.lower() and "gyrolet" not in text.lower():
            continue
        masked, store = mask(text, p)
        new = masked
        for old, repl in rules:
            new = new.replace(old, repl)
        new = unmask(new, store)
        if new != text:
            changed += 1
            if a.apply:
                open(fp, "w", encoding="utf-8", newline="").write(new)
    print(f"  text files {'rewritten' if a.apply else 'to rewrite'}: {changed}")

    # 5. Verification report: every remaining mpvrx/gyrolet occurrence, classified
    print("== verification: remaining mpvrx/gyrolet occurrences")
    allowed_pats = [re.compile(p, re.I) for p, _ in PROTECTED] + [re.compile(ATTRIBUTION_RE, re.I)]
    unexpected, allowed = [], 0
    for p in tracked_files(root):
        fp = os.path.join(root, p)
        if not os.path.isfile(fp):
            continue
        if any(p == d or p.startswith(d + "/") for d in deletes):
            continue
        raw = open(fp, "rb").read()
        if b"\x00" in raw[:8192]:
            continue
        text = raw.decode("utf-8", errors="ignore")
        if not a.apply and p not in SKIP_FILES and not SKIP_PATH_RE.search(p) \
                and not (p == "CHANGELOG.md" and not a.rewrite_history):
            # simulate step 4 so the dry-run report shows the post-cleanup state
            masked, store = mask(text, p)
            for old, repl in rules:
                masked = masked.replace(old, repl)
            text = unmask(masked, store)
        for i, line in enumerate(text.splitlines(), 1):
            if not re.search(r"mpvrx|gyrolet", line, re.I):
                continue
            scrubbed = line
            for pat in allowed_pats:
                scrubbed = pat.sub("", scrubbed)
            if p in SKIP_FILES:
                allowed += 1  # license/credit files keep upstream names verbatim
            elif p == "CHANGELOG.md" and not a.rewrite_history:
                allowed += 1
            elif re.search(r"mpvrx|gyrolet", scrubbed, re.I):
                unexpected.append(f"{p}:{i}: {line.strip()[:160]}")
            else:
                allowed += 1
    print(f"  allowed (compat alias / attribution / history): {allowed} lines")
    print(f"  unexpected: {len(unexpected)} lines")
    for u in unexpected[:200]:
        print("   ?", u)
    if len(unexpected) > 200:
        print(f"   ... and {len(unexpected)-200} more")
    if unexpected and a.strict:
        sys.exit(1)

if __name__ == "__main__":
    main()
