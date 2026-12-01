// Generates modules.json - the single catalogue of Air Client modules that both
// the launcher (Modules page, HUD editor) and the mod (in-game menu) read.
// Only modules that are implemented in minecraft-client are listed here; the
// mod refuses to start in self-test mode if an id here has no implementation.
//   node shared/build-catalog.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));

const bool = (id, name, def) => ({ id, name, type: 'bool', default: def });
const num = (id, name, def, min, max, step = 1) => ({ id, name, type: 'number', default: def, min, max, step });
const color = (id, name, def) => ({ id, name, type: 'color', default: def });
const pick = (id, name, def, options) => ({ id, name, type: 'enum', default: def, options });
const text = (id, name, def) => ({ id, name, type: 'text', default: def });
/** A 15x15 pixel drawing: rows of 0/1 joined by '/'. */
const pixels = (id, name, def) => ({ id, name, type: 'pixels', default: def });
const grid = (rows) => rows.map((r) => r.replaceAll('.', '0').replaceAll('#', '1')).join('/');

const AIR = '#FF65CFFF';
const AIR2 = '#FF8A9FFF';

/** Style settings every HUD element shares; implemented once in HudModule. */
const hudStyle = [
  color('textColor', 'Text color', '#FFFFFFFF'),
  color('accentColor', 'Accent color', AIR),
  pick('textStyle', 'Text style', 'normal', ['normal', 'bold', 'italic']),
  bool('chroma', 'Chroma text', false),
  bool('shadow', 'Text shadow', true),
  bool('background', 'Background', true),
  color('bgColor', 'Background color', '#8C090B10'),
  bool('border', 'Border', false),
  color('borderColor', 'Border color', AIR),
  num('radius', 'Corner radius', 3, 0, 8),
  num('padding', 'Padding', 4, 0, 12),
];

const fxStyle = (shapeDefault = 'circle') => [
  pick('shape', 'Particle shape', shapeDefault, ['circle', 'square', 'star', 'spark', 'ring', 'heart']),
  color('color1', 'Primary color', AIR),
  color('color2', 'Secondary color', AIR2),
  num('amount', 'Particle amount', 18, 2, 80),
  num('size', 'Particle size', 1, 0.3, 3, 0.1),
  num('speed', 'Animation speed', 1, 0.2, 3, 0.1),
  num('duration', 'Duration (s)', 0.7, 0.2, 3, 0.1),
  num('opacity', 'Opacity', 1, 0.1, 1, 0.05),
  num('glow', 'Glow intensity', 0.6, 0, 1, 0.05),
  bool('fade', 'Smooth fade', true),
];

const modules = [];
/** hud: [defaultX, defaultY] as fractions of the free screen space, size: preview size in GUI pixels */
function hud(id, name, category, description, pos, size, settings = [], extra = {}) {
  modules.push({ id, name, category, description, hud: { x: pos[0], y: pos[1], w: size[0], h: size[1] }, settings: [...settings, ...hudStyle], ...extra });
}
function mod(id, name, category, description, settings = [], extra = {}) {
  modules.push({ id, name, category, description, settings, ...extra });
}

// ───────── PvP ─────────
hud('cps', 'CPS Counter', 'pvp', 'Left and right clicks per second with a click pulse animation.', [0.01, 0.12], [58, 16], [
  bool('left', 'Show left CPS', true),
  bool('right', 'Show right CPS', true),
  bool('pulse', 'Click animation', true),
  pick('format', 'Format', 'L | R CPS', ['L | R CPS', 'L | R', 'CPS: L']),
]);
hud('keystrokes', 'Keystrokes', 'pvp', 'WASD, mouse buttons, spacebar and sprint with real-time press animations.', [0.01, 0.3], [62, 82], [
  bool('mouse', 'Mouse buttons', true),
  bool('mouseCps', 'CPS on mouse buttons', true),
  bool('space', 'Spacebar', true),
  bool('sprint', 'Sprint indicator', true),
  pick('layout', 'Layout', 'classic', ['classic', 'compact', 'wide']),
  color('pressedColor', 'Pressed color', '#CC65CFFF'),
  color('pressedText', 'Pressed text color', '#FF090B10'),
  num('fadeMs', 'Fade time (ms)', 120, 0, 400, 10),
]);
hud('combo-counter', 'Combo Counter', 'pvp', 'Consecutive hits you landed without being hit back.', [0.5, 0.62], [56, 16], [
  bool('animate', 'Pop animation', true),
  num('resetSeconds', 'Reset after (s)', 3, 1, 10, 0.5),
  bool('hideAtZero', 'Hide when no combo', true),
  pick('format', 'Format', '{n} Combo', ['{n} Combo', 'Combo: {n}', '{n}x']),
]);
hud('reach-display', 'Reach Display', 'pvp', 'Distance of your last hit. Informational only - reach itself is never changed.', [0.5, 0.68], [58, 16], [
  pick('format', 'Format', '{d} blocks', ['{d} blocks', 'Reach: {d}', '{d}m']),
  num('decimals', 'Decimals', 2, 0, 3),
  num('holdSeconds', 'Show for (s)', 4, 1, 15),
]);
hud('armor-status', 'Armor Status', 'pvp', 'Armor and held item icons with durability.', [0.99, 0.6], [70, 84], [
  pick('layout', 'Layout', 'vertical', ['vertical', 'horizontal']),
  pick('durability', 'Durability', 'value', ['value', 'percent', 'bar', 'none']),
  bool('names', 'Item names', false),
  bool('heldItems', 'Held items', true),
  bool('durabilityColors', 'Color by durability', true),
]);
hud('potion-effects', 'Potion Effects', 'pvp', 'Active effects with icon, level and remaining time. Can hide the vanilla icons.', [0.99, 0.2], [96, 44], [
  bool('icons', 'Icons', true),
  bool('names', 'Effect names', true),
  pick('order', 'Order', 'duration', ['duration', 'name', 'applied']),
  bool('hideVanilla', 'Hide vanilla effect icons', true),
  bool('blink', 'Blink when expiring', true),
]);
hud('target-hud', 'Target HUD', 'pvp', 'Name, health, armor and distance of the entity you are fighting.', [0.62, 0.55], [124, 40], [
  bool('animateBar', 'Animated health bar', true),
  bool('showArmor', 'Armor', true),
  bool('showDistance', 'Distance', true),
  bool('showHead', 'Player head', true),
  color('barColor', 'Health color', AIR),
  color('barLowColor', 'Low health color', '#FFFF5C7A'),
  num('holdSeconds', 'Keep after last hit (s)', 4, 1, 15),
]);
hud('block-counter', 'Block Counter', 'pvp', 'Blocks left in your hand and inventory - built for bridging.', [0.5, 0.74], [54, 16], [
  pick('count', 'Count', 'held type', ['held type', 'all blocks']),
  pick('format', 'Format', '{n} blocks', ['{n} blocks', 'Blocks: {n}', '{n}']),
  bool('icon', 'Item icon', true),
  num('warnBelow', 'Warn below', 16, 0, 64),
]);
hud('kill-counter', 'Kill Counter', 'pvp', 'Kills this session, detected from your final hits.', [0.01, 0.2], [52, 16], [
  pick('format', 'Format', 'Kills: {n}', ['Kills: {n}', '{n} Kills', '{n}']),
  bool('playersOnly', 'Players only', false),
]);
hud('arrow-counter', 'Arrow Counter', 'pvp', 'Arrows in your inventory.', [0.4, 0.92], [40, 18], [bool('icon', 'Item icon', true), bool('onlyWithBow', 'Only while holding a bow', false)]);
hud('totem-counter', 'Totem Counter', 'pvp', 'Totems of Undying in your inventory.', [0.34, 0.92], [40, 18], [bool('icon', 'Item icon', true), bool('hideAtZero', 'Hide at zero', false)]);
hud('firework-counter', 'Firework Counter', 'pvp', 'Firework rockets in your inventory.', [0.28, 0.92], [40, 18], [bool('icon', 'Item icon', true), bool('onlyWithElytra', 'Only while wearing an elytra', false)]);
hud('inventory-hud', 'Inventory Status', 'pvp', 'Your main inventory on screen at all times.', [0.99, 0.95], [166, 58], [bool('hideEmpty', 'Hide when empty', false), num('slotAlpha', 'Slot opacity', 0.35, 0, 1, 0.05)]);
hud('session-stats', 'Session Statistics', 'pvp', 'Kills, hits, best combo, average reach and playtime for this session.', [0.01, 0.55], [96, 62], [
  bool('kills', 'Kills', true),
  bool('hits', 'Hits landed', true),
  bool('bestCombo', 'Best combo', true),
  bool('avgReach', 'Average reach', true),
  bool('time', 'Session time', true),
]);

mod('hit-color', 'Hit Color', 'pvp', 'Recolors the damage tint entities flash with when they are hurt.', [
  color('color', 'Tint color', '#FF65CFFF'),
  num('opacity', 'Opacity', 0.45, 0.05, 1, 0.05),
]);
mod('hit-sound', 'Hit Sound', 'pvp', 'Plays an extra sound when your hit lands.', [
  pick('sound', 'Sound', 'orb', ['orb', 'ding', 'pop', 'bell', 'click', 'crit', 'anvil']),
  num('volume', 'Volume', 0.8, 0, 1, 0.05),
  num('pitch', 'Pitch', 1, 0.5, 2, 0.05),
  bool('critPitch', 'Higher pitch on crits', true),
]);
mod('crosshair', 'Crosshair Customizer', 'pvp', 'Replaces the vanilla crosshair with a fully configurable one.', [
  pick('shape', 'Shape', 'cross', ['cross', 'dot', 'circle', 'square', 'plus-dot', 't-shape', 'chevron', 'custom']),
  pixels('pattern', 'Custom crosshair (shape: custom)', grid(['...............', '...............', '.......#.......', '.......#.......', '.......#.......', '...............', '...............', '..###.....###..', '...............', '...............', '.......#.......', '.......#.......', '.......#.......', '...............', '...............'])),
  num('pixelSize', 'Custom pixel size', 2, 1, 6),
  num('size', 'Size', 5, 1, 20),
  num('thickness', 'Thickness', 1, 1, 6),
  num('gap', 'Gap', 2, 0, 12),
  color('color', 'Color', '#FFFFFFFF'),
  bool('outline', 'Outline', true),
  color('outlineColor', 'Outline color', '#C0000000'),
  bool('dot', 'Center dot', false),
  bool('dynamic', 'Expand while moving', true),
  bool('hitFlash', 'Flash on hit', true),
  color('entityColor', 'Color on entity', '#FFFF5C7A'),
  bool('highlightEntity', 'Change color on entity', true),
  bool('hideInThirdPerson', 'Hide in third person', true),
]);

