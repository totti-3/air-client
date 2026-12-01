import { useEffect, useMemo, useRef, useState } from 'react';
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { useGSAP } from '@gsap/react';
import Lenis from 'lenis';
import 'lenis/dist/lenis.css';

import SplitText from './rb/SplitText.jsx';
import ScrollReveal from './rb/ScrollReveal.jsx';
import LogoLoop from './rb/LogoLoop.jsx';
import Magnet from './rb/Magnet.jsx';
import Noise from './rb/Noise.jsx';
import SpotlightCard from './rb/SpotlightCard.jsx';
import Shuffle from './rb/Shuffle.jsx';

import modules from './data/modules.json';
import { kills, shot } from './data/shots.js';
import { config } from './config.js';

gsap.registerPlugin(ScrollTrigger, useGSAP);

const reduced = typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

const CATS = [
  { id: 'visuals', label: 'Visuals', color: '#65cfff' },
  { id: 'hud', label: 'HUD', color: '#8a9fff' },
  { id: 'pvp', label: 'PvP', color: '#ff7a59' },
  { id: 'cosmetics', label: 'Cosmetics', color: '#f2c94c' },
  { id: 'performance', label: 'Performance', color: '#7ee0a1' },
];

/* ───────────────────────── smooth scroll ───────────────────────── */
function useLenis() {
  useEffect(() => {
    if (reduced) return;
    const lenis = new Lenis({ lerp: 0.1, anchors: { offset: -64 } });
    lenis.on('scroll', ScrollTrigger.update);
    const tick = (t) => lenis.raf(t * 1000);
    gsap.ticker.add(tick);
    gsap.ticker.lagSmoothing(0);
    window.__lenis = lenis;
    return () => {
      gsap.ticker.remove(tick);
      lenis.destroy();
    };
  }, []);
}

/* ───────────────────────── bits ───────────────────────── */
function Logo({ size = 28 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" fill="none" aria-hidden="true">
      <defs>
        <linearGradient id="air-g" x1="4" y1="8" x2="44" y2="40" gradientUnits="userSpaceOnUse">
          <stop stopColor="#65CFFF" />
          <stop offset="1" stopColor="#8A9FFF" />
        </linearGradient>
      </defs>
      <g stroke="url(#air-g)" strokeWidth="4.6" strokeLinecap="round">
        <path d="M5 15h22c5.5 0 8-3 8-6.2 0-3-2.3-5.3-5.3-5.3-2.6 0-4.7 1.8-5.2 4.2" />
        <path d="M5 24.5h31c4.4 0 7 2.7 7 6 0 3.2-2.5 5.7-5.6 5.7-2.7 0-4.9-1.8-5.5-4.3" />
        <path d="M5 34h15c3.6 0 5.8 2.3 5.8 5 0 2.6-2 4.6-4.6 4.6-2.1 0-3.9-1.4-4.4-3.3" />
      </g>
    </svg>
  );
}

const Arrow = () => (
  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
    <path d="M12 4v13M6 11l6 6 6-6M5 21h14" />
  </svg>
);

function Figure({ name, caption, className = '', eager = false }) {
  return (
    <figure className={`fig ${className}`}>
      <img src={shot(name)} alt={caption} loading={eager ? 'eager' : 'lazy'} decoding="async" />
      <figcaption>
        <span>{caption}</span>
      </figcaption>
    </figure>
  );
}

function DownloadButton({ big = false }) {
  const href = config.downloadUrl || '#download';
  return (
    <Magnet padding={big ? 120 : 60} magnetStrength={big ? 4 : 6}>
      <a className={`btn btn-primary ${big ? 'btn-big' : ''}`} href={href}>
        <Arrow />
        <span>Download for Windows</span>
      </a>
    </Magnet>
  );
}

/* ───────────────────────── sections ───────────────────────── */
function Nav() {
  const [solid, setSolid] = useState(false);
  useEffect(() => {
    const on = () => setSolid(window.scrollY > 40);
    on();
    window.addEventListener('scroll', on, { passive: true });
    return () => window.removeEventListener('scroll', on);
  }, []);
  return (
    <header className={`nav ${solid ? 'nav-solid' : ''}`}>
      <a className="nav-brand" href="#top" aria-label="Air Client, back to top">
        <Logo size={26} />
        <Shuffle text="AIR CLIENT" tag="span" className="nav-word" textAlign="left" shuffleDirection="up" duration={0.3} triggerOnHover rootMargin="0px" />
      </a>
      <nav className="nav-links" aria-label="Sections">
        <a href="#effects">Effects</a>
        <a href="#modules">Modules</a>
        <a href="#launcher">Launcher</a>
        <a href="#faq">FAQ</a>
      </nav>
      <a className="nav-cta" href={config.downloadUrl || '#download'}>
        Download <span className="mono">v{config.version}</span>
      </a>
    </header>
  );
}

