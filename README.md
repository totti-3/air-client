# AIR CLIENT

**Play freely.** A Minecraft: Java Edition launcher plus the Air Client Fabric mod:
136 modules for kill effects, skies, cosmetics and a HUD you lay out yourself.

Every PvP module is visual or informational. Nothing in Air Client plays for you: no reach,
no aim, nothing drawn through walls.

**Download:** see [Releases](https://github.com/totti-3/air-client/releases) (Windows 10/11, 64-bit)
· **Website:** https://totti-3.github.io/air-client/
· **Discord:** https://discord.gg/5mW5UckMF7

```
AIR-CLIENT/
├─ launcher/            Desktop launcher (Electron + React + TypeScript)
│  ├─ backend/          Main process: installs, launching, auth, Modrinth, downloads, profiles, cloud
│  ├─ ui/               React interface
│  ├─ resources/        The Air Client mod jars go here (built from minecraft-client)
│  └─ scripts/          selftest.ts (backend tests), shots.mjs (UI walkthrough), MSI build
├─ minecraft-client/    The Air Client mod: one Gradle build, two Minecraft versions
│  ├─ src/shared/       Version-neutral code: modules, HUD, effects engine, menu, HUD editor
│  ├─ src/compat26/     Rendering / screen adapter for 26.3
│  ├─ src/compat121/    Rendering / screen adapter for 1.21.11
│  ├─ src/pre263/       Input + entity-render mixins for 1.21.11
│  └─ src/mc263/        26.3-only pieces (render pipelines, mixins)
├─ shared/              Catalogues read by both sides: modules, default profiles, cosmetics, news
├─ air-cloud/           Optional self-hosted settings sync server
├─ website/             The project website (Vite + React + GSAP + Lenis)
└─ documentation/       Architecture, module list, test report, Microsoft login setup
```

## Supported versions

| | Versions |
|---|---|
| **Air Client mod** | **26.3 and 1.21.11 only** (all 136 modules) |
| Vanilla / Fabric / Forge / NeoForge / Quilt installations | whatever Mojang and the loader publish |

The launcher never offers or starts the Air Client mod on another version, and the mod
itself stays inactive if it is loaded on one.

## Build it

Requirements: Windows, Node.js 20+, Git Bash, and a JDK 25 for the mod. `g.sh` uses the JDK in
`AIR_JDK` if set, otherwise the one Gradle downloads into `~/.gradle/jdks`.

```bash
# 1. the mod jars, copied to launcher/resources/airclient
cd minecraft-client
./g.sh buildAll

# 2. the launcher
cd ../launcher
npm install
npm start              # run it
npm run dist           # portable .exe in launcher/release
npm run dist:msi       # .msi installer in launcher/release
```

## Signing in

Accounts → Login with Microsoft → open the Microsoft page, sign in, copy the address of the empty
page and paste it into Air Client. Details and the alternative code method are in
[documentation/microsoft-login.md](documentation/microsoft-login.md).

## Tests

```bash
cd launcher
npm test                                   # backend against the live Mojang/Fabric/Forge/Modrinth services
node dist/selftest.js --launch air 26.3    # download everything and boot the game with the mod
node scripts/shots.mjs                     # start the launcher and screenshot every page

cd ../minecraft-client
AIR_SELFTEST=true ./g.sh :mc26_3:runClient # in-game test: world, all modules, real combat, screenshots
```

## Website

`website/` is the project page. It is published to GitHub Pages by
`.github/workflows/pages.yml` on every push to `main` (Settings → Pages → Source: GitHub Actions).
See [website/README.md](website/README.md).

## Licence

Air Client is released under the [MIT licence](LICENSE).

## Third-party parts

Parts of Air Client come from other projects and keep their own licences: Versefall and Visual
Client Community (MIT, texts in `minecraft-client/src/shared/resources/META-INF/licenses`), the
fonts in `minecraft-client/src/shared/resources/assets/airclient/font` (SIL Open Font Licence,
texts next to each font) and the React Bits components in `website/src/rb` (MIT + Commons Clause).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
