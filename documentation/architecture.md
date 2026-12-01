# Architecture

## Two independent halves

```
┌──────────────── launcher (Electron) ────────────────┐      ┌──── Air Client mod (Fabric) ────┐
│ ui/  React pages  ── IPC "air:invoke" ──▶ backend/  │      │ core/   modules, config, catalog │
│                                                     │      │ modules/ 55 module classes       │
│ backend/                                            │      │ fx/     effects engine           │
│   minecraft/  versions, java, loaders, launch       │      │ ui/     module menu, HUD editor  │
│   auth/       Microsoft device code flow            │      │ track/  combat, clicks, frames   │
│   modrinth/   API client, install planner           │      │ compat/ per-version adapters     │
│   profiles/   profile + cosmetics files             │      └──────────────┬───────────────────┘
│   cloud/      optional sync                         │                     │
│   downloads   verified, resumable job queue         │                     │
└───────────────────────┬─────────────────────────────┘                     │
                        │        <installation>/config/airclient/           │
                        └──────▶  profiles/*.json  state.json  cosmetics.json ◀──┘
```

The launcher and the mod never talk to each other directly. They share **files**:

- `shared/modules.json` - the module catalogue. The launcher renders its Modules page from
  it; the mod bundles the same file and binds each entry to an implementation.
- `config/airclient/profiles/<id>.json` - a profile: enabled modules, settings, keybinds, HUD layout.
- `config/airclient/state.json` - active profile, favorites, recently used modules.
- `config/airclient/cosmetics.json` - equipped cosmetics.

So the launcher works without the mod installed, and the mod works without the launcher
running. Edits made in the launcher are picked up by a running game within a second.

## Launcher data layout

```
<userData>/
  meta/            versions/ libraries/ assets/   (shared, laid out like .minecraft so loader installers work)
  runtime/         Java runtimes from Mojang's runtime index
  instances/<id>/  instance.json + the game directory of that installation (mods, config, saves, …)
  accounts.json    Microsoft accounts, tokens encrypted with the OS keystore
  settings.json
```

Game files are shared between installations (they are identical and verified by hash);
everything a player can change lives in the installation's own directory.

## Security notes

- The renderer runs sandboxed with context isolation; it can only call the fixed API table in `backend/api.ts` / `backend/main.ts`.
- Every path that comes from the network or from an archive goes through `resolveInside` (no zip-slip, no path escape).
- Downloads are verified against the hashes published by Mojang / Modrinth before they are moved into place.
- Modpack files may only come from the hosts the Modrinth pack format allows.
- External links open in the system browser and must be https.

## The mod: one code base, three Minecraft versions

Minecraft changed a lot between the three supported versions, so only `src/shared` is
version-neutral. It draws exclusively through the `Draw` interface and reads input through
`Keys`; each version supplies those:

| Difference | 1.21.11 | 26.3 |
|---|---|---|
| GUI drawing class | `GuiGraphics` | `GuiGraphicsExtractor` |
| Screen render method | `render` | `extractRenderState` |
| Current screen | `Minecraft.screen` | `Gui.screen()` |
| World clock | `getDayTime()` | clock manager |
| Key codes | GLFW | USB HID scancodes, 1-based mouse buttons |
| `EntityRenderDispatcher.shouldRender` | 5 args | 6 args |
| Names | Mojang mappings, remapped at build | unobfuscated |

Source folders per version: 1.21.11 = `shared + compat121 + pre263`,
26.3 = `shared + compat26 + mc263`. Keybinds are always stored as GLFW codes, so profiles are
portable between versions.

### Effects engine

Particles live in world space, are simulated per frame and projected to the screen with the
real camera position, rotation and field of view, then drawn as shaped sprites in the HUD pass.
That keeps the engine identical on all three versions (no dependency on the changing world
render pipeline) at the cost of true depth sorting; visibility behind blocks is handled with
ray casts spread over frames.

### Fair play

Modules only read game state and draw. The mod sends no packets of its own, does not change
reach, attack timing, movement or rotations, and never automates input.