function Hero() {
  const root = useRef(null);
  useGSAP(
    () => {
      if (reduced) return;
      gsap.from('.hero-meta > *', { y: 18, opacity: 0, duration: 0.9, ease: 'power3.out', stagger: 0.08, delay: 0.55 });
      gsap.fromTo(
        '.hero-shot',
        { clipPath: 'inset(6% 9% 0% 9% round 22px)' },
        {
          clipPath: 'inset(0% 0% 0% 0% round 0px)',
          ease: 'none',
          scrollTrigger: { trigger: '.hero-shot', start: 'top 85%', end: 'top 10%', scrub: true },
        }
      );
      gsap.fromTo('.hero-shot img', { scale: 1.18 }, { scale: 1, ease: 'none', scrollTrigger: { trigger: '.hero-shot', start: 'top bottom', end: 'bottom top', scrub: true } });
    },
    { scope: root }
  );
  return (
    <section className="hero" id="top" ref={root}>
      <div className="hero-grid" aria-hidden="true" />
      <div className="wrap">
        <p className="eyebrow mono">
          <span className="dot" /> Minecraft launcher + Fabric mod · v{config.version}
        </p>
        <h1 className="hero-title">
          <SplitText text="Play" tag="span" className="ht-line" splitType="chars" delay={40} duration={1.1} effect="rise" mask textAlign="left" trigger="load" />
          <SplitText text="freely." tag="span" className="ht-line ht-accent" splitType="chars" delay={40} duration={1.1} effect="rise" mask textAlign="left" trigger="load" />
        </h1>
        <div className="hero-meta">
          <p className="hero-lede">
            136 modules for kill effects, skies, cosmetics and a HUD you lay out yourself. Every one of them changes what you <em>see</em>. None of them changes how you play.
          </p>
          <div className="hero-actions">
            <DownloadButton />
            {config.discordUrl && (
              <a className="btn btn-ghost" href={config.discordUrl}>
                Join the Discord
              </a>
            )}
          </div>
          <dl className="hero-specs mono">
            <div>
              <dt>Modules</dt>
              <dd>136</dd>
            </div>
            <div>
              <dt>Versions</dt>
              <dd>26.3 · 1.21.11</dd>
            </div>
            <div>
              <dt>Unfair advantages</dt>
              <dd>0</dd>
            </div>
          </dl>
        </div>
      </div>
      <Figure name="hero" caption="Fig. 01: Head Wear, wings and the Ember look, 26.3" className="hero-shot" eager />
    </section>
  );
}

function Ticker() {
  const items = useMemo(
    () =>
      modules.map((m) => ({
        node: (
          <span className="tick">
            <i style={{ background: CATS.find((c) => c.id === m.category)?.color }} />
            {m.name}
          </span>
        ),
        title: m.name,
      })),
    []
  );
  return (
    <div className="ticker" aria-label="All module names">
      <LogoLoop logos={items} speed={38} gap={40} logoHeight={22} fadeOut pauseOnHover hoverSpeed={8} ariaLabel="Air Client modules" draggable intro={false} />
    </div>
  );
}

function Principle() {
  return (
    <section className="principle wrap">
      <p className="label mono">[ The rule ]</p>
      <ScrollReveal baseOpacity={0.12} enableBlur blurStrength={6} baseRotation={2} containerClassName="principle-text" splitBy="words" highlightColor="#65cfff">
        Everything on screen, nothing in your favour. Reach Display shows your reach and never changes it. Hitboxes only draw what you can already see. Shader ESP stops at walls. If a module could win a fight for you, it is not in Air Client.
      </ScrollReveal>
    </section>
  );
}