// ───────── Crazy PvP visuals ─────────
mod('hit-particles', 'Hit Particles', 'visuals', 'Bursts of custom particles where your hits land.', [
  pick('style', 'Effect style', 'burst', ['burst', 'fountain', 'spiral', 'shockwave', 'confetti']),
  ...fxStyle('circle'),
  bool('vanillaCrit', 'Extra vanilla crit particles', false),
  num('vanillaMultiplier', 'Vanilla particle multiplier', 2, 1, 8),
]);
mod('crit-effects', 'Critical Effects', 'visuals', 'A stronger effect when you land a critical hit.', [
  pick('style', 'Effect style', 'shockwave', ['burst', 'fountain', 'spiral', 'shockwave', 'confetti']),
  ...fxStyle('star').map((s) => (s.id === 'color1' ? { ...s, default: '#FFFFD166' } : s.id === 'color2' ? { ...s, default: '#FFFF5C7A' } : s)),
  bool('screenFlash', 'Screen flash', true),
  color('flashColor', 'Flash color', '#40FFD166'),
]);
mod('kill-effects', 'Kill Effects', 'visuals', 'Particle explosion, expanding rings and a sound when you get a kill.', [
  pick('style', 'Effect style', 'nova', ['nova', 'rings', 'burst', 'spiral', 'confetti', 'lightning', 'vortex', 'blackhole', 'firework', 'shatter', 'galaxy', 'pillar', 'soul']),
  ...fxStyle('star').map((s) => (s.id === 'amount' ? { ...s, default: 48 } : s.id === 'duration' ? { ...s, default: 1.4 } : s)),
  num('rings', 'Ring count', 3, 0, 6),
  bool('screenAnimation', 'Screen animation', true),
  pick('sound', 'Sound', 'levelup', ['none', 'levelup', 'thunder', 'bell', 'firework', 'wither', 'explosion', 'chime', 'beacon', 'trident']),
  num('volume', 'Sound volume', 0.7, 0, 1, 0.05),
]);
mod('damage-indicators', 'Damage Indicators', 'visuals', 'Floating damage numbers above the entities you hit.', [
  color('color', 'Color', '#FFFF5C7A'),
  color('critColor', 'Critical color', '#FFFFD166'),
  num('scale', 'Scale', 1, 0.5, 3, 0.1),
  num('duration', 'Duration (s)', 1, 0.3, 3, 0.1),
  pick('motion', 'Motion', 'rise', ['rise', 'arc', 'static']),
  bool('hearts', 'Show as hearts', false),
  bool('allEntities', 'All nearby entities', false),
]);
mod('projectile-trails', 'Projectile Trails', 'visuals', 'Glowing trails behind arrows, pearls, tridents and other projectiles.', [
  pick('style', 'Trail style', 'ribbon', ['ribbon', 'sparkle', 'comet', 'helix']),
  ...fxStyle('circle').filter((s) => !['amount'].includes(s.id)),
  num('density', 'Trail density', 3, 1, 8),
  bool('ownOnly', 'Only my projectiles', false),
]);
mod('movement-trail', 'Movement Effects', 'visuals', 'A light particle trail at your feet while sprinting (visible in third person).', [
  ...fxStyle('circle').filter((s) => !['amount'].includes(s.id)),
  num('density', 'Density', 2, 1, 6),
  bool('sprintOnly', 'Only while sprinting', true),
]);
mod('block-particles', 'Block Break Particles', 'visuals', 'A colored burst when you break a block.', [...fxStyle('square')]);
mod('camera-effects', 'Camera Effects', 'visuals', 'Screen-space effects: hit vignette, low-health pulse and a kill flash. Visual only.', [
  bool('hitVignette', 'Hit vignette', true),
  color('hitColor', 'Hit vignette color', '#3065CFFF'),
  bool('hurtVignette', 'Damage vignette', true),
  color('hurtColor', 'Damage color', '#50FF5C7A'),
  bool('lowHealthPulse', 'Low health pulse', true),
  num('lowHealthAt', 'Low health at (hearts)', 3, 1, 10),
  bool('cinematicBars', 'Cinematic bars', false),
  num('barSize', 'Bar size', 0.1, 0.02, 0.25, 0.01),
  num('intensity', 'Intensity', 1, 0.1, 2, 0.1),
]);
mod('fullbright', 'Fullbright', 'visuals', 'Raises brightness beyond the vanilla limit so caves and nights stay visible.', [num('brightness', 'Brightness', 10, 1, 15, 0.5)]);
mod('dynamic-fov', 'Dynamic FOV', 'visuals', 'Controls how strongly speed, sprinting and bows change your field of view.', [
  num('strength', 'FOV effect strength', 0, 0, 1, 0.05),
]);
mod('scoreboard', 'Scoreboard Customizer', 'visuals', 'Hide, scale or move the sidebar scoreboard.', [
  bool('hide', 'Hide scoreboard', false),
  num('scale', 'Scale', 1, 0.5, 1.5, 0.05),
  num('offsetX', 'Offset X', 0, -300, 300),
  num('offsetY', 'Offset Y', 0, -300, 300),
]);
mod('boss-bar', 'Boss Bar Customizer', 'visuals', 'Hide, scale or move boss bars.', [
  bool('hide', 'Hide boss bars', false),
  num('scale', 'Scale', 1, 0.5, 1.5, 0.05),
  num('offsetY', 'Offset Y', 0, 0, 300),
]);
mod('particle-customizer', 'Particle Customizer', 'visuals', 'Global control over Air Client particles: density, size and performance mode.', [
  num('density', 'Global density', 1, 0.1, 2, 0.05),
  num('sizeScale', 'Global size', 1, 0.3, 2, 0.05),
  num('maxParticles', 'Particle limit', 1200, 100, 4000, 50),
  bool('performanceMode', 'Performance mode (no glow)', false),
  bool('occlusion', 'Hide behind blocks', true),
]);

