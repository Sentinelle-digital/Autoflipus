import { useState } from 'react';
import { Check, AlertTriangle, ShieldAlert } from 'lucide-react';
import type { DemoListing } from '../../../data/features';

interface DemoRadarTabProps {
  listing: DemoListing;
}

const CHECKLIST_ITEMS = [
  'Vérifier la correspondance exacte du numéro VIN sur châssis et papiers',
  'Confirmer le relevé kilométrique officiel (Car-Pass, NAP, HistoVec ou rapport)',
  'Exiger une preuve d’entretien datée et l’identité vérifiable du vendeur',
  'Contrôler le statut TVA / exportation par écrit avant tout acompte',
  'Réaliser un essai routier à froid et inspecter les alignements carrosserie',
];

export function DemoRadarTab({ listing }: DemoRadarTabProps) {
  const [checked, setChecked] = useState<number[]>([0, 1]);

  const toggleItem = (idx: number) => {
    setChecked((prev) =>
      prev.includes(idx) ? prev.filter((i) => i !== idx) : [...prev, idx]
    );
  };

  const radius = 56;
  const circumference = 2 * Math.PI * radius;
  const progress = Math.max(0, Math.min(100, listing.riskScore)) / 100;
  const strokeDashoffset = circumference * (1 - progress);

  return (
    <div className="grid gap-8 lg:grid-cols-12">
      {/* Jauge de risque */}
      <div className="lg:col-span-4 flex flex-col justify-between">
        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6 text-center">
          <p className="text-xs text-[#8F9A94] mb-4">
            Indice indicatif de risque · {listing.market}
          </p>
          <div className="relative mx-auto h-36 w-36 flex items-center justify-center">
            <svg className="h-36 w-36 -rotate-90" viewBox="0 0 140 140">
              <circle
                cx="70"
                cy="70"
                r={radius}
                fill="none"
                stroke="rgba(255,255,255,0.08)"
                strokeWidth="8"
              />
              <circle
                cx="70"
                cy="70"
                r={radius}
                fill="none"
                stroke={listing.riskScore < 28 ? '#3FE0A3' : '#F59E0B'}
                strokeWidth="8"
                strokeLinecap="round"
                strokeDasharray={circumference}
                strokeDashoffset={strokeDashoffset}
                className="transition-all duration-500"
              />
            </svg>
            <div className="absolute inset-0 flex flex-col items-center justify-center">
              <span className="font-mono text-3xl font-semibold text-[#F4F5F2] tabular-nums">
                {listing.riskScore}
              </span>
              <span className="text-[11px] text-[#8F9A94]">sur 100</span>
            </div>
          </div>

          <p
            className={`mt-4 text-sm font-semibold ${
              listing.riskScore < 28 ? 'text-[#3FE0A3]' : 'text-amber-300'
            }`}
          >
            Vigilance {listing.riskLabel.toLowerCase()}
          </p>
          <p className="mt-1 text-xs text-[#8F9A94]">{listing.title}</p>
        </div>

        <div className="mt-4 rounded-xl border border-amber-400/20 bg-amber-400/5 p-4 flex items-start gap-3">
          <ShieldAlert className="h-4 w-4 text-amber-300 shrink-0 mt-0.5" />
          <p className="text-xs leading-relaxed text-[#D8D3C4]">
            Avertissement important : le radar anti-arnaque est un outil d’aide
            à la vérification. Il ne constitue jamais une garantie contre les
            fraudes ou vices cachés.
          </p>
        </div>
      </div>

      {/* Signaux & checklist interactive */}
      <div className="lg:col-span-8 space-y-7">
        <div>
          <h4 className="text-sm font-semibold text-[#F4F5F2] mb-3">
            Signaux relevés sur l’annonce exemple
          </h4>
          <ul className="divide-y divide-white/8 border-y border-white/8">
            {listing.signals.map((sig) => (
              <li
                key={sig.label}
                className="py-3.5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2"
              >
                <div className="flex items-start gap-3">
                  {sig.level === 'warn' ? (
                    <AlertTriangle className="h-4 w-4 text-amber-300 shrink-0 mt-0.5" />
                  ) : (
                    <Check
                      className={`h-4 w-4 shrink-0 mt-0.5 ${
                        sig.level === 'ok' ? 'text-[#3FE0A3]' : 'text-[#8F9A94]'
                      }`}
                    />
                  )}
                  <div>
                    <p className="text-sm font-medium text-[#F4F5F2]">
                      {sig.label}
                    </p>
                    <p className="text-xs text-[#9AA59F] mt-0.5">{sig.detail}</p>
                  </div>
                </div>
                <span
                  className={`text-xs font-medium whitespace-nowrap shrink-0 sm:pl-4 ${
                    sig.level === 'warn'
                      ? 'text-amber-300'
                      : sig.level === 'ok'
                        ? 'text-[#3FE0A3]'
                        : 'text-[#8F9A94]'
                  }`}
                >
                  {sig.level === 'warn'
                    ? 'À clarifier'
                    : sig.level === 'ok'
                      ? 'Cohérent'
                      : 'À contrôler'}
                </span>
              </li>
            ))}
          </ul>
        </div>

        <div>
          <div className="flex items-center justify-between mb-3">
            <h4 className="text-sm font-semibold text-[#F4F5F2]">
              Checklist de contrôle interactive
            </h4>
            <span className="font-mono text-xs text-[#3FE0A3] tabular-nums">
              {checked.length} / {CHECKLIST_ITEMS.length} validés
            </span>
          </div>
          <div className="space-y-2">
            {CHECKLIST_ITEMS.map((item, idx) => {
              const isDone = checked.includes(idx);
              return (
                <button
                  key={item}
                  type="button"
                  onClick={() => toggleItem(idx)}
                  aria-pressed={isDone}
                  className={`w-full flex items-center gap-3 rounded-lg border px-4 py-3 text-left text-xs sm:text-sm transition-colors ${
                    isDone
                      ? 'border-[#3FE0A3]/35 bg-[#0F241C]/70 text-[#F4F5F2]'
                      : 'border-white/8 bg-[#0B0F0D] text-[#B2BBB6] hover:border-white/20'
                  }`}
                >
                  <span
                    className={`flex h-5 w-5 shrink-0 items-center justify-center rounded border ${
                      isDone
                        ? 'border-[#3FE0A3] bg-[#3FE0A3] text-[#070908]'
                        : 'border-white/25'
                    }`}
                  >
                    {isDone ? <Check className="h-3.5 w-3.5" strokeWidth={2.5} /> : null}
                  </span>
                  <span>{item}</span>
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}