function KillGallery() {
  const root = useRef(null);
  const track = useRef(null);
  const [index, setIndex] = useState(0);
  useGSAP(
    () => {
      const mm = gsap.matchMedia();
      mm.add('(min-width: 900px) and (prefers-reduced-motion: no-preference)', () => {
        const dist = () => track.current.scrollWidth - window.innerWidth;
        gsap.to(track.current, {
          x: () => -dist(),
          ease: 'none',
          scrollTrigger: {
            trigger: root.current,
            pin: true,
            scrub: 0.6,
            start: 'top top',
            end: () => '+=' + dist(),
            invalidateOnRefresh: true,
            onUpdate: (s) => setIndex(Math.min(kills.length - 1, Math.round(s.progress * (kills.length - 1)))),
          },
        });
      });
      return () => mm.revert();
    },
    { scope: root }
  );
  return (
    <section className="kills" id="effects" ref={root}>
      <div className="kills-head wrap">
        <div>
          <p className="label mono">[ 01 ] Kill effects</p>
          <h2 className="h2">
            Sixteen ways
            <br />
            to end a fight.
          </h2>
        </div>
        <p className="kills-count mono" aria-hidden="true">
          <span className="kc-now">{String(index + 1).padStart(2, '0')}</span>
          <span className="kc-of">/ {String(kills.length).padStart(2, '0')}</span>
          <span className="kc-name">{kills[index][1]}</span>
        </p>
      </div>
      <div className="kills-track" ref={track}>
        {kills.map(([file, name], i) => (
          <figure className="kill" key={file}>
            <img src={shot(file)} alt={`Kill effect ${name}`} loading="lazy" decoding="async" />
            <figcaption className="mono">
              <span>{String(i + 1).padStart(2, '0')}</span> {name}
            </figcaption>
          </figure>
        ))}
        <div className="kill kill-end">
          <p>
            Plus Galaxy, Vortex, Pillar, Lightning, Firework, Disintegrate and Bench. Then a death screen in four styles, kill streak call-outs and hit markers.
          </p>
        </div>
      </div>
    </section>
  );
}

const CHAPTERS = [
  {
    n: '02',
    id: 'sky',
    title: 'The sky is a setting.',
    body: 'Northern lights, a black hole on the horizon, falling stars, storms. Fog, sun rays and depth of field are sliders, not resource packs. The sky changes, the world stays vanilla.',
    mods: ['Custom Sky', 'Atmosphere', 'Shooting Stars', 'Storm', 'Sun Rays', 'Depth of Field', 'Fog Control', 'Constellations'],
    shots: [
      ['sky-northern', 'Fig. 02: Custom Sky, Northern'],
    ],
  },
  {
    n: '03',
    id: 'you',
    title: 'Wear something.',
    body: 'Wings, capes, halos, horns, a crown. Glass Player turns players into reflective glass, Afterimages leave glowing copies behind you, and Headless & Bone Leg is exactly what it sounds like. A pet follows you around that only you can see.',
    mods: ['Wings', 'Capes', 'Halo', 'Head Wear', 'Glass Player', 'Afterimages', 'Pets', 'Emotes'],
    shots: [
      ['afterimages', 'Fig. 03: Afterimages and Shader ESP'],
      ['crown', 'Fig. 04: Head Wear, crown, with wings'],
    ],
  },
  {
    n: '04',
    id: 'hands',
    title: 'Something in your hands.',
    body: 'Knives replace the first-person sword with a butterfly, a karambit or a bayonet, each with its own inspect, flick and hit animations. Viewmodel moves your hands, Low Fire and Low Shield get things out of your face.',
    mods: ['Knives', 'Hand Animations', 'Sword Inspect', 'Viewmodel', 'Swing Trail', 'Low Fire', 'Low Shield', 'Small Sword'],
    shots: [
      ['knife-open', 'Fig. 05: Knives, butterfly in first person'],
    ],
  },
  {
    n: '05',
    id: 'hud',
    title: 'Your HUD, your layout.',
    body: 'Thirty-three HUD modules: CPS, keystrokes, armor, potions, combo, target, coordinates, Spotify. Drag them where you want, snap them to each other, save a layout per game mode. Bedwars, Skywars, UHC and Practice presets are included.',
    mods: ['HUD Editor', 'Keystrokes', 'CPS Counter', 'Target HUD', 'Armor Status', 'Spotify Overlay', 'Waypoints', 'Profiles'],
    shots: [
      ['menu', 'Fig. 06: The in-game menu (Right Shift)'],
      ['menu-settings', 'Fig. 07: Every module has its own settings'],
    ],
  },
];

