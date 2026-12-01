# Implementation status

What exists in this build, what is partial, and what is still open - measured against
the Air Client master specification. Nothing in the "open" list is advertised in the
product: the module catalogue only contains implemented modules, and the mod refuses to
start if a catalogue entry has no implementation.

## Built

What was tested, and what was not, is listed in [test-report.md](test-report.md). The biggest untested item is a complete Microsoft sign-in with a real account.

**Launcher**
- Electron + React + TypeScript desktop app, custom title bar, 12-page sidebar, page transitions, animated background, Air Client logo and palette
- Installations: Vanilla, Air Client, Fabric, Forge, NeoForge, Quilt; create, edit, rename, duplicate, delete, export/import (`.airinstance`), repair, info, own directory per installation, custom game directory, Java selection (automatic Mojang runtime, detected or custom), RAM, JVM arguments, window size
- Air Client installations restricted to 1.21.11 / 26.3 in the UI, in the backend and in the mod
- Launch pipeline: version resolution with loader inheritance, libraries, natives, assets, Mojang Java runtimes, argument building, live game log
- Download manager: real progress, speed, ETA, queue, pause/resume (HTTP Range), retry, cancel, SHA-1/SHA-256/SHA-512 verification, corrupted-file detection
- Microsoft sign-in by pasted link (no setup) or Device Code Flow (own application id) → Xbox Live → XSTS → Minecraft profile; multiple accounts, switching, logout, refresh, expired-session handling, encrypted token storage
- Modrinth Hub: search with type/version/loader/category filters and sorting, project page (description, gallery, versions, changelogs, dependencies, license), compatibility check and dependency resolution before download, verified install; modpacks as separate installations; plugins as downloads
- Managers for mods, resource packs, shaders and datapacks: metadata and icons, enable/disable, remove, update check by file hash, duplicate/missing-dependency/wrong-loader detection, resource pack and shader activation, config backup
- Modules page (catalogue-driven settings, keybinds, favorites, recent, live effect previews), launcher HUD editor, Air Profiles (create, rename, duplicate, delete, export, import, share codes)
- Cosmetics page with previews, favorites, equip, color customisation
- Settings: General, Appearance, PvP, Performance, Audio, Controls, Account, Air Cloud, Advanced
- Air Cloud: optional sync to a folder or a self-hosted server (`air-cloud/server.mjs`)
- Update check against a configurable feed with SHA-256 verified download

**Air Client mod (1.21.11, 26.3)**
- 62 modules, see [modules.md](modules.md)
- Second wave: Zoom, Freelook, Motion Blur (post-effect shader), Atmosphere (ambient particles + color mood), Custom Sky (ringed planet and soft star via a bundled resource pack), Block Outlines, Spotify Overlay (Windows, window title), Custom Crosshair Maker (15x15 pixel editor, in-game and in the launcher), watermark "only in menus", client brand "AIR"
- Free capes (Breeze, Midnight, Ember, Aurora, Mono), rendered by the vanilla cape layer on your own player
- In-game module menu (Right Shift): search, categories, favorites, recently used, toggles, per-module settings with sliders, enums, text fields and a color picker, keybind capture, reset, live HUD preview, effect preview, profile switcher
- In-game HUD editor: drag, corner/scroll resize, snap to grid, alignment guides, scale, opacity, rotation
- Effects engine: world-space particles with six shapes, glow, rings, damage numbers, screen flashes, occlusion, global density/size/limit, performance mode
- Profiles on disk shared with the launcher, hot reload of launcher edits, autosave

## 26.3 only so far

Built and tested on Minecraft 26.3 and 1.21.11 (all 136 modules). 26.2 support was dropped in 0.1.0.

