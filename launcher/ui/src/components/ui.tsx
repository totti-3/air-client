import React, { ReactNode, useEffect } from 'react';

const P: Record<string, string> = {
  home: 'M3 11l9-8 9 8M5 10v10h5v-6h4v6h5V10',
  play: 'M7 4v16l13-8z',
  box: 'M21 8l-9-5-9 5v8l9 5 9-5V8zM3 8l9 5 9-5M12 13v8',
  modules: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z',
  store: 'M4 9l1-5h14l1 5M4 9v11h16V9M4 9a3 3 0 006 0 3 3 0 006 0 3 3 0 004 0M9 20v-6h6v6',
  puzzle: 'M10 4a2 2 0 114 0v2h4v4h2a2 2 0 110 4h-2v4h-4v-2a2 2 0 10-4 0v2H6v-4H4a2 2 0 110-4h2V6h4V4z',
  image: 'M4 5h16v14H4zM4 15l4-4 4 4 3-3 5 5M9 9.5a1 1 0 100-.01',
  sun: 'M12 4V2M12 22v-2M4 12H2M22 12h-2M6 6L4.6 4.6M19.4 19.4L18 18M6 18l-1.4 1.4M19.4 4.6L18 6M12 8a4 4 0 100 8 4 4 0 000-8z',
  data: 'M4 6c0-1.7 3.6-3 8-3s8 1.3 8 3-3.6 3-8 3-8-1.3-8-3zM4 6v6c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6',
  sparkle: 'M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 16l.7 2.3L22 19l-2.3.7L19 22l-.7-2.3L16 19l2.3-.7z',
  user: 'M12 12a4 4 0 100-8 4 4 0 000 8zM4 21c0-4 3.6-6 8-6s8 2 8 6',
  gear: 'M12 9a3 3 0 100 6 3 3 0 000-6zM19.4 15a1.7 1.7 0 00.3 1.8l.1.1a2 2 0 11-2.8 2.8l-.1-.1a1.7 1.7 0 00-2.9 1.2V21a2 2 0 11-4 0v-.1A1.7 1.7 0 007.2 19l-.1.1a2 2 0 11-2.8-2.8l.1-.1a1.7 1.7 0 00-1.2-2.9H3a2 2 0 110-4h.1A1.7 1.7 0 005 7.200l-.1-.1a2 2 0 112.8-2.8l.1.1a1.7 1.7 0 002.9-1.200V3a2 2 0 114 0v.1a1.7 1.7 0 002.9 1.200l.1-.1a2 2 0 112.8 2.8l-.1.1a1.7 1.7 0 001.200 2.900H21a2 2 0 110 4h-.1a1.700 1.700 0 00-1.500 1z',
  search: 'M11 4a7 7 0 100 14 7 7 0 000-14zM21 21l-5-5',
  plus: 'M12 5v14M5 12h14',
  x: 'M6 6l12 12M18 6L6 18',
  min: 'M5 12h14',
  max: 'M5 5h14v14H5z',
  download: 'M12 3v12M7 10l5 5 5-5M4 20h16',
  folder: 'M3 6h6l2 2h10v11H3z',
  trash: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13',
  copy: 'M9 9h11v11H9zM5 15V4h11',
  edit: 'M4 20h4L19 9l-4-4L4 16v4zM13 7l4 4',
  refresh: 'M4 12a8 8 0 0114-5.300L20 8M20 4v4h-4M20 12a8 8 0 01-14 5.300L4 16M4 20v-4h4',
  check: 'M5 12l5 5 9-10',
  star: 'M12 3l2.800 5.800 6.200.900-4.500 4.400 1.100 6.300L12 17.400 6.400 20.400l1.100-6.300L3 9.700l6.200-.900z',
  warn: 'M12 3l10 18H2zM12 10v5M12 18v.01',
  pause: 'M8 5v14M16 5v14',
  stop: 'M6 6h12v12H6z',
  ext: 'M14 4h6v6M20 4l-9 9M18 14v6H4V6h6',
  cloud: 'M7 18a4 4 0 01-.700-7.900A6 6 0 0118 9a4.500 4.500 0 01.500 9z',
  wrench: 'M14 6a4 4 0 005 5l-9 9a2.100 2.100 0 01-3-3l9-9a4 4 0 01-2-2z',
  back: 'M15 5l-7 7 7 7',
  key: 'M14 10a4 4 0 10-3.500 4L12 15.500V18h2.500v2H17v-2.500l-2.700-2.700A4 4 0 0014 10zM9 9.500v.01',
  chevron: 'M9 6l6 6-6 6',
  layers: 'M12 3l9 5-9 5-9-5zM3 13l9 5 9-5M3 17l9 5 9-5',
};