mod('zoom', 'Zoom', 'visuals', 'Hold the key to zoom in. Scroll while zooming to change the level.', [
  num('factor', 'Zoom level', 4, 1.5, 12, 0.5),
  bool('smooth', 'Smooth zoom animation', true),
  bool('scroll', 'Scroll to adjust', true),
  bool('cinematic', 'Cinematic camera while zooming', false),
], { defaultKey: 67, holdKey: true, defaultEnabled: true });
mod('freelook', 'Freelook', 'visuals', 'Hold the key to look around in third person without turning your character. Some servers do not allow this - check their rules.', [
  bool('invertPitch', 'Invert vertical', false),
  num('distance', 'Camera distance', 4, 2, 8, 0.5),
], { defaultKey: 342, holdKey: true, defaultEnabled: true });
mod('motion-blur', 'Motion Blur', 'visuals', 'Blends each frame with the previous ones for smooth motion trails.', [
  num('strength', 'Strength', 3, 1, 5),
]);
mod('atmosphere', 'Atmosphere', 'visuals', 'Ambient particles and a color mood around you: snow, rain, fireflies, ash, petals or stardust.', [
  pick('style', 'Particles', 'fireflies', ['none', 'snow', 'rain', 'fireflies', 'ash', 'petals', 'stardust']),
  num('density', 'Density', 1, 0.2, 3, 0.1),
  color('color1', 'Primary color', '#FFC7A6FF'),
  color('color2', 'Secondary color', '#FF7B4DFF'),
  num('size', 'Particle size', 1, 0.4, 2.5, 0.1),
  num('glow', 'Glow', 0.7, 0, 1, 0.05),
  bool('skyOnly', 'Only under open sky', true),
  bool('tint', 'Color mood', true),
  color('tintColor', 'Mood color', '#FF7B4DFF'),
  num('tintStrength', 'Mood strength', 0.14, 0, 0.5, 0.01),
  bool('vignette', 'Vignette', true),
]);
mod('shaders', 'Air Shaders', 'visuals', 'A full shader pipeline for the world: animated shader sky, mirror reflections on wet ground, bloom and color grading. Pick a look or build your own.', [
  pick('look', 'Look', 'ember', ['ember', 'neon', 'void', 'frost', 'custom']),
  num('strength', 'Look strength', 1, 0.2, 1.5, 0.05),
  pick('reflections', 'Ground reflections', 'always', ['off', 'rain', 'always']),
  num('reflectionStrength', 'Reflection strength', 1, 0.1, 1, 0.05),
  num('ripples', 'Rain ripples', 0.6, 0, 1, 0.05),
  bool('bloom', 'Bloom', true),
  num('bloomRadius', 'Bloom radius', 0.6, 0, 1, 0.05),
  num('brightness', 'Brightness', 1, 0.5, 1.5, 0.05),
  num('grain', 'Film grain', 0, 0, 1, 0.05),
  pick('sky', 'Custom look: sky (northern, starfall, storm and blackhole replace the whole sky)', 'energy', ['none', 'energy', 'aurora', 'nebula', 'northern', 'starfall', 'storm', 'blackhole']),
  num('skyIntensity', 'Custom look: sky intensity', 1, 0, 1.5, 0.05),
  color('skyColor1', 'Custom look: sky color 1', '#FFFF8A1A'),
  color('skyColor2', 'Custom look: sky color 2', '#FF7A2A05'),
  num('bloomIntensity', 'Custom look: bloom intensity', 0.5, 0, 1, 0.05),
  num('bloomThreshold', 'Custom look: bloom threshold', 0.6, 0.1, 0.95, 0.05),
  num('saturation', 'Custom look: saturation', 1.2, 0, 2, 0.05),
  num('contrast', 'Custom look: contrast', 1.1, 0.5, 1.5, 0.05),
  bool('tint', 'Custom look: color mood', true),
  color('tintColor', 'Custom look: mood color', '#FFFFB070'),
  num('tintStrength', 'Custom look: mood strength', 0.3, 0, 1, 0.05),
  num('vignette', 'Custom look: vignette', 0.35, 0, 1, 0.05),
  num('chromatic', 'Custom look: chromatic aberration', 0.1, 0, 1, 0.05),
], { versions: ['1.21.11', '26.3'], defaultEnabled: true });
mod('knife', 'Knives', 'visuals', 'Shows every sword as a knife: butterfly, karambit or bayonet, with skin finishes. The butterfly knife is built from a blade and two handles that swing separately. The key plays a knife trick in first person, and hits have their own animations (slash, stab, chop, double, backstab). Your own knife, its tricks and its hit animations also show in third person. Changing model or finish reloads resources once.', [
  pick('model', 'Knife', 'butterfly', ['butterfly', 'karambit', 'bayonet']),
  pick('finish', 'Finish', 'marble', ['material', 'marble', 'fade', 'doppler', 'tiger', 'crimson', 'damascus', 'chrome', 'carbon', 'night']),
  pick('trick', 'Trick on key', 'cycle', ['cycle', 'flick', 'fan', 'spin', 'flip', 'twirl', 'inspect']),
  bool('openOnEquip', 'Draw animation (flick open, spin in or toss)', true),
  bool('idleSway', 'Gentle sway while held', true),
  pick('hitAnimation', 'Hit animation', 'slash', ['vanilla', 'slash', 'stab', 'chop', 'double', 'backstab', 'cycle']),
  bool('backstabBehind', 'Backstab when you hit from behind', true),
  num('hitSpeed', 'Hit animation speed', 1, 0.5, 2, 0.1),
  bool('trickOnKill', 'Flip on kill', true),
], { versions: ['1.21.11', '26.3'], defaultKey: 71, holdKey: true });
mod('glass-player', 'Glass Player', 'visuals', 'Turns players into reflective glass: see-through bodies with bright edges and highlights that follow the light. Armor, items and capes stay as they are.', [
  pick('players', 'Applies to', 'everyone', ['self', 'everyone']),
  color('tint', 'Glass tint', '#FFBFE9FF'),
  num('opacity', 'Opacity', 0.55, 0.15, 1, 0.05),
  bool('hands', 'First-person hand', true),
], { versions: ['1.21.11', '26.3'] });
mod('hitboxes', 'Hitboxes', 'visuals', 'Glowing hitboxes in the Air Client look: corner brackets, a full box or rings, flashing when the entity is hit. Only for entities you can see - nothing is drawn through walls.', [
  pick('style', 'Style', 'corners', ['corners', 'box', 'ring']),
  pick('targets', 'Show on', 'players', ['players', 'all', 'target']),
  color('color', 'Color', '#FF65CFFF'),
  color('hurtColor', 'Color when hit', '#FFFF5C7A'),
  bool('chroma', 'Chroma', false),
  bool('glow', 'Glow', true),
  num('width', 'Line width', 2, 1, 5, 0.5),
  num('range', 'Range (blocks)', 24, 6, 48, 2),
  bool('self', 'Own hitbox in third person', false),
], { versions: ['1.21.11', '26.3'] });
mod('custom-sky', 'Custom Sky', 'visuals', 'Replaces the moon with a ringed planet and the sun with a soft star. Toggling reloads resources once.', []);
mod('block-outline', 'Block Outlines', 'visuals', 'Custom outline for the block you are looking at.', [
  color('color', 'Outline color', '#FF65CFFF'),
  num('width', 'Line width', 2, 1, 6),
  bool('glow', 'Glow', true),
  bool('chroma', 'Chroma', false),
  bool('hideVanilla', 'Hide the vanilla outline', true),
]);

// ───────── HUD ─────────
hud('fps', 'FPS Counter', 'hud', 'Frames per second.', [0.01, 0.01], [44, 16], [pick('format', 'Format', '{n} FPS', ['{n} FPS', 'FPS: {n}', '{n}']), bool('colorByFps', 'Color by frame rate', false)]);
hud('ping', 'Ping Display', 'hud', 'Your latency to the current server.', [0.01, 0.045], [44, 16], [pick('format', 'Format', '{n} ms', ['{n} ms', 'Ping: {n}', '{n}']), bool('colorByPing', 'Color by ping', true)]);
hud('coordinates', 'Coordinates', 'hud', 'Your position, optionally with direction and biome.', [0.01, 0.08], [86, 40], [
  pick('layout', 'Layout', 'vertical', ['vertical', 'horizontal']),
  num('decimals', 'Decimals', 0, 0, 2),
  bool('direction', 'Facing direction', true),
  bool('biome', 'Biome', false),
  bool('nether', 'Nether / Overworld coordinates', false),
]);
hud('direction', 'Direction HUD', 'hud', 'The direction you are facing.', [0.5, 0.02], [44, 16], [pick('format', 'Format', 'full', ['full', 'short', 'degrees'])]);
hud('compass', 'Compass', 'hud', 'A horizontal compass strip with cardinal markers.', [0.5, 0.01], [180, 18], [num('width', 'Width', 180, 80, 400, 10), bool('degrees', 'Degree marks', true)]);
hud('clock', 'Clock', 'hud', 'Real-world or in-game time.', [0.99, 0.01], [46, 16], [pick('source', 'Time', 'real', ['real', 'game']), bool('seconds', 'Seconds', false), bool('h24', '24-hour format', true)]);
hud('stopwatch', 'Stopwatch', 'hud', 'A stopwatch. Its keybind starts/stops; hold sneak while pressing to reset.', [0.99, 0.045], [58, 16], [bool('millis', 'Milliseconds', true)]);
hud('playtime', 'Playtime Counter', 'hud', 'How long this session has been running.', [0.99, 0.08], [70, 16], [pick('format', 'Format', 'Playtime: {t}', ['Playtime: {t}', '{t}'])]);
hud('memory', 'Memory Display', 'hud', 'Java heap usage.', [0.99, 0.115], [86, 16], [pick('format', 'Format', 'percent', ['percent', 'used/max', 'both']), bool('bar', 'Usage bar', false)]);
hud('biome', 'Biome Display', 'hud', 'The biome you are standing in.', [0.01, 0.16], [80, 16], [bool('label', 'Label', true)]);
hud('world-info', 'World Information', 'hud', 'Dimension, day, time of day and weather.', [0.01, 0.42], [92, 50], [bool('dimension', 'Dimension', true), bool('day', 'Day', true), bool('time', 'Time of day', true), bool('weather', 'Weather', true)]);
hud('server-info', 'Server Information', 'hud', 'Server address, player count and ping.', [0.99, 0.15], [110, 40], [bool('address', 'Address', true), bool('players', 'Player count', true), bool('ping', 'Ping', false)]);
hud('durability', 'Durability Display', 'hud', 'Durability of the item in your hand.', [0.6, 0.92], [70, 18], [pick('format', 'Format', 'value', ['value', 'percent']), bool('icon', 'Item icon', true), num('warnBelow', 'Warn below (%)', 10, 0, 50)]);
hud('item-counter', 'Item Counter', 'hud', 'How many of the held item you carry in total.', [0.66, 0.92], [40, 18], [bool('icon', 'Item icon', true)]);
hud('custom-text', 'Custom Text', 'hud', 'Your own text. Placeholders: {name} {fps} {ping} {x} {y} {z} {time} {server}.', [0.5, 0.1], [90, 16], [text('text', 'Text', 'Air Client - {fps} FPS')]);
hud('custom-image', 'Custom Image', 'hud', 'Shows a PNG from config/airclient/images.', [0.9, 0.3], [64, 64], [text('file', 'File name', 'image.png'), num('width', 'Width', 64, 8, 512), num('height', 'Height', 64, 8, 512)]);
hud('watermark', 'Watermark', 'hud', 'The Air Client mark.', [0.01, 0.99], [70, 16], [pick('style', 'Style', 'logo', ['logo', 'text', 'slogan']), bool('version', 'Version', false), bool('onlyInGuis', 'Only in menus (chest, pause, inventory)', false)]);
hud('toggle-sprint', 'Toggle Sprint', 'hud', 'One press of the sprint key keeps you sprinting until you press it again, and shows the state on the HUD.', [0.01, 0.97], [118, 16], [bool('showText', 'Show status text', true)], { versions: ['1.21.11', '26.3'] });
hud('spotify', 'Spotify Overlay', 'hud', 'Shows the song playing in the Spotify desktop app (Windows). Reads the window title only - no login needed. With the chat open it shows buttons for previous, play / pause and next (Windows media keys).', [0.99, 0.5], [150, 28], [bool('hidePaused', 'Hide when paused', true), bool('controls', 'Playback buttons while the chat is open (26.3)', true), bool('cover', 'Album cover (looks the song up on iTunes, 26.3 only)', true), bool('equalizer', 'Animated equalizer', true), num('maxWidth', 'Maximum width', 150, 80, 260, 10)]);
hud('keybind-display', 'Keybind Display', 'hud', 'Lists the module keybinds you have set.', [0.99, 0.4], [100, 40], [bool('onlyEnabled', 'Only enabled modules', false), num('max', 'Maximum rows', 8, 1, 20)]);