- **Visual pack (28 modules)**, ideas taken from the MIT-licensed Visual Client Community mod (c) 2026 Alatic and rebuilt on the Air Client renderer; the licence text ships in the jar under `META-INF/licenses`:
  - first person: Viewmodel, Low Shield, Low Axe, Small Sword, Totem Size, Swing Speed (animation only), Camera Motion
  - world: Jump Circles, Landing FX, Footsteps, Player Trails, Totem Particles, Explosion FX, World Effects (8 kinds), Shooting Stars, Storm (local only), No Clouds, Clear Water, No Particles, Item Physics
  - HUD and tools: Attack Indicator, Experience Bar, Shulker Preview, Waypoints, Auto Reconnect, Creamy Keys
  - cosmetics: Halo, China Hat
  - deliberately not taken over because they give an advantage: entity ESP (players, mobs, crystals, items through walls), block highlights (chests, spawners, ores), nametags through walls, Clear Ancient Debris, Visible Powder Snow, Clear Lava
  - second wave (14 modules): Hand Animations, Sword Inspect, Low Fire, Fog Control, Biome Ambience, Constellations, Money Rain, Menu Sounds (vanilla sound events), Name Changer (nametag, tab list, chat; local only), Skin Changer (PNG from config/airclient/skins or a username via Mojang's public profile API; old 64x32 skins are converted), Enchant Glint (own streak textures in seven colours, speed and strength), Depth of Field and Sun Rays (in the Air Shaders post effect, also usable without Air Shaders), Pets (a client-only companion that cannot be targeted)
  - Lyrics, music-edit update (ideas only from looking at the ARR-licensed mod Kangetsu Lyrics; no code, fonts or other files were taken from it): style presets (edit, cinema, neon, minimal, custom), word-by-word animation (real word timing or spread over the line by word length), current word highlighted, bigger coloured shouted words (CAPS or !), sparks where words appear, placement ahead / around (alternating sides) / scattered, better lyrics search (title without feat./remaster/live, first artist, picks the search result with matching length)
  - Lyrics in the world: each new line appears ahead of you (where you walk or look), stays there and fades out when the next line comes; rise / pop / fade animation, distance, height, size, sideways variety, comes back in front when you turn away. Fonts: Minecraft, Unifont, Galactic and eleven bundled Google Fonts under the SIL Open Font License (Inter, Audiowide, Russo One, Chakra Petch, Play, Titan One, Share Tech Mono, Quantico, Rajdhani, Black Ops One, Electrolize; licence files next to the fonts). Text effects: outline, shadow, glow, plain
  - Lyrics: song, artist and position from the Windows media controls (a small PowerShell reader that only reads, started with the module and ended with the game), lyrics from lrclib.net (artist, title, album and length are sent), word-by-word highlighting for enhanced LRC. Tested: LRC parsing, the reader on this PC, a real lrclib lookup and the HUD with a set song position. Not tested: following a song that really plays in Spotify
  - Discord Presence: own IPC client for the Discord pipe on Windows, with the Air Client application (id and large image are built in, not settings). Tested: a real handshake with the running Discord app (an unknown id is refused, the Air Client id is accepted) and activities accepted by Discord while the self-test ran
  - not ported yet: procedural 3D swords / tools / totem skins / crystal skins, 3D skin layers, font changer, menu themes, eye adaptation / heat distortion / reality glitch, water ripples, dimension skies, Glassier Glass, swing afterimages, player afterimages, cigar emote, anchor effects, Fake Player (it would send attack packets for an entity the server does not know)
  - second wave tested in game by the self-test: screenshots of depth of field, sun rays, sword inspect, red glint, pet, file skin, username skin (jeb_), fog, constellations, low fire against vanilla fire; name replacement in a real chat line. Not checked by hand: Sword Inspect with the real key, Menu Sounds by ear, Name Changer on a server tab list, pets on a multiplayer server
  - tested in game by the self-test (real landing, real totem pop, real explosion, real reconnect attempt); not checked by hand: Swing Speed in motion, Creamy Keys with a real keyboard, Auto Reconnect against a real server, Shulker Preview by hovering with the mouse (the test draws it directly)
- **Air Shaders**: one post effect with a procedural shader sky (energy veins, aurora, nebula), screen-space mirror reflections on wet ground with rain ripples, bloom, color grading, color mood, vignette, chromatic aberration, film grain and motion blur. Looks: Ember, Neon, Void, Frost, Custom. Reflections follow the weather or stay on. Depth and camera angles reach the shader through a small config texture that is updated every frame
- **Knives**: butterfly, karambit and bayonet models for all swords, six finishes (material, marble, fade, doppler, tiger, crimson), first-person tricks (spin, flip, twirl, inspect) on a key, flip on kill
- **Wings**: feathered and membrane wings drawn as textured planes on the back, flapping; local only
- **Emotes** with an emote wheel (hold the key, point, release); local only
- Spotify album covers through the public iTunes search
- Freelook fix: free camera angles are applied before the view matrix and culling frustum are built
- Typing in the in-game menu is derived from key presses, because 26.3 only delivers text events while the game has started text input
- Zoom, Freelook and Emotes are on by default
- Cape textures include the elytra layout, so a worn elytra shows the cape design

- **From Versefall (MIT, (c) VerseFall-Development)**, ported to 26.3; the mod draws with direct OpenGL calls, which 26.3 does not allow, so drawing goes through Air Client: 3D lyrics (words scattered around the crosshair or in a row as real 3D text, tilted, glow, outline, karaoke pop, glitch, syllable timing, fonts Exo 2 and Montserrat), four skies in the Air Shaders (Northern, Starfall, Storm, Black Hole; the black hole without frame history and with computed noise), Title Drop, Lyric Pulse, Song Progress, Album Glow (song colour from the album cover of the Spotify overlay), Music Notes, Visualizer, Hit Markers, Kill Streak and the Death Effect (Shattered Glass, Flatline, Ascension, Signal Lost, with sounds). Second part: Kill Effects+ (Shatter, Soul Rift, Thunderclap, Black Hole, Disintegrate, Judgement with the original timings and sounds; Versefall re-renders the victim's mesh, Air Client breaks the body into shards and dust instead), Shader ESP (only visible players/mobs, a shader with gradient, glass, dark or aura fill and a bright rim; no screen-space outline or outer glow like the original), Shader Hands (the arm only, held items stay normal; wins over the Glass Player hand), Afterimages (real copies of the player model without armor, items, name or wings), Swing Trail (drawn on the screen along the computed path of the item tip, not a copy of the hand picture), Aspect Ratio (perspective of the world camera, optionally the hand; Air effects follow the stretch) and Glass HUD (frosted cards with sheen, top edge and shadow, without real background blur). Self-test phases 157-161 with screenshots. From Versefall 1.4 (26.2 build, same MIT licence): Glow3D (the 3D glow shapes, as additive world geometry through the 26.3 submit pipeline), four more kill effects (Soul Spiral, Crystal Burst, Nova Ring, Ascend), Comet, Target Marker (only while the target is in line of sight), Area Titles, Item Feed, Static Hands, and with Air Client's own models instead of the shipped meshes: Headless & Bone Leg (hides head and leg on the player model, a bone spike in its place; also works on other player models such as mannequins), Head Wear (horns with fire, cone hat, crown, halo) and Coin Pets (plain coins with a star). Not taken: the CS:GO knives and gloves (Valve designs), the Roblox names/designs, crypto logos, the Fortnite emotes and the non-commercial Aquire font. Self-test phases 162-165 (and 170 for a close-up of the bone leg). Licence text in META-INF/licenses/versefall-MIT.txt
- Fixed: modules no longer reload resource packs while the game is closing (could crash in the font engine on exit)
- **Knives remodelled**: every part is a 256x256 side-view picture (16 px per model unit) that the game extrudes into a solid body (item/generated), instead of the old cuboids: clip-point blades with grind bevel, polished edge and swedge, skeleton balisong handles with real cut-outs, pivot screws and latch, a hawkbill karambit with a real finger ring and G10 scales, a bayonet with ribbed grip, cross guard with muzzle ring, fuller and saw back. Original designs drawn by tools/make-knives.cjs, not taken from any game. Ten finishes (new: damascus, chrome, carbon, night). Thinner parts in first person, draw animations for all three knives, own inspect moves for karambit and bayonet, idle sway, springy return after hits, solid knives lifted into view during tricks
- **Knife parts**: in first person the knife is drawn from separate part models. The butterfly knife has a blade and two handles turning around their own pins; tricks: flick, fan, twirl, flip, spin, inspect, and it flicks open when drawn. Karambit and bayonet are one part; the karambit spins around its finger ring
- **Glass Player**: players (yourself or everyone) are drawn with an own entity shader as reflective glass - see-through body, wavy mirror image of a sky built from the fog colour, colour fringes, highlights from the entity lights. Armor, held items, capes and wings stay normal. The first-person hand is glass too
- 20 emotes; the emote wheel shows eight per page (scroll or Q / E)
- Zoom and Freelook only act while their key is held. Profiles that had them switched off are switched back on once (config/airclient/migrations.txt)

- **Kill effects**: 13 styles (new: lightning, vortex, blackhole, firework, shatter, galaxy, pillar, soul) with matching presets on the Cosmetics page, four more sounds. Effects can have later stages (rocket climbs, then bursts) and lightning bolts
- **Effect renderer**: rings and bolts are drawn as line pieces instead of dotted circles, glow uses fewer rows, tiny particles are a single rectangle, particles right in front of the camera fade out. Measured in the self-test for the default kill effect (nova, 48 particles, 3 rings, 854x480): 9.16 ms and 2808 rectangles per frame before, 0.21 ms and 444 after (one run each)
- **Cosmetic editor in game**: module menu > Cosmetics. Tabs for auras, kill effects, capes, wings and emotes; equip, favorites, aura colours, test a kill effect, play an emote. The camera goes to third person while it is open. It writes the same cosmetics.json as the launcher
- The launcher previews of the eight new kill effects are approximations (closest existing motion), the in-game effect is the real one

- **Knife hit animations**: slash, stab, chop, double and backstab replace the vanilla swing of the knife (setting "Hit animation", or "vanilla" to keep the normal swing). A hit that lands on the back of a target plays the backstab. Purely the animation of your own knife; reach, timing and damage are untouched
- **Knife in third person**: your own knife is drawn from its parts with the fist around the handle and the blade pointing forward, and tricks and hit animations pose the arm and the knife. Other players' swords stay the normal model
- **Hitboxes**: corner brackets, full box or rings with glow, a second colour while the entity is hurt. An entity whose middle is hidden behind blocks gets no hitbox
- **Toggle Sprint**: switches the game's own sprint toggle on while the module is enabled and shows the state on the HUD
- **Spotify buttons**: previous, play / pause and next appear while the chat is open; they send the Windows media keys, which act on whichever player Windows treats as active (not necessarily Spotify)
- The shader pipeline, Zoom and Freelook run from a per-frame hook and keep working with the HUD hidden (F1). Air Client particles are still part of the HUD and are hidden with it

Not checked with a real keyboard: the self-test can send real C / Left Alt key presses (AIR_REALKEYS=true), but only while the game window is in the foreground; that run was skipped because another window was in front. The glass mirrors a generated sky, not the real scene.

Limits: reflections are screen-space, so they can only mirror what is on screen (objects behind the camera or outside the view are missing) and they apply to every upward-facing surface near the camera, not to chosen blocks. Air Client particles are drawn after the pipeline and are not reflected or bloomed. Knife tricks move the whole knife; the two handles of the butterfly knife do not swing separately.

## Partial

| Area | State |
|---|---|
| Launcher translations | English complete; German covers navigation, headings and common actions |
| Launcher HUD editor | Element sizes are approximations; the in-game editor is exact |
| Custom fonts for HUD | Normal / bold / italic text styles only |
| Block Outlines | Drawn as a screen overlay; with view bobbing on, the outline can shift by a pixel or two while walking |
| Spotify Overlay | Title and artist from the Spotify window title on Windows; no album art, progress or controls |
| Motion Blur | Not active while another post effect (spectating a creeper/spider/enderman) is running on 1.21.11 |
| Hit Color | Recolors the vanilla hurt tint globally; no separate animation duration setting |
| Entity Culling | Distance-based culling, not occlusion culling |
| Auto update | Checks, downloads, verifies and starts the installer; needs an update feed URL and published builds |
| Air Cloud | Works with a folder or a self-hosted server; there is no hosted Air Cloud service |
| Forge on very old versions | Installers before 1.13 do not support headless `--installClient` |

## Open (in scope, not built yet)

- Visual modules: Custom Time, Custom Weather, Custom Fog, sky and fog colors, Custom Glint / Enchantment Visuals, Custom Lighting, Custom Fire and Water effects, Saturation / Color Customizer, Custom Item and Sword Animations, Entity Outlines, Custom Explosion Particles
- Performance modules: Chunk Optimization, Texture Optimization, Animation Optimization (the FPS Optimizer applies vanilla options instead)
- Reflective / glossy rendering (reflective glass and floors, glossy players) and a custom knife model for swords: these need an own shader pipeline and 3D models and are not built
- Cosmetics: wings and emotes (need 3D model rendering per version); shown as "Unavailable". Capes are local only - showing them to other players needs a cosmetics service
- Entity glow outlines are deliberately not built: the vanilla outline shader shows entities through walls, which is an unfair advantage
- Camera shake and FOV kick effects (need camera mixins per version)
- macOS and Linux have not been tested; all testing was on Windows 11
- Code signing of the packaged executable (an unsigned portable .exe is built by `npm run dist`)

Each of these needs version-specific rendering hooks for all three supported versions and
is planned as its own step on top of the existing module framework.

- **Custom profiles in-game (26.3):** the profile button in the module menu opens a list with + New profile (copy of the current settings, name typed in place), and per profile Rename, Duplicate and Delete (second click confirms; the last profile can not be deleted). Same files and naming as the launcher's Profiles tab, so both see each other's profiles. Self-test phase 175 creates, renames, duplicates and deletes profiles; the hover buttons themselves are not clicked by the test.

- **New look (menu + launcher):** in-game, all menu text uses the bundled Inter / Montserrat fonts (UiFont wrapper, fonts airclient:ui and airclient:ui_bold), rounded shapes are drawn in real pixels with soft edges, the sidebar has icons, counters and a sliding highlight, cards have letter badges per category and glow when on, the panel has an animated gradient rim and the world behind it is darkened with drifting colour clouds. The launcher has a 76px icon rail with tooltips, page name in the title bar, drifting aurora behind every page, glass cards, gradient buttons, and on Home a full-width canvas scene (stars, aurora, blocky hills moving in layers; own drawing, no outside assets) with a large launch button and the installation as a chip. Self-test phase 177 photographs the menu.

- **Cosmetics preview performance:** FxPreview drew every particle with canvas shadowBlur (a blur per particle per frame), resized its canvas every frame at fractional Windows scaling, and ran even when scrolled away; the v2 glass cards also re-blurred the moving background every frame. Now glow sprites are rendered once per shape/colour, previews pause outside the view and run at 40 fps (DPR capped at 1.5), and cards have no backdrop blur. Measured with scripts/perf.mjs: Particle auras 2 fps -> ~145 fps, Kill effects 3 fps with 35 stutters in 4 s -> ~145 fps with 0.

- **Module menu performance (26.3):** the new look drew rounded corners one real pixel row at a time (also on straight edges), the backdrop clouds as 12 huge round shapes and glows with up to 7 layers: about 19,000 fills per frame, 5 fps with the menu open against 66 without. Now rounded shapes merge rows (rows within one real pixel share a fill), corners use at most twice the GUI resolution, bordered boxes are two fills (Ui.box) instead of a pixel outline, the clouds are gradients and glows have at most three layers: about 920 fills per frame, 94 fps with the menu against 96 without, same look. Self-test phase 178 measures this and fails above 3,000 fills per frame.

- **MSI installer:** `npm run dist:msi` (launcher) builds `AirClient-<version>-setup.msi` with WiX through electron-builder: assisted install (welcome, licence, folder, finish with "Run Air Client"), per-user by default, desktop and Start-menu shortcuts. Own artwork from `scripts/make-installer-art.cjs` (build-installer/dialog.bmp 493x312, banner.bmp 493x58; WiX draws its texts in black, so text areas stay light) and `build-installer/license.rtf`. Tested: silent per-user install (exit 0, program, shortcuts, Apps entry, mod jar present) and uninstall (everything removed, user data in %APPDATA% kept). Not tested: starting the installed copy (a running launcher holds the single-instance lock) and the dialogs on screen. Unsigned: Windows SmartScreen will warn until the MSI is code-signed.

- **Menu key:** before, the menu key could only be reset (the launcher hint promised more). Now: in-game keyboard button next to the brand in the module menu (click, press the new key, Esc cancels; saved in the active profile right away), and in the launcher Settings > Controls a key field (Esc cancels, warns if a module already uses the key). Tested: self-test phase 179 (bind, profile file, Esc, menu stays open) and launcher/scripts/keytest.mjs (click, M, Esc, warning, restore).
