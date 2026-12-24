import { useState, useEffect, useRef } from 'react';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { EUROPEAN_MARKETS, type MarketCode } from '../../data/markets';

gsap.registerPlugin(ScrollTrigger);

// Silhouettes simplifiées et élégantes d'Europe occidentale (SVG 760x560)
const EUROPE_SILHOUETTE_PATHS = [
  // Grande-Bretagne & Irlande (contexte géographique discret)
  'M228 118 L244 102 L262 108 L266 138 L280 158 L272 184 L248 194 L222 192 L226 170 L216 156 L228 118 Z',
  'M184 148 L206 142 L210 170 L192 180 L178 168 Z',
  // Europe continentale ouest (FR, BE, NL, LU, DE, ES, PT, IT nord, CH, AT)
  'M166 472 L162 406 L184 388 L218 392 L272 390 L282 374 L248 340 L254 294 L288 264 L318 242 L338 228 L352 204 L362 180 L386 168 L412 172 L434 148 L452 152 L488 158 L528 176 L544 218 L524 252 L536 286 L496 312 L464 318 L442 302 L408 312 L386 336 L396 364 L378 378 L342 368 L314 386 L296 410 L272 456 L232 482 L192 488 Z',
  // Péninsule italienne (contexte)
  'M412 316 L456 322 L478 352 L506 392 L528 424 L512 436 L478 396 L448 364 L416 346 Z',
  // Scandinavie sud (contexte)
  'M442 126 L464 88 L496 68 L536 72 L552 110 L516 138 L478 134 Z',
  // Sicile / Sardaigne / Corse (contexte)
  'M404 378 L418 374 L420 398 L406 402 Z',
];

const CONNECTIONS: [MarketCode, MarketCode][] = [
  ['BE', 'NL'],
  ['BE', 'DE'],
  ['BE', 'FR'],
  ['BE', 'LU'],
  ['DE', 'NL'],
  ['DE', 'LU'],
  ['FR', 'LU'],
  ['FR', 'ES'],
  ['DE', 'FR'],
];