function Chapter({ c }) {
  const root = useRef(null);
  useGSAP(
    () => {
      if (reduced) return;
      gsap.utils.toArray('.fig', root.current).forEach((el) => {
        gsap.fromTo(el, { y: 80, opacity: 0.2 }, { y: 0, opacity: 1, ease: 'power2.out', scrollTrigger: { trigger: el, start: 'top 95%', end: 'top 55%', scrub: true } });
      });
    },
    { scope: root }
  );
  return (
    <section className="chapter wrap" id={c.id} ref={root}>
      <div className="chapter-text">
        <p className="label mono">[ {c.n} ]</p>
        <h2 className="h2">{c.title}</h2>
        <p className="body">{c.body}</p>
        <ul className="chips mono">
          {c.mods.map((m) => (
            <li key={m}>{m}</li>
          ))}
        </ul>
      </div>
      <div className="chapter-shots">
        {c.shots.map(([f, cap]) => (
          <Figure key={f} name={f} caption={cap} />
        ))}
      </div>
    </section>
  );
}

function Modules() {
  const [q, setQ] = useState('');
  const [cat, setCat] = useState('all');
  const [all, setAll] = useState(false);
  const counts = useMemo(() => Object.fromEntries(CATS.map((c) => [c.id, modules.filter((m) => m.category === c.id).length])), []);
  const list = useMemo(() => {
    const s = q.trim().toLowerCase();
    return modules.filter((m) => (cat === 'all' || m.category === cat) && (!s || m.name.toLowerCase().includes(s) || m.description.toLowerCase().includes(s)));
  }, [q, cat]);
  const root = useRef(null);
  // the list changes the page height: pinned sections further down must re-measure
  useEffect(() => {
    const id = requestAnimationFrame(() => ScrollTrigger.refresh());
    return () => cancelAnimationFrame(id);
  }, [list.length, all]);
  useGSAP(
    () => {
      if (reduced) return;
      gsap.from('.bar > span', {
        scaleX: 0,
        transformOrigin: 'left center',
        ease: 'power3.out',
        duration: 1.2,
        stagger: 0.08,
        scrollTrigger: { trigger: '.bar', start: 'top 85%' },
      });
    },
    { scope: root }
  );
  return (
    <section className="modules wrap" id="modules" ref={root}>
      <div className="modules-head">
        <div>
          <p className="label mono">[ 06 ] All of it</p>
          <h2 className="h2">136 modules. Here is every one.</h2>
        </div>
        <p className="body">No "and much more". This list is generated from the same catalogue the launcher and the mod read.</p>
      </div>
      <div className="bar" role="img" aria-label={CATS.map((c) => `${c.label} ${counts[c.id]}`).join(', ')}>
        {CATS.map((c) => (
          <span key={c.id} style={{ flexGrow: counts[c.id], background: c.color }} />
        ))}
      </div>
      <div className="filters">
        <button className={`filter ${cat === 'all' ? 'on' : ''}`} onClick={() => setCat('all')}>
          All <b className="mono">{modules.length}</b>
        </button>
        {CATS.map((c) => (
          <button key={c.id} className={`filter ${cat === c.id ? 'on' : ''}`} onClick={() => setCat(c.id)}>
            <i style={{ background: c.color }} />
            {c.label} <b className="mono">{counts[c.id]}</b>
          </button>
        ))}
        <label className="search">
          <span className="sr-only">Search modules</span>
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search modules…" spellCheck="false" />
        </label>
      </div>
      <ul className="mod-grid">
        {(all || q || cat !== 'all' ? list : list.slice(0, 24)).map((m) => (
          <li key={m.id}>
            <SpotlightCard className="mod" spotlightColor="rgba(101, 207, 255, 0.16)" spotlightSize={220} borderGlow={0.4}>
              <p className="mod-cat mono">
                <i style={{ background: CATS.find((c) => c.id === m.category)?.color }} />
                {CATS.find((c) => c.id === m.category)?.label}
              </p>
              <h3>{m.name}</h3>
              <p>{m.description}</p>
            </SpotlightCard>
          </li>
        ))}
        {list.length === 0 && <li className="empty mono">Nothing matches "{q}".</li>}
      </ul>
      {!all && !q && cat === 'all' && (
        <button className="more mono" onClick={() => setAll(true)}>
          Show all {modules.length} modules
        </button>
      )}
    </section>
  );
}