export function Icon({ name, size = 17, fill }: { name: string; size?: number; fill?: boolean }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill={fill ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
      <path d={P[name] || P.box} />
    </svg>
  );
}

/** The Air Client mark: three airflow strokes. */
export function Logo({ size = 30 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" fill="none">
      <defs>
        <linearGradient id="air-g" x1="4" y1="8" x2="44" y2="40" gradientUnits="userSpaceOnUse">
          <stop stopColor="#65CFFF" />
          <stop offset="1" stopColor="#8A9FFF" />
        </linearGradient>
      </defs>
      <g stroke="url(#air-g)" strokeWidth="4.600" strokeLinecap="round">
        <path d="M5 15h22c5.500 0 8-3 8-6.200 0-3-2.300-5.300-5.300-5.300-2.600 0-4.700 1.800-5.200 4.200" />
        <path d="M5 24.500h31c4.400 0 7 2.700 7 6 0 3.200-2.500 5.700-5.600 5.700-2.700 0-4.900-1.800-5.500-4.300" />
        <path d="M5 34h15c3.600 0 5.800 2.300 5.800 5 0 2.600-2 4.600-4.600 4.600-2.100 0-3.900-1.400-4.400-3.300" />
      </g>
    </svg>
  );
}

export function Toggle({ on, onChange, disabled }: { on: boolean; onChange: (v: boolean) => void; disabled?: boolean }) {
  return (
    <button
      className={`toggle ${on ? 'on' : ''}`}
      disabled={disabled}
      role="switch"
      aria-checked={on}
      onClick={(e) => {
        e.stopPropagation();
        onChange(!on);
      }}
    />
  );
}

export function Modal({ title, onClose, children, footer, wide }: { title: ReactNode; onClose: () => void; children: ReactNode; footer?: ReactNode; wide?: boolean }) {
  useEffect(() => {
    const h = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', h);
    return () => window.removeEventListener('keydown', h);
  }, [onClose]);
  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className={`modal ${wide ? 'wide' : ''}`}>
        <div className="modal-head">
          <h2>{title}</h2>
          <button className="btn ghost icon" onClick={onClose} aria-label="Close">
            <Icon name="x" />
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {footer && <div className="modal-foot">{footer}</div>}
      </div>
    </div>
  );
}

export function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {hint && <span className="small muted">{hint}</span>}
    </label>
  );
}

export function Spinner({ text }: { text?: string }) {
  return (
    <div className="row muted" style={{ padding: 24, justifyContent: 'center' }}>
      <div className="spin" />
      {text}
    </div>
  );
}

export function Tabs<T extends string>({ value, onChange, items }: { value: T; onChange: (v: T) => void; items: Array<[T, string]> }) {
  return (
    <div className="tabs">
      {items.map(([id, label]) => (
        <button key={id} className={value === id ? 'active' : ''} onClick={() => onChange(id)}>
          {label}
        </button>
      ))}
    </div>
  );
}

export function Confirm({ title, text, action, danger, onConfirm, onClose }: { title: string; text: ReactNode; action: string; danger?: boolean; onConfirm: () => void; onClose: () => void }) {
  return (
    <Modal
      title={title}
      onClose={onClose}
      footer={
        <>
          <button className="btn" onClick={onClose}>
            Cancel
          </button>
          <button
            className={`btn ${danger ? 'danger' : 'primary'}`}
            onClick={() => {
              onConfirm();
              onClose();
            }}
          >
            {action}
          </button>
        </>
      }
    >
      <div>{text}</div>
    </Modal>
  );
}

/** #AARRGGBB <-> css helpers for the module color settings. */
export function argbToCss(v: string): string {
  const h = v.replace('#', '');
  if (h.length !== 8) return v;
  const a = parseInt(h.slice(0, 2), 16) / 255;
  return `rgba(${parseInt(h.slice(2, 4), 16)}, ${parseInt(h.slice(4, 6), 16)}, ${parseInt(h.slice(6, 8), 16)}, ${a.toFixed(3)})`;
}

export function ColorInput({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  const h = value.replace('#', '').padStart(8, 'F');
  const alpha = parseInt(h.slice(0, 2), 16);
  const rgb = `#${h.slice(2)}`;
  const set = (nextRgb: string, nextAlpha: number) => onChange(`#${nextAlpha.toString(16).padStart(2, '0')}${nextRgb.replace('#', '')}`.toUpperCase());
  return (
    <div className="row" style={{ gap: 8 }}>
      <input type="color" value={rgb} onChange={(e) => set(e.target.value, alpha)} />
      <input type="range" min={8} max={255} value={alpha} style={{ width: 70 }} title="Opacity" onChange={(e) => set(rgb, Number(e.target.value))} />
      <span className="small muted" style={{ width: 70, fontFamily: 'Consolas, monospace' }}>
        {value.toUpperCase()}
      </span>
    </div>
  );
}
