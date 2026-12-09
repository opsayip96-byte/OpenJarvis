import type { CSSProperties } from 'react';

/**
 * Native-feeling JARVIS Arc Core, ported from the earlier standalone Android
 * ReactorView into the OpenJarvis chat surface. Pure SVG/CSS, no assets/network.
 */
export function ArcReactor({ compact = false }: { compact?: boolean }) {
  return (
    <div
      className={`jarvis-arc-reactor ${compact ? 'jarvis-arc-reactor-compact' : ''}`}
      role="img"
      aria-label="JARVIS Arc Reactor online"
    >
      <style>{`
        .jarvis-arc-reactor{position:relative;width:218px;height:218px;display:grid;place-items:center;isolation:isolate;filter:drop-shadow(0 0 18px rgba(40,190,255,.16))}
        .jarvis-arc-reactor:before{content:"";position:absolute;inset:18%;border-radius:50%;background:radial-gradient(circle,rgba(55,205,255,.24),rgba(15,105,180,.08) 48%,transparent 72%);animation:arc-breathe 3.2s ease-in-out infinite}
        .jarvis-arc-reactor svg{width:100%;height:100%;overflow:visible}
        .arc-ring{fill:none;stroke:#39cfff;stroke-width:1.5;opacity:.7}
        .arc-tick{stroke:#79e5ff;stroke-width:1.5;stroke-linecap:round;opacity:.72}
        .arc-segments{fill:none;stroke:#36caff;stroke-width:5;stroke-linecap:round;stroke-dasharray:18 11;animation:arc-spin 22s linear infinite;filter:drop-shadow(0 0 4px #20bfff)}
        .arc-inner{fill:none;stroke:#9cefff;stroke-width:3;stroke-dasharray:9 7;animation:arc-reverse 13s linear infinite}
        .arc-core{fill:url(#jarvis-core-gradient);filter:drop-shadow(0 0 10px #43d9ff)}
        .arc-cross{stroke:#6edfff;stroke-width:.7;opacity:.3}
        .arc-node{fill:#d9fbff;filter:drop-shadow(0 0 4px #35cfff)}
        .jarvis-arc-reactor-compact{width:72px;height:72px}
        @keyframes arc-spin{to{transform:rotate(360deg);transform-origin:110px 110px}}
        @keyframes arc-reverse{to{transform:rotate(-360deg);transform-origin:110px 110px}}
        @keyframes arc-breathe{0%,100%{transform:scale(.92);opacity:.65}50%{transform:scale(1.08);opacity:1}}
        @media(prefers-reduced-motion:reduce){.arc-segments,.arc-inner,.jarvis-arc-reactor:before{animation:none}}
      `}</style>
      <svg viewBox="0 0 220 220" aria-hidden="true">
        <defs>
          <radialGradient id="jarvis-core-gradient">
            <stop offset="0" stopColor="#f1fdff"/>
            <stop offset=".34" stopColor="#a5efff"/>
            <stop offset=".72" stopColor="#28bfff"/>
            <stop offset="1" stopColor="#0876bb" stopOpacity=".25"/>
          </radialGradient>
        </defs>
        <circle className="arc-cross" cx="110" cy="110" r="101"/>
        <path className="arc-cross" d="M8 110H212M110 8V212"/>
        <circle className="arc-ring" cx="110" cy="110" r="99"/>
        <circle className="arc-ring" cx="110" cy="110" r="91" strokeDasharray="2 5"/>
        <circle className="arc-segments" cx="110" cy="110" r="82"/>
        <circle className="arc-ring" cx="110" cy="110" r="69" opacity=".5"/>
        <circle className="arc-inner" cx="110" cy="110" r="59"/>
        <circle className="arc-ring" cx="110" cy="110" r="47"/>
        {Array.from({ length: 48 }, (_, i) => {
          const a = (i * Math.PI) / 24;
          const major = i % 4 === 0;
          const r1 = major ? 91 : 95;
          const r2 = 100;
          return <line key={i} className="arc-tick" x1={110 + Math.cos(a) * r1} y1={110 + Math.sin(a) * r1} x2={110 + Math.cos(a) * r2} y2={110 + Math.sin(a) * r2}/>;
        })}
        <circle className="arc-core" cx="110" cy="110" r="31"/>
        <circle cx="110" cy="110" r="19" fill="#e4fbff" opacity=".84"/>
        <circle cx="110" cy="110" r="9" fill="#fff"/>
        {[0, 90, 180, 270].map((deg) => {
          const a = (deg * Math.PI) / 180;
          return <circle key={deg} className="arc-node" cx={110 + Math.cos(a) * 54} cy={110 + Math.sin(a) * 54} r="3.2"/>;
        })}
      </svg>
    </div>
  );
}