// ───────── Performance ─────────
mod('fps-optimizer', 'FPS Optimizer', 'performance', 'Applies a tuned set of vanilla video options while enabled and restores yours when disabled.', [
  pick('preset', 'Preset', 'balanced', ['balanced', 'competitive', 'potato']),
  bool('unfocusedLimit', 'Limit FPS when unfocused', true),
  num('unfocusedFps', 'Unfocused FPS', 15, 5, 60, 5),
]);
mod('entity-culling', 'Entity Culling', 'performance', 'Skips rendering of non-player entities beyond a distance you choose.', [
  num('distance', 'Entity distance (blocks)', 48, 16, 128, 4),
  bool('keepPlayers', 'Always render players', true),
  bool('cullItems', 'Cull dropped items sooner', true),
  num('itemDistance', 'Item distance (blocks)', 24, 8, 64, 4),
]);
mod('particle-optimizer', 'Particle Optimizer', 'performance', 'Lowers particle load automatically when the frame rate drops.', [
  num('targetFps', 'Target FPS', 120, 30, 360, 10),
  pick('floor', 'Lowest vanilla setting', 'decreased', ['all', 'decreased', 'minimal']),
]);
mod('dynamic-render-distance', 'Dynamic Render Distance', 'performance', 'Raises or lowers render distance to hold a target frame rate.', [
  num('targetFps', 'Target FPS', 90, 30, 360, 10),
  num('min', 'Minimum chunks', 6, 2, 16),
  num('max', 'Maximum chunks', 16, 4, 32),
]);
hud('performance-monitor', 'Performance Monitor', 'performance', 'Live frame-time graph with average and 1% low FPS.', [0.01, 0.75], [120, 52], [num('seconds', 'History (s)', 6, 2, 20), bool('lows', 'Show 1% low', true)]);
hud('performance-diagnostics', 'Performance Diagnostics', 'performance', 'Frame time, entity and particle counts, memory and render distance at a glance.', [0.01, 0.88], [118, 62], [bool('entities', 'Entities', true), bool('particles', 'Air particles', true), bool('chunks', 'Render distance', true), bool('memory', 'Memory', true)]);

// ───────── Cosmetics ─────────
mod('emotes', 'Emotes', 'cosmetics', 'Hold the key to open the emote wheel, point at an emote and let go. Scroll for more emotes. Press the key again to stop an emote.', [
  num('seconds', 'Duration (s)', 4, 1, 15, 0.5),
  num('speed', 'Animation speed', 1, 0.4, 2, 0.1),
  bool('thirdPerson', 'Switch to third person while playing', true),
  bool('wheel', 'Emote wheel (off: play the equipped emote directly)', true),
], { defaultKey: 66, versions: ['1.21.11', '26.3'], defaultEnabled: true, holdKey: true });
mod('cosmetic-particles', 'Particle Cosmetics', 'cosmetics', 'Shows your equipped particle aura (visible in third person and to you only).', [num('density', 'Density', 1, 0.2, 2, 0.1), bool('firstPerson', 'Show in first person', false)]);

// ───────── Visual pack (26.3) ─────────
// Ported ideas from the MIT-licensed "Visual Client Community" (c) 2026 Alatic, rebuilt on Air Client's own
// renderer. Only visual and informational modules; its ESP and block-highlight modules are left out on purpose.
const v263 = { versions: ['1.21.11', '26.3'] };
const handOffsets = (p, label) => [
  num(p + 'X', label + ': sideways', 0, -1, 1, 0.01),
  num(p + 'Y', label + ': height', 0, -1, 1, 0.01),
  num(p + 'Z', label + ': depth', 0, -1, 1, 0.01),
  num(p + 'Scale', label + ': size', 1, 0.3, 2, 0.05),
  num(p + 'Pitch', label + ': tilt up / down', 0, -90, 90, 1),
  num(p + 'Yaw', label + ': turn', 0, -90, 90, 1),
  num(p + 'Roll', label + ': roll', 0, -180, 180, 1),
];
mod('viewmodel', 'Viewmodel', 'visuals', 'Position, size and rotation of your first-person hands and held items. Appearance only.', [
  ...handOffsets('main', 'Main hand'),
  bool('linked', 'Off hand mirrors the main hand', true),
  ...handOffsets('off', 'Off hand'),
], v263);
mod('low-shield', 'Low Shield', 'visuals', 'Lowers the shield in first person, also while blocking. Appearance only.', [num('amount', 'Lowering', 0.3, 0, 0.65, 0.05)], v263);
mod('low-axe', 'Low Axe', 'visuals', 'Lowers axes in first person for a clearer view. Appearance only.', [num('amount', 'Lowering', 0.3, 0, 0.65, 0.05)], v263);
mod('small-sword', 'Small Sword', 'visuals', 'Smaller first-person swords (and knives). Does not change reach or hits.', [num('scale', 'Sword size', 0.65, 0.3, 1, 0.05)], v263);
mod('totem-size', 'Totem Size', 'visuals', 'Size of the Totem of Undying in your first-person hands.', [num('scale', 'Size in hand', 0.7, 0.25, 2, 0.05)], v263);
mod('swing-speed', 'Swing Speed', 'visuals', 'Speed of the first-person swing animation. Only the animation - attack cooldown and hits stay exactly the same.', [num('speed', 'Speed multiplier', 1.5, 0.3, 4, 0.05)], v263);
mod('camera-motion', 'Camera Motion', 'visuals', 'A soft camera dip when you land and a small lift-off when you jump, in first person.', [
  num('landBounce', 'Landing dip', 1, 0, 2, 0.05),
  num('jumpDip', 'Jump lift-off', 0.4, 0, 2, 0.05),
  num('stiffness', 'Spring stiffness', 1, 0.4, 2, 0.05),
], v263);
mod('jump-circles', 'Jump Circles', 'visuals', 'Glowing circles on the ground where you jump off and land.', [
  pick('style', 'Design', 'double', ['single', 'double', 'pulse', 'reactor']),
  pick('when', 'Show on', 'both', ['landing', 'jump', 'both']),
  color('color', 'Color', AIR),
  color('color2', 'Second color', AIR2),
  num('radius', 'Radius (blocks)', 1.2, 0.5, 3, 0.1),
  num('duration', 'Duration (s)', 0.8, 0.3, 2.5, 0.1),
  num('opacity', 'Opacity', 0.9, 0.1, 1, 0.05),
], v263);
mod('landing-fx', 'Landing FX', 'visuals', 'Dust in the color of the ground and an impact ring when you land. Harder landings kick up more; long falls add a shockwave.', [
  bool('dust', 'Surface dust', true),
  bool('ring', 'Impact ring', true),
  bool('shockwave', 'Shockwave after long falls', true),
  num('minFall', 'Minimum fall (blocks)', 1.5, 0.5, 6, 0.5),
  num('amount', 'Dust amount', 14, 4, 50),
  color('ringColor', 'Ring color', '#FFFFFFFF'),
], v263);
mod('footsteps', 'Footsteps', 'visuals', 'Fading footprints on the ground behind you.', [
  pick('style', 'Design', 'prints', ['prints', 'glow', 'rings', 'sparks']),
  color('color', 'Color', AIR),
  bool('chroma', 'Chroma', false),
  num('seconds', 'Visible for (s)', 4, 1, 12, 0.5),
  num('size', 'Size', 1, 0.5, 2, 0.1),
  bool('sprintOnly', 'Only while sprinting', false),
], v263);
mod('player-trails', 'Player Trails', 'visuals', 'A continuous ribbon behind you instead of single particles: ribbon, twin ribbons, rainbow or a flame tail. Visible in third person.', [
  pick('style', 'Trail', 'ribbon', ['ribbon', 'twin', 'rainbow', 'flame']),
  color('color', 'Color', AIR),
  color('color2', 'Fade-out color', AIR2),
  num('seconds', 'Length (s)', 1.2, 0.3, 4, 0.1),
  num('width', 'Width', 4, 1, 12, 0.5),
  bool('glow', 'Soft glow', true),
  pick('height', 'Attached at', 'back', ['feet', 'back', 'head']),
], v263);
mod('totem-particles', 'Totem Particles', 'visuals', 'A custom burst when you or another player pops a Totem of Undying.', [
  pick('style', 'Burst', 'sparks', ['sparks', 'hearts', 'nova', 'firework', 'galaxy']),
  color('color1', 'Primary color', '#FFFFD166'),
  color('color2', 'Secondary color', '#FF5CE6A1'),
  num('amount', 'Particle amount', 40, 10, 120),
  bool('rings', 'Rings', true),
  bool('others', 'Other players too', true),
], v263);
mod('explosion-fx', 'Explosion FX', 'visuals', 'Explosions get a pressure ring, a glowing burst, flying embers and a short flash when you are close.', [
  pick('style', 'Style', 'shockwave', ['shockwave', 'inferno', 'nova', 'void']),
  color('color1', 'Primary color', '#FFFFD166'),
  color('color2', 'Secondary color', '#FFFF5C2D'),
  num('amount', 'Particle amount', 36, 8, 120),
  bool('flash', 'Screen flash when close', true),
  num('flashRange', 'Flash range (blocks)', 10, 3, 24),
], v263);
mod('world-effects', 'World Effects', 'visuals', 'Extra ambience around you: autumn leaves, prismatic bubbles, wandering souls, prism shards, lunar moths, rune blooms, light pillars and rift sparks. Combine as many as you like.', [
  bool('leaves', 'Autumn leaves', true),
  bool('bubbles', 'Prismatic bubbles', false),
  bool('souls', 'Wandering souls', false),
  bool('shards', 'Prism shards', false),
  bool('moths', 'Lunar moths', false),
  bool('runes', 'Rune blooms', false),
  bool('pillars', 'Light pillars', false),
  bool('rifts', 'Rift sparks', false),
  bool('customColors', 'Use my colors', false),
  color('color1', 'Primary color', '#FFC4A0FF'),
  color('color2', 'Highlight color', '#FFFFFFFF'),
  num('density', 'Density', 1, 0.2, 3, 0.1),
  num('radius', 'Radius (blocks)', 14, 5, 28),
], v263);
mod('shooting-stars', 'Shooting Stars', 'visuals', 'Shooting stars with fading tails cross the sky, with an occasional meteor shower.', [
  num('frequency', 'Stars per minute', 12, 1, 60),
  num('showerChance', 'Meteor shower chance', 0.15, 0, 1, 0.05),
  num('length', 'Tail length', 1, 0.3, 2.5, 0.1),
  color('color', 'Color', '#FFDAE8FF'),
  bool('nightOnly', 'Night only', true),
], v263);
mod('storm', 'Storm', 'visuals', 'A thunderstorm only you can see: rain, dark sky, lightning flashes and distant thunder. The weather on the server does not change.', [
  num('intensity', 'Rain intensity', 1, 0.2, 1, 0.05),
  bool('thunder', 'Dark thunder sky', true),
  bool('lightning', 'Lightning flashes', true),
  num('lightningRate', 'Flashes per minute', 5, 1, 20),
  bool('sound', 'Thunder sound', true),
], v263);
mod('no-clouds', 'No Clouds', 'visuals', 'Hides the clouds while enabled and puts your own setting back afterwards.', [], v263);
mod('clear-water', 'Clear Water', 'visuals', 'Removes the fog under water so you can see far while diving.', [], v263);
mod('no-particles', 'No Particles', 'performance', 'Hides all Minecraft particles. Air Client effects can be hidden too.', [bool('air', 'Also hide Air Client particles', false)], v263);
mod('item-physics', 'Item Physics', 'visuals', 'Dropped items tumble while falling and lie flat on the ground instead of hovering and spinning. Pickup stays the same.', [
  bool('tumble', 'Tumble in the air', true),
  num('tumbleSpeed', 'Tumble speed', 1, 0.2, 3, 0.1),
], v263);
mod('attack-indicator', 'Attack Indicator', 'pvp', 'Shows your attack cooldown at the crosshair in one of eight designs. Same information as the vanilla indicator, which is hidden while this is on.', [
  pick('style', 'Design', 'ring', ['ring', 'arc', 'bar', 'split', 'segments', 'battery', 'brackets', 'hairline']),
  color('color', 'Color', '#FFFFFFFF'),
  color('readyColor', 'Ready color', AIR),
  num('size', 'Size', 1, 0.5, 2.5, 0.1),
  num('offsetY', 'Distance below crosshair', 12, -40, 60),
  bool('hideWhenReady', 'Hide when ready', true),
  bool('target', 'Ready flash only with a target', false),
], v263);
hud('xp-bar', 'Experience Bar', 'hud', 'An animated experience bar you can move and scale, in six themes. Hides the vanilla bar.', [0.5, 0.9], [182, 12], [
  pick('theme', 'Theme', 'stream', ['stream', 'segments', 'pulse', 'glass', 'rainbow', 'thin']),
  color('barColor', 'Bar color', '#FF7CFF6B'),
  color('barColor2', 'Second color', AIR),
  num('width', 'Width', 182, 60, 320, 2),
  num('thickness', 'Thickness', 5, 2, 12),
  bool('level', 'Level number', true),
  bool('hideVanilla', 'Hide vanilla bar', true),
], v263);
mod('shulker-preview', 'Shulker Preview', 'hud', 'Hover a shulker box in any inventory to see its 27 slots. Read-only - shows what the item already tells your client.', [
  bool('tint', 'Tint in the color of the box', true),
  num('scale', 'Size', 1, 0.6, 1.6, 0.1),
], { versions: ['1.21.11', '26.3'], defaultEnabled: true });
mod('waypoints', 'Waypoints', 'hud', 'Press the key to mark where you stand; hold sneak and press it to remove the nearest mark. Marks are kept per world or server and dimension and shown as a beam with name and distance. A death point is added when you die.', [
  bool('beam', 'Beam', true),
  bool('distance', 'Distance', true),
  bool('deathPoint', 'Mark where you died', true),
  color('color', 'Color', AIR),
  num('maxDistance', 'Hide beyond (blocks, 0 = never)', 0, 0, 5000, 50),
  num('scale', 'Label size', 1, 0.6, 2, 0.1),
], { versions: ['1.21.11', '26.3'], defaultKey: 78, holdKey: true });
mod('auto-reconnect', 'Auto Reconnect', 'hud', 'When you lose the connection it joins the same server again after a countdown. Leave the screen to stop it.', [
  num('delay', 'Wait (s)', 5, 2, 60),
  num('attempts', 'Maximum tries', 5, 1, 20),
], v263);
mod('key-sounds', 'Creamy Keys', 'hud', 'Soft keyboard sounds while you press keys in game. Played on your computer only.', [
  num('volume', 'Volume', 0.35, 0, 1, 0.05),
  num('pitchVariation', 'Pitch variation', 0.08, 0, 0.3, 0.01),
  bool('mouse', 'Mouse buttons too', false),
], v263);
mod('halo', 'Halo', 'cosmetics', 'A glowing ring floating above your head, visible in third person.', [
  pick('style', 'Design', 'classic', ['classic', 'double', 'spiked', 'orbit']),
  color('color', 'Color', '#FFFFE9A8'),
  num('size', 'Size', 1, 0.5, 2, 0.05),
  num('height', 'Height', 0.25, 0, 0.8, 0.05),
  bool('bob', 'Gentle bobbing', true),
], v263);
mod('china-hat', 'China Hat', 'cosmetics', 'A wide neon cone hat with rotating spokes and a glowing rim, visible in third person.', [
  color('color', 'Color', AIR),
  color('color2', 'Rim color', AIR2),
  bool('chroma', 'Chroma', false),
  num('size', 'Size', 1, 0.6, 1.6, 0.05),
  num('spokes', 'Spokes', 12, 6, 24),
  num('spin', 'Spin speed', 1, 0, 4, 0.1),
], v263);

