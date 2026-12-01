# Test report - Air Client 0.1.0

Run on 2026-12-01, Windows 11. Every line below was actually executed; the commands to repeat
them are in the README.

## Air Client mod, in game (`AIR_SELFTEST=true ./g.sh :mc<version>:runClient`)

The self-test creates a world, gives the player gear and effects, enables all 136 modules,
fights mobs through the normal attack path, triggers every kill effect, opens the module menu,
settings pages, the HUD editor and the cosmetic editor, switches profiles, checks the menu's
frame cost and takes screenshots. It fails if any module throws or any check does not hold.

| Minecraft | Result | Modules | HUD elements |
|---|---|---|---|
| 26.3 | PASS | 136 | 39 |
| 1.21.11 | PASS | 136 | 39 |

Screenshots of the run are written to `minecraft-client/run/<version>/screenshots`.

26.2 was supported up to the 0.1.0 previews and has been dropped.

## Launcher (`npm test` in `launcher/`)

36 checks against the live Mojang, Fabric, Quilt, Forge, NeoForge, Modrinth and Microsoft
services: version manifests, loader installs, Modrinth search and installs, profiles,
import/export, cloud sync and the sign-in error paths. Result: 36 passed, 0 failed.
