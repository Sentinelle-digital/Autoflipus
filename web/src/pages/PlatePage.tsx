import { CircleAlert, CircleCheck, Info, OctagonAlert } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Notice, PageTitle, Spinner } from '../components/ui';
import { t } from '../lib/i18n';
import { checkPlate, normalizePlate, type Level, type PlateReport } from '../lib/plate';

const LOOK: Record<Level, { icon: typeof Info; tone: string }> = {
  good: { icon: CircleCheck, tone: 'text-mojito' },
  info: { icon: Info, tone: 'text-mist' },
  warning: { icon: CircleAlert, tone: 'text-amber' },
  danger: { icon: OctagonAlert, tone: 'text-coral' },
};

const CHECKS = [
  ['Kilométrage', 'Le registre dit si les relevés se suivent ou s’ils ont été manipulés.'],
  ['Contrôle technique', 'La date de fin de l’APK, le contrôle néerlandais.'],
  ['Rappels', 'Les réparations demandées par le constructeur et pas encore faites.'],
];

export function PlatePage() {
  const [text, setText] = useState('');
  const [report, setReport] = useState<PlateReport>();
  const [problem, setProblem] = useState<string>();
  const [busy, setBusy] = useState(false);

  const check = async (event: FormEvent) => {
    event.preventDefault();
    setReport(undefined);
    setProblem(undefined);
    const plate = normalizePlate(text);
    if (!plate) return setProblem(t('Ce n’est pas une plaque néerlandaise. Exemple : G-650-KN.'));
    setBusy(true);
    try {
      const found = await checkPlate(plate);
      setReport(found);
      if (!found) setProblem(t('Cette plaque n’est pas au registre néerlandais.'));
    } catch {
      setProblem(t('Le registre néerlandais ne répond pas. Réessaie dans un instant.'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="max-w-3xl">
      <PageTitle title={t('Vérifier une plaque néerlandaise')} />
      <p className="mb-5 text-mist">{t('Kilométrage, contrôle technique et rappels, lus au registre officiel (RDW). Gratuit.')}</p>
      <form onSubmit={check} className="flex gap-2">
        <input
          className="field min-h-14! flex-1 bg-[#f7c948]! text-center font-display text-2xl! font-semibold tracking-widest text-obsidian! uppercase placeholder:text-obsidian/55!"
          aria-label={t('Plaque')} placeholder="G-650-KN" autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={12}
          value={text} onChange={(event) => setText(event.target.value)}
        />
        <button type="submit" className="btn btn-main min-h-14!" disabled={busy || !text.trim()}>{busy ? <Spinner /> : t('Vérifier')}</button>
      </form>
      {problem && <div className="mt-5"><Notice tone="error">{problem}</Notice></div>}
      {!report && !problem && (
        <dl className="mt-10 grid gap-x-8 gap-y-6 border-t border-line pt-6 sm:grid-cols-3">
          {CHECKS.map(([name, text]) => (
            <div key={name}><dt className="font-display text-lg font-semibold">{t(name)}</dt><dd className="mt-1 text-mist">{t(text)}</dd></div>
          ))}
        </dl>
      )}
      {report && (
        <section className="panel rise mt-6 p-5" aria-live="polite">
          <h2 className="text-2xl font-bold">{report.title}</h2>
          <p className="mt-1 text-mist">{report.details}</p>
          <ul className="mt-5 space-y-4">
            {report.findings.map(({ level, text: finding }) => {
              const { icon: Icon, tone } = LOOK[level];
              return <li key={finding} className="flex gap-3"><Icon className={`mt-0.5 size-5 shrink-0 ${tone}`} aria-hidden /><span>{finding}</span></li>;
            })}
          </ul>
        </section>
      )}
    </div>
  );
}