// ───────── Visual pack, second wave (26.3) ─────────
mod('hand-animations', 'Hand Animations', 'visuals', 'How far your hand dips when you switch items or after an attack, plus an optional gentle idle sway. Appearance only - the attack cooldown stays the same.', [
  num('equipDip', 'Dip when switching / after attacks', 0.5, 0, 1.5, 0.05),
  bool('idleSway', 'Idle sway', false),
  num('swayAmount', 'Sway amount', 1, 0.2, 3, 0.1),
], v263);
mod('sword-inspect', 'Sword Inspect', 'visuals', 'Press the key to turn your sword in your hand and look at it. Attacking, using an item or switching slots stops it. Knives use their own inspect trick.', [
  pick('style', 'Animation', 'turn', ['turn', 'flip', 'spin']),
  num('seconds', 'Duration (s)', 2.4, 1, 5, 0.1),
], { versions: ['1.21.11', '26.3'], defaultKey: 89, holdKey: true });
mod('low-fire', 'Low Fire', 'visuals', 'Moves the burning overlay down in first person so you can still see while on fire.', [num('amount', 'Lowering', 0.3, 0, 0.6, 0.05)], v263);
mod('fog-control', 'Fog Control', 'visuals', 'Where the distance fog starts and ends, as a share of your render distance. Thick for a misty look, or far for a clear view. Nothing beyond your render distance becomes visible.', [
  num('start', 'Fog start (share of render distance)', 0.85, 0, 1.5, 0.05),
  num('end', 'Fog end (share of render distance)', 1, 0.1, 2, 0.05),
], v263);
mod('biome-ambience', 'Biome Ambience', 'visuals', 'Ambient particles that match the biome you are in: sea spray, swamp and jungle mist, nether embers and spores, basalt ash, end dust, meadow pollen and cherry petals, mountain wind and forest leaves.', [
  bool('ocean', 'Ocean spray', true),
  bool('swamp', 'Swamp mist', true),
  bool('jungle', 'Jungle mist', true),
  bool('nether', 'Nether embers and spores', true),
  bool('basalt', 'Basalt ash', true),
  bool('end', 'End dust', true),
  bool('meadow', 'Meadow pollen and petals', true),
  bool('peaks', 'Mountain wind', true),
  bool('forest', 'Forest leaves', true),
  num('density', 'Density', 1, 0.2, 3, 0.1),
], v263);
mod('constellations', 'Constellations', 'visuals', 'Star patterns joined by faint lines in the night sky. They turn with the sky through the night.', [
  num('count', 'Constellations', 12, 3, 16),
  color('color', 'Star color', '#FFDCE6FF'),
  bool('lines', 'Connecting lines', true),
  bool('twinkle', 'Twinkle', true),
], v263);
mod('money-rain', 'Money Rain', 'cosmetics', 'Bills and coins drift down around you, with a burst of cash when you get a kill. Visible to you only.', [
  bool('rain', 'Money rain', true),
  num('density', 'Density', 1, 0.2, 3, 0.1),
  bool('onKill', 'Cash burst on kill', true),
], v263);
mod('menu-sounds', 'Menu Sounds', 'hud', 'Soft sounds when you open or close the Air Client menu and when you switch a module on or off.', [
  pick('style', 'Sound set', 'glass', ['glass', 'bell', 'click']),
  num('volume', 'Volume', 0.6, 0, 1, 0.05),
], v263);
mod('name-changer', 'Name Changer', 'hud', 'Shows another name instead of yours - on your nametag, in the tab list and in chat - on your screen only. Your account and the name other players see stay the same.', [
  text('name', 'Shown name', 'Player'),
  bool('nametag', 'Nametag', true),
  bool('tab', 'Tab list', true),
  bool('chat', 'Chat', true),
], v263);
mod('skin-changer', 'Skin Changer', 'cosmetics', 'Wear another skin on your screen only: a PNG from config/airclient/skins or the skin of any Minecraft username. Other players still see your real skin.', [
  pick('source', 'Skin from', 'file', ['file', 'username']),
  text('file', 'PNG file name', 'skin.png'),
  text('username', 'Minecraft username', ''),
  pick('model', 'Arms', 'auto', ['auto', 'wide', 'slim']),
], v263);
mod('enchant-glint', 'Enchant Glint', 'visuals', 'Color, speed and strength of the enchantment shimmer on items and armor. Changing the color reloads resources once.', [
  pick('color', 'Color', 'purple', ['vanilla', 'purple', 'red', 'blue', 'green', 'gold', 'white', 'rainbow']),
  num('speed', 'Speed', 0.5, 0, 1, 0.05),
  num('strength', 'Strength', 0.75, 0, 1, 0.05),
], v263);
mod('depth-of-field', 'Depth of Field', 'visuals', 'Blurs what is far in front of or behind the point you focus on, like a camera lens. Works with or without Air Shaders.', [
  pick('focus', 'Focus on', 'crosshair', ['crosshair', 'distance']),
  num('distance', 'Focus distance (blocks)', 12, 1, 200, 1),
  num('range', 'Sharp zone (blocks)', 6, 0, 60, 1),
  num('strength', 'Blur strength', 0.7, 0.1, 1, 0.05),
], v263);
mod('sun-rays', 'Sun Rays', 'visuals', 'Light shafts that stream from the sun past mountains, trees and clouds. Works with or without Air Shaders.', [
  num('strength', 'Strength', 0.6, 0.1, 1.5, 0.05),
  num('length', 'Ray length', 1, 0.3, 2, 0.05),
  bool('moon', 'Moon rays at night', true),
], v263);
mod('pets', 'Pets', 'cosmetics', 'A companion that follows you around and sits down when you stand still. Only you can see it; it cannot be hit and the server never hears of it.', [
  pick('type', 'Pet', 'cat', ['cat', 'wolf', 'fox', 'parrot', 'axolotl', 'frog', 'allay', 'bee', 'rabbit', 'chicken']),
  pick('side', 'Walks on your', 'left', ['left', 'right']),
  bool('sit', 'Sit when you stand still', true),
  text('name', 'Name tag (empty = none)', ''),
], v263);