function Launcher() {
  return (
    <section className="launcher wrap" id="launcher">
      <div className="launcher-text">
        <p className="label mono">[ 07 ] The launcher</p>
        <h2 className="h2">One window for every installation.</h2>
        <ul className="facts">
          <li>
            <b>Vanilla, Fabric, Forge, NeoForge, Quilt.</b> Any version Mojang and the loader publish. The Air Client mod only on the versions it is built for.
          </li>
          <li>
            <b>Modrinth built in.</b> Search and install mods, resource packs, shaders and datapacks into an installation.
          </li>
          <li>
            <b>Modules outside the game.</b> Toggle modules, edit the HUD and switch profiles from the launcher; a running game picks the change up within a second.
          </li>
          <li>
            <b>Official Microsoft sign-in.</b> You sign in on Microsoft&apos;s own page. Tokens stay on your computer.
          </li>
        </ul>
      </div>
      <Figure name="launcher" caption="Fig. 08: Launcher, Modules page" className="launcher-shot" />
    </section>
  );
}

function Download() {
  return (
    <section className="download" id="download">
      <div className="wrap download-inner">
        <p className="label mono">[ Get it ]</p>
        <h2 className="download-title">
          Ready when
          <br />
          you are.
        </h2>
        <DownloadButton big />
        <ul className="files mono">
          {config.files.map((f) => (
            <li key={f.name}>
              {f.url ? <a href={f.url}>{f.name}</a> : <span>{f.name}</span>}
              <span className="dim">{f.note}</span>
              <span className="dim">{f.size}</span>
            </li>
          ))}
        </ul>
        <table className="versions mono">
          <caption className="sr-only">Supported Minecraft versions</caption>
          <tbody>
            {config.versions.map((v) => (
              <tr key={v.id}>
                <th scope="row">{v.id}</th>
                <td>{v.status}</td>
                <td className="dim">{v.note}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <p className="dim small">Windows 10 or 11, 64-bit. Minecraft: Java Edition account required.</p>
      </div>
    </section>
  );
}

const FAQ = [
  ['Will this get me banned?', 'Air Client adds nothing that plays for you: no reach, no aim, nothing drawn through walls, no auto-anything. Servers still set their own rules, so if a server lists allowed clients, check it first.'],
  ['Which Minecraft versions?', 'The Air Client mod runs on 26.3 and 1.21.11 with all 136 modules. The launcher itself installs and starts any version and loader.'],
  ['Do I need Fabric installed?', 'No. The launcher sets up Fabric and the Air Client mod for you when you create an Air Client installation.'],
  ['Mac or Linux?', 'Not yet. The launcher is built and tested on Windows only.'],
  ['Where do my settings live?', 'On your computer, in profiles you can export and import. Modules and HUD layout are stored per profile.'],
];

function Faq() {
  return (
    <section className="faq wrap" id="faq">
      <p className="label mono">[ 08 ] Questions</p>
      <div className="faq-list">
        {FAQ.map(([q, a]) => (
          <details key={q}>
            <summary>
              {q}
              <span aria-hidden="true" className="plus" />
            </summary>
            <p>{a}</p>
          </details>
        ))}
      </div>
    </section>
  );
}

function Footer() {
  return (
    <footer className="footer wrap">
      <div className="footer-row">
        <a className="nav-brand" href="#top">
          <Logo size={22} />
          <span className="nav-word">AIR CLIENT</span>
        </a>
        <nav className="footer-links mono" aria-label="Links">
          {config.discordUrl && <a href={config.discordUrl}>Discord</a>}
          {config.sourceUrl && <a href={config.sourceUrl}>Source</a>}
          <a href="#top">Back to top ↑</a>
        </nav>
      </div>
      <p className="legal">
        NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT. Minecraft is a trademark of Mojang AB. Screenshots show Air Client running in Minecraft and the Air Client launcher.
      </p>
    </footer>
  );
}

export default function App() {
  useLenis();
  useEffect(() => {
    // images change the page height as they load; keep pinned sections in step
    const t = setTimeout(() => ScrollTrigger.refresh(), 600);
    window.addEventListener('load', ScrollTrigger.refresh);
    return () => {
      clearTimeout(t);
      window.removeEventListener('load', ScrollTrigger.refresh);
    };
  }, []);
  return (
    <>
      <Noise fixed opacity={0.06} fps={12} blendMode="overlay" zIndex={60} />
      <Nav />
      <main>
        <Hero />
        <Ticker />
        <Principle />
        <KillGallery />
        {CHAPTERS.map((c) => (
          <Chapter key={c.id} c={c} />
        ))}
        <Modules />
        <Launcher />
        <Download />
        <Faq />
      </main>
      <Footer />
    </>
  );
}
