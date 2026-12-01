// Screenshots in public/shots, all taken in game by the Air Client self-test (Minecraft 26.3), cropped and compressed.
const base = import.meta.env.BASE_URL + 'shots/';
export const shot = (name) => `${base}${name}.jpg`;

export const kills = [
  ['kill-blackhole', 'Black Hole'],
  ['kill-judgement', 'Judgement'],
  ['kill-crystal', 'Crystal'],
  ['kill-thunder', 'Thunder'],
  ['kill-soul', 'Soul'],
  ['kill-nova', 'Nova'],
  ['kill-shatter', 'Shatter'],
  ['kill-spiral', 'Spiral'],
  ['kill-ascend', 'Ascend'],
];