// ───────── Discord and lyrics (26.3) ─────────
hud('lyrics', 'Lyrics', 'hud', 'Synced lyrics of the song that is playing - Spotify, or any player that shows up in the Windows media controls. In the world mode every new line appears ahead of you, where you walk or look, word by word like a music edit, and stays there as you move on. Song and position come from Windows (no login). The lyrics come from the public lrclib.net database; only artist, title, album and song length are sent there.', [0.5, 0.8], [220, 30], [
  pick('mode', 'Show', 'world', ['world', 'hud', 'both']),
  pick('player', 'Player', 'spotify', ['spotify', 'any']),
  pick('preset', 'Style preset (custom = the settings below)', 'edit', ['edit', 'cinema', 'neon', 'minimal', 'custom']),
  pick('font', 'Font', 'inter', ['minecraft', 'inter', 'exo2', 'montserrat', 'audiowide', 'russoone', 'chakrapetch', 'play', 'titanone', 'sharetechmono', 'quantico', 'rajdhani', 'blackopsone', 'electrolize', 'uniform', 'galactic']),
  pick('effect', 'Text effect', 'outline', ['outline', 'shadow', 'glow', 'plain']),
  bool('karaoke', 'Highlight sung words', true),
  pick('sung', 'Already sung lyrics (fade = fade out, line = gone when the next line appears, words = each word goes when the next one starts)', 'fade', ['fade', 'line', 'words']),
  bool('hideRepeats', 'Do not show lines again that were already sung (repeated chorus)', false),
  pick('worldStyle', 'World: style (air = floating lines, versefall = 3D words around you)', 'air', ['air', 'versefall']),
  pick('vfLayout', 'Versefall: words scattered around the crosshair or in a row', 'scatter', ['scatter', 'row']),
  pick('vfWords', 'Versefall: one word at a time or the whole line', 'word', ['word', 'line']),
  bool('vfUppercase', 'Versefall: capital letters', true),
  bool('vfFollow', 'Versefall: words move along with you', true),
  num('vfSize', 'Versefall: size', 0.17, 0.05, 0.5, 0.01),
  num('vfGlow', 'Versefall: glow', 1, 0, 2, 0.05),
  num('vfOutline', 'Versefall: outline', 0.7, 0, 2, 0.05),
  num('vfBounce', 'Versefall: bounce', 1, 0, 2, 0.05),
  num('vfBlur', 'Versefall: motion blur when words appear', 1, 0, 2, 0.05),
  num('vfDistMin', 'Versefall: nearest distance (blocks)', 4, 2, 16, 1),
  num('vfDistMax', 'Versefall: farthest distance (blocks)', 9, 3, 24, 1),
  bool('vfGlitch', 'Versefall: glitch flicker', false),
  pick('follow', 'World: lines appear where you', 'walk', ['walk', 'look']),
  pick('animation', 'World: animation', 'words', ['words', 'rise', 'pop', 'fade']),
  pick('placement', 'World: placement', 'around', ['around', 'ahead', 'scattered']),
  bool('emphasis', 'World: bigger, coloured shouted words (CAPS or !)', true),
  bool('sparks', 'World: sparks where words appear', true),
  num('distance', 'World: distance (blocks)', 9, 3, 24, 0.5),
  num('height', 'World: height above your eyes (blocks)', 0.6, -2, 4, 0.1),
  num('size', 'World: text size', 2, 0.4, 5, 0.1),
  num('spread', 'World: sideways variety (blocks)', 1.5, 0, 6, 0.25),
  bool('refollow', 'World: line comes back in front when you turn away', true),
  bool('intro', 'World: show the song name before the first line', true),
  bool('worldBackground', 'World: dark plate behind the text', false),
  pick('lines', 'Lines', '3', ['1', '3']),
  pick('align', 'Alignment', 'center', ['center', 'left']),
  bool('title', 'Show artist and title', false),
  bool('hidePaused', 'Hide when paused', true),
  num('width', 'Width', 220, 100, 400, 10),
  num('offset', 'Timing offset (ms)', 0, -3000, 3000, 50),
  color('activeColor', 'Current line color', AIR),
  color('emphasisColor', 'Emphasis color', '#FFFFD166'),
], v263);
mod('discord-presence', 'Discord Presence', 'hud', 'Shows on your Discord profile that you are playing, through the Discord app on this PC (Windows). The server address is only shown if you switch it on.', [
  bool('server', 'Show server address', false),
  bool('dimension', 'Show dimension', true),
  bool('elapsed', 'Show time played', true),
], v263);

// ───────── Versefall visuals (26.3) ─────────
// Ported from "Versefall" (MIT, (c) VerseFall-Development): timing, easing and layout follow the original.
const vf = { versions: ['1.21.11', '26.3'] };
mod('title-drop', 'Title Drop', 'visuals', 'When a new song starts, its title drops onto the screen like a film title card. (From Versefall.)', [
  num('seconds', 'Shown for (s)', 4, 2, 8, 0.5),
  num('size', 'Size', 1, 0.5, 2, 0.05),
  pick('position', 'Position', 'center', ['center', 'top', 'bottom']),
  bool('backdrop', 'Dark band behind the title', true),
  bool('songColor', 'In the colour of the album (needs the Spotify overlay with covers)', true),
], vf);
mod('lyric-pulse', 'Lyric Pulse', 'visuals', 'The screen edges glow softly each time a new lyric line starts (needs the Lyrics module). (From Versefall.)', [
  num('strength', 'Strength', 0.5, 0.1, 1, 0.05),
  num('length', 'Length (ms)', 700, 200, 2000, 50),
  bool('songColor', 'In the colour of the album', true),
], vf);
mod('song-progress', 'Song Progress', 'visuals', 'A thin line in the song\'s colour fills up as the song plays: across the top, the bottom, or over the hotbar. (From Versefall.)', [
  pick('position', 'Position', 'top', ['top', 'bottom', 'hotbar']),
  num('thickness', 'Thickness', 2, 1, 6, 0.5),
  bool('glow', 'Glow', true),
  bool('songColor', 'In the colour of the album', true),
], vf);
mod('album-glow', 'Album Glow', 'visuals', 'A soft glow in the album\'s colour breathes in from the screen edges while a song plays. (From Versefall.)', [
  num('strength', 'Strength', 0.6, 0.1, 1, 0.05),
  bool('pulse', 'Swell on every lyric line', true),
], vf);
mod('music-notes', 'Music Notes', 'visuals', 'Little note chips drift up around you while a song plays, ringed in the song\'s colour. Only you see them. (From Versefall.)', [
  num('amount', 'Notes per second', 2, 0.5, 6, 0.5),
  bool('onLyrics', 'A burst on every lyric line', true),
], vf);
hud('visualizer', 'Visualizer', 'hud', 'Equalizer bars that bounce while a song plays, in the song\'s colour, kicking on every lyric line. (From Versefall.)', [0.01, 0.92], [120, 30], [
  num('bars', 'Bars', 24, 6, 48),
  num('barsWidth', 'Width', 120, 40, 300, 5),
  num('barsHeight', 'Height', 30, 10, 120, 2),
  pick('style', 'Style', 'bars', ['bars', 'mirror']),
  pick('colors', 'Colours', 'song', ['song', 'accent', 'rainbow']),
  bool('peaks', 'Peak dots', true),
], vf);
mod('hit-markers', 'Hit Markers', 'pvp', 'A crisp X flashes on your crosshair when a hit lands, bigger and red for the kill. Only shows what already happened. (From Versefall.)', [
  num('size', 'Size', 5, 3, 12, 0.5),
  num('time', 'Shown for (ms)', 260, 120, 600, 10),
  pick('color', 'Colour', 'white', ['white', 'accent', 'song']),
  bool('kills', 'Red marker and ring on kills', true),
], vf);
mod('kill-streak', 'Kill Streak', 'pvp', 'Each kill drops a pill near the top: KILL, DOUBLE KILL, TRIPLE KILL and up, with who you got. (From Versefall.)', [
  num('size', 'Size', 1, 0.6, 2, 0.05),
  bool('names', 'Show who you got', true),
  bool('playersOnly', 'Players only', false),
], vf);
mod('death-effect', 'Death Effect', 'visuals', 'What you see when you die: Shattered Glass, Flatline, Ascension or Signal Lost, with matching sounds. (From Versefall.)', [
  pick('effect', 'Effect', 'shattered', ['shattered', 'flatline', 'ascension', 'signal', 'random']),
  bool('cracks', 'Glass cracks (Shattered Glass)', true),
  pick('colors', 'Colours', 'white', ['white', 'accent', 'custom']),
  color('color1', 'Custom colour 1', AIR),
  color('color2', 'Custom colour 2', AIR2),
  bool('sounds', 'Sounds', true),
], vf);

