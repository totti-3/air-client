# Air Client website

The landing page for Air Client. Vite + React, with [GSAP](https://github.com/greensock/GSAP)
for scroll animations, [Lenis](https://github.com/darkroomengineering/lenis) for smooth scrolling and
components from [React Bits](https://github.com/DavidHDev/react-bits).

## Run it

```bash
npm install
npm run dev      # http://localhost:5173
npm run build    # static site in dist/
```

## Before you publish

Edit `src/config.js`: the download link, the direct file links, Discord and source links.
Empty links hide their button.

## Publish on GitHub Pages

The workflow `.github/workflows/pages.yml` at the root of the Air Client repository builds this
folder and publishes it on every push to `main` that touches `website/`. One-time setup on GitHub:
**Settings → Pages → Source: GitHub Actions**. The address is `https://<user>.github.io/<repo>/`.

All asset paths are relative, so the same build works under `/<repo>/` and on a custom domain.
For link previews (Discord, X) `og:image` in `index.html` needs the full address, for example
`https://<user>.github.io/<repo>/og.jpg`.

## Where things are

| | |
|---|---|
| `src/App.jsx` | All sections of the page |
| `src/index.css` | All styling |
| `src/config.js` | Links, file names, supported versions |
| `src/data/modules.json` | The module list. Refresh it from the Air Client catalogue with `node scripts/sync-modules.mjs` (needs `../shared/modules.json` next to this folder) |
| `src/rb/` | React Bits components (MIT + Commons Clause, see `src/rb/LICENSE-react-bits.md`) |
| `public/shots/` | In-game and launcher screenshots |

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