export function EuropeanMarketsSection() {
  const [selectedCode, setSelectedCode] = useState<MarketCode>('BE');
  const sectionRef = useRef<HTMLElement>(null);

  const selectedMarket =
    EUROPEAN_MARKETS.find((m) => m.code === selectedCode) ?? EUROPEAN_MARKETS[0];

  useEffect(() => {
    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced || !sectionRef.current) return;

    const ctx = gsap.context(() => {
      gsap.from('.em-reveal', {
        y: 22,
        opacity: 0,
        duration: 0.72,
        stagger: 0.08,
        ease: 'power2.out',
        clearProps: 'transform,opacity',
        scrollTrigger: {
          trigger: sectionRef.current,
          start: 'top 76%',
          once: true,
        },
      });
    }, sectionRef);

    return () => ctx.revert();
  }, []);

  const marketByCode = new Map(EUROPEAN_MARKETS.map((m) => [m.code, m]));

  return (
    <section
      id="marches"
      ref={sectionRef}
      className="relative bg-[#0C0F0D] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="grid gap-8 lg:grid-cols-12 lg:items-end mb-14">
          <div className="lg:col-span-7">
            <p className="em-reveal text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Sourcing multi-marchés
            </p>
            <h2 className="em-reveal font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
              Six marchés européens réunis dans un seul horizon de veille.
            </h2>
          </div>
          <div className="lg:col-span-5">
            <p className="em-reveal text-base leading-relaxed text-[#B2BBB6]">
              Sélectionnez un pays pour explorer son rôle dans le sourcing, les
              repères d’importation et les zones à faibles émissions. La
              disponibilité des portails et des annonces dépend en permanence
              des sources accessibles.
            </p>
          </div>
        </div>

        {/* Sélecteur rapide des 6 marchés (boutons accessibles) */}
        <div
          className="em-reveal flex flex-wrap items-center gap-2 mb-8"
          role="tablist"
          aria-label="Choisir un marché européen"
        >
          {EUROPEAN_MARKETS.map((m) => {
            const active = m.code === selectedCode;
            return (
              <button
                key={m.code}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => setSelectedCode(m.code)}
                className={`inline-flex h-10 items-center gap-2.5 rounded-lg border px-4 text-sm transition-colors whitespace-nowrap shrink-0 ${
                  active
                    ? 'border-[#3FE0A3]/60 bg-[#0F241C] text-[#F4F5F2]'
                    : 'border-white/10 bg-[#111613] text-[#A3AEA8] hover:border-white/25 hover:text-[#F4F5F2]'
                }`}
              >
                <span
                  className={`font-mono text-xs ${
                    active ? 'text-[#3FE0A3]' : 'text-[#7F8A84]'
                  }`}
                >
                  {m.code}
                </span>
                <span>{m.name}</span>
              </button>
            );
          })}
        </div>

        <div className="grid gap-8 lg:grid-cols-12 items-stretch">
          {/* Carte européenne interactive SVG */}
          <div className="em-reveal lg:col-span-7 rounded-2xl border border-white/10 bg-[#080B09] p-4 sm:p-6 flex items-center justify-center overflow-hidden">
            <svg
              viewBox="120 50 480 470"
              className="w-full h-auto max-h-[500px]"
              role="img"
              aria-label="Carte des six marchés européens couverts par Flipus : Belgique, Pays-Bas, Luxembourg, France, Allemagne et Espagne"
            >
              <defs>
                <radialGradient id="afHubGlow" cx="50%" cy="50%" r="50%">
                  <stop offset="0%" stopColor="#3FE0A3" stopOpacity="0.45" />
                  <stop offset="100%" stopColor="#3FE0A3" stopOpacity="0" />
                </radialGradient>
                <linearGradient id="afLineActive" x1="0%" y1="0%" x2="100%" y2="0%">
                  <stop offset="0%" stopColor="#3FE0A3" stopOpacity="0.15" />
                  <stop offset="50%" stopColor="#3FE0A3" stopOpacity="0.85" />
                  <stop offset="100%" stopColor="#3FE0A3" stopOpacity="0.15" />
                </linearGradient>
              </defs>

              {/* Grille cartographique ultra-subtile */}
              {[120, 200, 280, 360, 440].map((y) => (
                <line
                  key={`gy-${y}`}
                  x1="120"
                  y1={y}
                  x2="600"
                  y2={y}
                  stroke="rgba(255,255,255,0.035)"
                  strokeWidth="1"
                />
              ))}
              {[200, 280, 360, 440, 520].map((x) => (
                <line
                  key={`gx-${x}`}
                  x1={x}
                  y1="50"
                  x2={x}
                  y2="520"
                  stroke="rgba(255,255,255,0.035)"
                  strokeWidth="1"
                />
              ))}

              {/* Terres européennes */}
              <g>
                {EUROPE_SILHOUETTE_PATHS.map((d, idx) => (
                  <path
                    key={idx}
                    d={d}
                    fill={idx === 2 ? '#121815' : '#0E1210'}
                    stroke="rgba(255,255,255,0.12)"
                    strokeWidth="1.2"
                    strokeLinejoin="round"
                  />
                ))}
              </g>

              {/* Connexions de sourcing entre marchés */}
              <g>
                {CONNECTIONS.map(([fromCode, toCode]) => {
                  const a = marketByCode.get(fromCode);
                  const b = marketByCode.get(toCode);
                  if (!a || !b) return null;
                  const isConnected =
                    selectedCode === fromCode || selectedCode === toCode;
                  const midX = (a.mapX + b.mapX) / 2;
                  const midY = (a.mapY + b.mapY) / 2 - 18;
                  return (
                    <path
                      key={`${fromCode}-${toCode}`}
                      d={`M ${a.mapX} ${a.mapY} Q ${midX} ${midY} ${b.mapX} ${b.mapY}`}
                      fill="none"
                      stroke={
                        isConnected
                          ? 'url(#afLineActive)'
                          : 'rgba(255,255,255,0.1)'
                      }
                      strokeWidth={isConnected ? 1.8 : 0.9}
                      strokeDasharray={isConnected ? undefined : '3 4'}
                    />
                  );
                })}
              </g>

              {/* Hubs cliquables */}
              {EUROPEAN_MARKETS.map((m) => {
                const active = m.code === selectedCode;
                const labelOffsetX =
                  m.code === 'DE'
                    ? 14
                    : m.code === 'NL'
                      ? 14
                      : m.code === 'LU'
                        ? 14
                        : m.code === 'BE'
                          ? -44
                          : m.code === 'FR'
                            ? -42
                            : 14;
                const labelOffsetY = m.code === 'LU' ? 12 : m.code === 'BE' ? -6 : 4;

                return (
                  <g
                    key={m.code}
                    role="button"
                    tabIndex={0}
                    aria-label={`${m.name} (${m.code})`}
                    className="cursor-pointer focus:outline-none"
                    onClick={() => setSelectedCode(m.code)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setSelectedCode(m.code);
                      }
                    }}
                  >
                    <circle
                      cx={m.mapX}
                      cy={m.mapY}
                      r={active ? 28 : 16}
                      fill="url(#afHubGlow)"
                    />
                    <circle
                      cx={m.mapX}
                      cy={m.mapY}
                      r={active ? 7 : 5}
                      fill={active ? '#3FE0A3' : '#1A231F'}
                      stroke={active ? '#070908' : '#3FE0A3'}
                      strokeWidth={active ? 2 : 1.3}
                    />
                    <text
                      x={m.mapX + labelOffsetX}
                      y={m.mapY + labelOffsetY}
                      fill={active ? '#F4F5F2' : '#9AA59F'}
                      fontSize={active ? '12.5' : '11'}
                      fontFamily="IBM Plex Mono, monospace"
                      fontWeight={active ? '600' : '400'}
                    >
                      {m.code}
                    </text>
                  </g>
                );
              })}
            </svg>
          </div>

          {/* Panneau éditorial du marché actif */}
          <div className="em-reveal lg:col-span-5 rounded-2xl border border-white/10 bg-[#111613] p-6 sm:p-8 flex flex-col justify-between">
            <div>
              <div className="flex items-baseline justify-between gap-4 border-b border-white/8 pb-4">
                <div>
                  <p className="font-mono text-xs text-[#3FE0A3]">
                    {selectedMarket.code} · {selectedMarket.cityHub}
                  </p>
                  <h3 className="mt-1 font-display text-2xl font-semibold text-[#F4F5F2]">
                    {selectedMarket.name}
                  </h3>
                </div>
                <span className="text-xs text-[#8F9A94] text-right">
                  {selectedMarket.role}
                </span>
              </div>

              <p className="mt-5 text-sm leading-relaxed text-[#B2BBB6]">
                {selectedMarket.summary}
              </p>

              <ul className="mt-6 space-y-2.5">
                {selectedMarket.keyPoints.map((pt, i) => (
                  <li
                    key={pt}
                    className="flex items-baseline gap-3 text-sm text-[#E4E8E5]"
                  >
                    <span className="font-mono text-[11px] text-[#3FE0A3] tabular-nums shrink-0">
                      0{i + 1}
                    </span>
                    <span>{pt}</span>
                  </li>
                ))}
              </ul>

              <dl className="mt-7 divide-y divide-white/8 border-t border-white/8 text-xs">
                <div className="py-3">
                  <dt className="text-[#7F8A84] mb-1">Repères d’importation</dt>
                  <dd className="text-[#C7D0CB] leading-relaxed">
                    {selectedMarket.importNote}
                  </dd>
                </div>
                <div className="py-3">
                  <dt className="text-[#7F8A84] mb-1">Zones basses émissions (LEZ)</dt>
                  <dd className="text-[#C7D0CB] leading-relaxed">
                    {selectedMarket.lezNote}
                  </dd>
                </div>
                <div className="py-3">
                  <dt className="text-[#7F8A84] mb-1">Profils fréquents</dt>
                  <dd className="text-[#C7D0CB]">{selectedMarket.typicalCategories}</dd>
                </div>
              </dl>
            </div>

            <p className="mt-5 pt-4 border-t border-white/8 text-[11px] leading-relaxed text-[#7F8A84]">
              {selectedMarket.portalCaveat} Aucun portail automobile tiers ne
              garantit un accès automatisé permanent.
            </p>
          </div>
        </div>
      </div>
    </section>
  );
}