mod('kill-effects-plus', 'Kill Effects+', 'visuals', 'Cinematic kill effects: Shatter, Soul Rift, Thunderclap, Black Hole, Disintegrate, Judgement, Soul Spiral, Crystal Burst, Nova Ring or Ascend, with matching sounds. Only cosmetic. (From Versefall.)', [
  pick('effect', 'Effect', 'shatter', ['shatter', 'soul', 'thunder', 'blackhole', 'disintegrate', 'judgement', 'spiral', 'crystal', 'nova', 'ascend', 'random']),
  pick('colors', 'Colours', 'theme', ['theme', 'white', 'custom', 'two']),
  color('color1', 'Custom colour 1', AIR),
  color('color2', 'Custom colour 2', AIR2),
  num('amount', 'Particle amount', 1, 0.2, 2, 0.05),
  bool('flash', 'Screen flash (Thunderclap)', true),
  bool('playersOnly', 'Players only', false),
  bool('sounds', 'Sounds', true),
  num('volume', 'Volume', 1, 0, 1, 0.05),
], vf);
mod('shader-esp', 'Shader ESP', 'visuals', 'Players and mobs you can see get a shader look: gradient, glass, dark or aura fill with a bright edge. Only what is already visible, never through walls. (From Versefall.)', [
  pick('targets', 'Targets', 'players', ['players', 'mobs', 'both']),
  bool('self', 'Also yourself (third person)', false),
  pick('fill', 'Fill', 'gradient', ['normal', 'gradient', 'glass', 'dark', 'aura']),
  num('strength', 'Fill strength', 0.8, 0, 1, 0.05),
  bool('edge', 'Bright edge', true),
  num('edgeStrength', 'Edge strength', 1.2, 0, 3, 0.05),
  pick('colors', 'Colours', 'theme', ['theme', 'custom', 'song']),
  color('color1', 'Custom colour 1', AIR),
  color('color2', 'Custom colour 2', AIR2),
], vf);
mod('shader-hands', 'Shader Hands', 'visuals', 'Your first-person hand gets a shader look: gradient, glass, dark or aura with a bright edge. Held items keep their look. (From Versefall.)', [
  pick('fill', 'Fill', 'aura', ['normal', 'gradient', 'glass', 'dark', 'aura']),
  num('strength', 'Fill strength', 1, 0, 1, 0.05),
  bool('edge', 'Bright edge', true),
  num('edgeStrength', 'Edge strength', 1.4, 0, 3, 0.05),
  pick('colors', 'Colours', 'theme', ['theme', 'custom', 'song']),
  color('color1', 'Custom colour 1', AIR),
  color('color2', 'Custom colour 2', AIR2),
], vf);
mod('afterimages', 'Afterimages', 'visuals', 'Glowing copies of the player model stay behind while you move and fade out. (From Versefall.)', [
  pick('targets', 'Targets', 'self', ['self', 'everyone']),
  num('interval', 'Every (s)', 0.35, 0.05, 1.5, 0.05),
  num('life', 'Fade time (s)', 1, 0.2, 3, 0.05),
  num('opacity', 'Opacity', 0.95, 0.1, 1, 0.05),
  pick('colors', 'Colours', 'theme', ['theme', 'custom', 'song']),
  color('color1', 'Custom colour 1', AIR),
  color('color2', 'Custom colour 2', AIR2),
], vf);
mod('swing-trail', 'Swing Trail', 'visuals', 'A glowing streak follows the tip of your sword or fist through each swing in first person. (From Versefall.)', [
  num('length', 'Trail length (s)', 0.2, 0.05, 0.6, 0.01),
  num('strength', 'Strength', 1, 0.1, 1.5, 0.05),
  num('whiten', 'White core', 0.85, 0, 1, 0.05),
  bool('glow', 'Glow', true),
  pick('colors', 'Colours', 'theme', ['theme', 'custom', 'song']),
  color('color1', 'Custom colour 1', AIR),
  color('color2', 'Custom colour 2', AIR2),
], vf);
mod('aspect-ratio', 'Aspect Ratio', 'visuals', 'Stretched resolution: the world is drawn in another aspect ratio (4:3, 5:4, 16:10 ...) and stretched to the window. The HUD stays sharp. (From Versefall.)', [
  pick('ratio', 'Ratio', '4:3', ['4:3', '5:4', '16:10', '3:2', '1:1', '21:9', 'custom']),
  num('width', 'Custom width', 4, 1, 32, 0.5),
  num('height', 'Custom height', 3, 1, 32, 0.5),
  bool('hand', 'Stretch the hand too', true),
], vf);
mod('glass-hud', 'Glass HUD', 'hud', 'HUD elements with a background sit on frosted glass cards: a light sheen, a bright top edge and a soft shadow. (Style from Versefall.)', [
  num('tint', 'Background colour', 0.35, 0, 1, 0.05),
  num('frost', 'Frost', 0.6, 0, 1, 0.05),
  bool('shadow', 'Shadow', true),
], vf);

mod('headless', 'Headless & Bone Leg', 'cosmetics', 'Go headless and swap a leg for a glowing bone spike. Only a look: your hitbox stays the same. Own design. (Idea from Versefall.)', [
  bool('self', 'On yourself (third person)', true),
  bool('others', 'Preview on other players (only you see it)', false),
  bool('headless', 'Headless', true),
  bool('hideHelmets', 'Also hide helmets, skulls and pumpkins', true),
  bool('bone', 'Bone leg', true),
  pick('leg', 'Leg', 'right', ['right', 'left', 'both']),
  num('length', 'Bone length', 1, 0.6, 1.3, 0.05),
  num('thickness', 'Thickness', 1, 0.6, 1.5, 0.05),
  color('hip', 'Hip colour', '#FF1C1C28'),
  color('tip', 'Tip colour', '#FF6EB6FF'),
  num('glow', 'Tip glow', 0.3, 0, 1, 0.05),
], vf);
mod('head-wear', 'Head Wear', 'cosmetics', 'Something on your head in third person: horns with fire between them, a cone hat, a crown or a halo. Own 3D models. (Idea from Versefall.)', [
  pick('style', 'Style', 'horns', ['horns', 'cone', 'crown', 'halo']),
  bool('self', 'On yourself (third person)', true),
  bool('others', 'Preview on other players (only you see it)', false),
  num('size', 'Size', 1, 0.6, 1.6, 0.05),
  num('opacity', 'Opacity (cone, crown, halo)', 0.85, 0.1, 1, 0.05),
  bool('theme', 'Theme colours', false),
  color('color1', 'Colour (horns, cone tip, halo)', '#FFFF1500'),
  color('color2', 'Second colour (cone brim)', '#FF7A55BC'),
  bool('fireOn', 'Fire between the horns', true),
  color('fire', 'Fire colour', '#FFFF5900'),
  color('fireCore', 'Fire core colour', '#FFFFDD00'),
  num('fireSize', 'Fire size', 1, 0.5, 1.6, 0.05),
  num('fireHeat', 'Fire speed', 1, 0.5, 2, 0.05),
  num('radius', 'Cone brim radius', 0.6, 0.25, 1, 0.05),
  num('height', 'Cone height', 0.3, 0.1, 0.7, 0.05),
  num('offset', 'Cone height above the head', 0.04, 0, 0.5, 0.01),
  bool('outline', 'Cone brim outline', true),
], vf);
mod('coin-pets', 'Coin Pets', 'cosmetics', 'Spinning coins circle you with a sparkle trail. Plain coins with a star, no currency logos. (Idea from Versefall.)', [
  pick('style', 'Coins', 'gold', ['gold', 'silver', 'rose', 'mixed', 'theme']),
  num('count', 'How many', 4, 1, 12, 1),
  num('size', 'Size', 1.3, 0.5, 2.5, 0.05),
  num('radius', 'Distance (blocks)', 1.2, 0.6, 3, 0.05),
  num('speed', 'Orbit speed', 1, 0, 3, 0.05),
  bool('sparkles', 'Sparkle trail', true),
  bool('firstPerson', 'Also in first person', true),
], vf);
mod('comet', 'Comet', 'cosmetics', 'A glowing comet circles above your head and leaves a trail in the air behind it. (From Versefall.)', [
  pick('colors', 'Colour', 'theme', ['theme', 'song', 'white', 'rainbow', 'custom']),
  color('color', 'Custom colour', AIR),
  num('size', 'Size', 1, 0.5, 2, 0.05),
  num('speed', 'Speed', 1, 0.3, 2.5, 0.05),
  bool('firstPerson', 'Also in first person', false),
], vf);
mod('target-marker', 'Target Marker', 'pvp', 'Marks the one you last hit while you can see them: souls circling, a ring sliding up their body or arcs at their feet. Never through walls. (From Versefall.)', [
  pick('style', 'Style', 'souls', ['souls', 'ring', 'halo']),
  pick('colors', 'Colour', 'theme', ['theme', 'song', 'white', 'rainbow', 'custom']),
  color('color', 'Custom colour', AIR),
  num('size', 'Size', 1, 0.5, 2, 0.05),
  num('speed', 'Speed', 1, 0.3, 2.5, 0.05),
], vf);
mod('area-titles', 'Area Titles', 'hud', 'Walking into a new biome fades its name in near the top of the screen, like a game announcing a new area. (From Versefall.)', [
  num('size', 'Size', 1, 0.6, 2, 0.05),
], vf);
mod('item-feed', 'Item Feed', 'hud', 'A pill slides in on the right whenever items land in your inventory, or leave it: the item, how many and its name. (From Versefall.)', [
  num('time', 'Shown for (s)', 3, 1, 8, 0.5),
  num('max', 'At most', 5, 1, 10, 1),
  bool('removed', 'Also items that leave', false),
], vf);
mod('static-hands', 'Static Hands', 'visuals', 'Your hands and held item stay still when you look around, instead of swaying behind the mouse. (From Versefall.)', [], vf);

const categories = [
  { id: 'pvp', name: 'PvP', description: 'Combat information and feedback' },
  { id: 'visuals', name: 'Visuals', description: 'PvP effects and visual tweaks' },
  { id: 'hud', name: 'HUD', description: 'On-screen information' },
  { id: 'performance', name: 'Performance', description: 'Frame rate and diagnostics' },
  { id: 'cosmetics', name: 'Cosmetics', description: 'Personal effects' },
];

