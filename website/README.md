# Ondalira website

The product site and documentation for **Ondalira**, the Android media
player by **Abhimanyu Raj**, built with [Blume](https://useblume.dev/).
Source: <https://github.com/Abhimanyuraj8252/Ondalira>

## Requirements

- Node.js 22.19 or newer
- npm 10 or newer

## Local development

```bash
npm install
npm run dev
```

## Validation

```bash
npm run check
npm run validate
npm run build
```

The production site is written to `dist/`.

## Vercel

Import `Abhimanyuraj8252/Ondalira` into Vercel with the repository root as
the Root Directory. The repository-level `vercel.json` installs this
workspace, builds Blume, and publishes `website/dist` automatically.

Do not set Vercel's Root Directory to `website` while using the root
`vercel.json`; its paths are intentionally relative to the repository root.
If a deployment says `npm --prefix website ci` cannot find a lockfile, clear
the Root Directory setting and remove any dashboard command or output-directory
overrides before redeploying.

The production build includes `/docs`, `/api/docs/pages.json`,
`/api/docs/navigation.json`, `/openapi.json`, `/llms.txt`, and
`/llms-full.txt`.

## Content map

- `pages/index.astro`: custom product landing page
- `content/docs/`: user and contributor documentation
- `public/images/`: Ondalira logo artwork (copied byte-for-byte from
  `branding/ondalira/`) and app screenshots
- `blume.config.ts`: navigation, search, theme, SEO, and AI-readable output

## License & attribution

Ondalira is free software under AGPL-3.0-or-later. It is built upon the
upstream [mpvRx](https://github.com/Riteshp2001/mpvRx) project by Ritesh
Pandit and contributors, and on open-source components including mpv/libmpv
and FFmpeg. The Ondalira name and dragon logo are reserved by Abhimanyu Raj
(see `TRADEMARK.md` in the repository root).