const hudCommon = { scale: { min: 0.5, max: 3, default: 1 }, opacity: { min: 0.1, max: 1, default: 1 }, rotation: { min: -180, max: 180, default: 0 } };
fs.writeFileSync(path.join(here, 'modules.json'), JSON.stringify({ format: 1, supportedVersions: ['1.21.11', '26.3'], defaultMenuKey: 344, categories, hudCommon, modules }, null, 1));

// ───────── default profiles ─────────
const on = (...ids) => Object.fromEntries(ids.map((id) => [id, { enabled: true }]));
const profiles = {
  bedwars: { name: 'Bedwars', description: 'Bridging and fights: blocks, CPS, keystrokes, armor.', modules: on('fps', 'ping', 'cps', 'keystrokes', 'block-counter', 'armor-status', 'potion-effects', 'combo-counter', 'target-hud', 'hit-particles', 'kill-effects', 'crosshair', 'hit-color', 'fullbright', 'watermark') },
  practice: { name: 'Practice', description: 'Everything for duels: reach, combo, CPS, target and stats.', modules: on('fps', 'ping', 'cps', 'keystrokes', 'reach-display', 'combo-counter', 'target-hud', 'potion-effects', 'armor-status', 'session-stats', 'hit-particles', 'crit-effects', 'damage-indicators', 'hit-sound', 'crosshair', 'hit-color', 'camera-effects', 'watermark') },
  skywars: { name: 'SkyWars', description: 'Projectiles and loot: trails, counters, armor.', modules: on('fps', 'ping', 'cps', 'keystrokes', 'armor-status', 'potion-effects', 'arrow-counter', 'block-counter', 'target-hud', 'projectile-trails', 'hit-particles', 'kill-effects', 'kill-counter', 'crosshair', 'watermark') },
  uhc: { name: 'UHC', description: 'Long games: coordinates, durability, effects, clock.', modules: on('fps', 'ping', 'coordinates', 'compass', 'clock', 'armor-status', 'potion-effects', 'durability', 'arrow-counter', 'target-hud', 'kill-counter', 'hit-particles', 'fullbright', 'watermark') },
  survival: { name: 'Survival', description: 'Exploring: coordinates, biome, world info, inventory.', modules: on('fps', 'coordinates', 'direction', 'biome', 'world-info', 'clock', 'durability', 'inventory-hud', 'armor-status', 'potion-effects', 'memory', 'watermark') },
  minimal: { name: 'Minimal', description: 'Just the essentials.', modules: on('fps', 'ping', 'cps', 'crosshair') },
  custom: { name: 'Custom', description: 'Your own setup.', modules: on('fps', 'ping', 'cps', 'keystrokes', 'coordinates', 'armor-status', 'potion-effects', 'hit-particles', 'watermark') },
};
fs.mkdirSync(path.join(here, 'profiles'), { recursive: true });
for (const [id, p] of Object.entries(profiles)) fs.writeFileSync(path.join(here, 'profiles', `${id}.json`), JSON.stringify({ format: 1, ...p }, null, 1));

// ───────── cosmetics ─────────
// availability: "free" = usable by everyone; "unavailable" = not obtainable in this build.
const aura = (id, name, description, style, c1, c2) => ({ id, name, description, slot: 'particles', availability: 'free', preview: { style, color1: c1, color2: c2 } });
const cosmetics = [
  aura('aura-breeze', 'Breeze', 'Soft blue wisps drifting around you.', 'orbit', '#FF65CFFF', '#FF8A9FFF'),
  aura('aura-ember', 'Ember', 'Rising sparks in warm colors.', 'rise', '#FFFFD166', '#FFFF5C7A'),
  aura('aura-halo', 'Halo', 'A slow ring above your head.', 'halo', '#FFFFFFFF', '#FF65CFFF'),
  aura('aura-storm', 'Storm', 'Fast streaks circling your body.', 'helix', '#FF8A9FFF', '#FFB4F0FF'),
  aura('aura-hearts', 'Hearts', 'Floating hearts.', 'hearts', '#FFFF5C7A', '#FFFFB3C1'),
  { id: 'kill-nova', name: 'Nova', description: 'Kill effect preset: star nova with rings.', slot: 'kill', availability: 'free', preview: { style: 'nova', color1: '#FF65CFFF', color2: '#FF8A9FFF' }, applies: { module: 'kill-effects', settings: { style: 'nova', color1: '#FF65CFFF', color2: '#FF8A9FFF', shape: 'star' } } },
  { id: 'kill-inferno', name: 'Inferno', description: 'Kill effect preset: fiery burst.', slot: 'kill', availability: 'free', preview: { style: 'burst', color1: '#FFFFD166', color2: '#FFFF5C7A' }, applies: { module: 'kill-effects', settings: { style: 'burst', color1: '#FFFFD166', color2: '#FFFF5C7A', shape: 'spark' } } },
  { id: 'kill-party', name: 'Party', description: 'Kill effect preset: confetti.', slot: 'kill', availability: 'free', preview: { style: 'confetti', color1: '#FF65CFFF', color2: '#FFFFD166' }, applies: { module: 'kill-effects', settings: { style: 'confetti', color1: '#FF65CFFF', color2: '#FFFFD166', shape: 'square' } } },
  ...[
    ['thunder', 'Thunder', 'A lightning bolt strikes the spot.', 'lightning', '#FFB4F0FF', '#FF8A9FFF', 'spark', 'thunder'],
    ['vortex', 'Vortex', 'Particles swirl in and up.', 'vortex', '#FF65CFFF', '#FF5CE6A1', 'circle', 'beacon'],
    ['blackhole', 'Black Hole', 'Everything falls into one point, then bursts.', 'blackhole', '#FFB07CFF', '#FF3A1D6E', 'circle', 'wither'],
    ['firework', 'Firework', 'A rocket climbs and bursts overhead.', 'firework', '#FFFF5C7A', '#FFFFD166', 'star', 'firework'],
    ['shatter', 'Shatter', 'Shards fly apart like breaking glass.', 'shatter', '#FFBFE9FF', '#FF65CFFF', 'square', 'chime'],
    ['galaxy', 'Galaxy', 'A turning disc of stars.', 'galaxy', '#FFFFFFFF', '#FF8A9FFF', 'star', 'chime'],
    ['pillar', 'Pillar', 'A column of light with climbing rings.', 'pillar', '#FFFFD166', '#FFFFFFFF', 'circle', 'beacon'],
    ['soul', 'Soul', 'Slow wisps drifting upwards.', 'soul', '#FF5CE6A1', '#FF65CFFF', 'circle', 'bell'],
  ].map(([id, name, description, style, c1, c2, shape, sound]) => ({ id: 'kill-' + id, name, description: 'Kill effect preset: ' + description, slot: 'kill', availability: 'free', versions: ['1.21.11', '26.3'], preview: { style, color1: c1, color2: c2 }, applies: { module: 'kill-effects', settings: { style, color1: c1, color2: c2, shape, sound } } })),
  ...[['breeze', 'Breeze', 'Dark blue fading into Air blue.'], ['midnight', 'Midnight', 'Night sky with stars.'], ['ember', 'Ember', 'Deep red into gold.'], ['aurora', 'Aurora', 'Purple and green northern lights.'], ['mono', 'Mono', 'Clean white with a black logo.']].map(([id, name, description]) => ({ id: 'cape-' + id, name, description: description + ' Visible to you; other players only see capes they have themselves.', slot: 'cape', availability: 'free', texture: id, preview: { style: 'cape', color1: '#FF65CFFF', color2: '#FF8A9FFF' } })),
  ...[['angel', 'Angel', 'White feathered wings.'], ['zephyr', 'Zephyr', 'Feathers fading into Air blue.'], ['dragon', 'Dragon', 'Dark red membrane wings.'], ['void', 'Void', 'Starry night wings.']].map(([id, name, description]) => ({ id: 'wings-' + id, name, description: description + ' Visible to you only.', slot: 'wings', availability: 'free', versions: ['1.21.11', '26.3'], texture: id, preview: { style: 'wings', color1: '#FF65CFFF', color2: '#FF8A9FFF' } })),
  ...[['wave', 'Wave', 'A friendly wave.'], ['dab', 'Dab', 'The classic.'], ['clap', 'Clap', 'Applause.'], ['salute', 'Salute', 'Hand to the head.'], ['tpose', 'T-Pose', 'Assert dominance.'], ['jacks', 'Jumping Jacks', 'Arms and legs out and in.'], ['dance', 'Dance', 'Arms up, legs moving.'], ['shrug', 'Shrug', 'No idea.'], ['facepalm', 'Facepalm', 'Hand to the face.'], ['point', 'Point', 'Over there.'], ['bow', 'Bow', 'A deep bow.'], ['cheer', 'Cheer', 'Both fists pumping.'], ['floss', 'Floss', 'Arms swing, hips go the other way.'], ['flex', 'Flex', 'Show the muscles.'], ['zombie', 'Zombie', 'Arms out, head tilted.'], ['headbang', 'Headbang', 'Rock on.'], ['guitar', 'Air Guitar', 'Shredding.'], ['think', 'Think', 'Hand on the chin.'], ['robot', 'Robot', 'Stiff, angular moves.'], ['disco', 'Disco', 'Point up, point down.']].map(([id, name, description]) => ({ id: 'emote-' + id, name, description: description + ' Played with the Emotes module key (default B). Visible to you only.', slot: 'emote', availability: 'free', versions: ['1.21.11', '26.3'], preview: { style: 'emote', color1: '#FFFFFFFF', color2: '#FF65CFFF' } })),
];
fs.writeFileSync(path.join(here, 'cosmetics.json'), JSON.stringify({ format: 1, slots: ['particles', 'kill', 'cape', 'wings', 'emote'], cosmetics }, null, 1));

console.log(`modules.json: ${modules.length} modules (${modules.filter((m) => m.hud).length} HUD elements); ${Object.keys(profiles).length} profiles; ${cosmetics.length} cosmetics`);
