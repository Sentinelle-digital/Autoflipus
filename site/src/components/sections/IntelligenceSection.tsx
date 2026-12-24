import { useEffect, useRef, useState } from 'react';
import { Sparkles } from 'lucide-react';

const LISTING = `Audi Q8 55 TFSI Quattro S-Line, 2021
58 400 km, essence, boîte auto, 340 ch
Prix : 54 900 €, visible à Düsseldorf
Carnet constructeur. Contact vendeur dispo.`;

const FIELDS = [
  { key: 'Voiture', value: 'Audi Q8 55 TFSI S-Line' },
  { key: 'Année et kilométrage', value: '2021, 58 400 km' },
  { key: 'Prix demandé', value: '54 900 €' },
  { key: 'Pays', value: 'Allemagne' },
  { key: 'À vérifier', value: 'Papiers d’origine, conformité, TVA' },
];

const USES = [
  { title: 'Elle lit l’annonce', body: 'Collez un texte ou un lien : la fiche se remplit toute seule.' },
  { title: 'Elle analyse la voiture', body: 'Prix, frais, points à contrôler : l’essentiel ressort en premier.' },
  { title: 'Elle écrit au vendeur', body: 'Un message prêt en français ou en néerlandais, à relire avant envoi.' },
];

export function IntelligenceSection() {
  const [visible, setVisible] = useState(FIELDS.length);
  const timers = useRef<number[]>([]);
  const running = visible < FIELDS.length;

  useEffect(() => () => timers.current.forEach(window.clearTimeout), []);

  const run = () => {
    setVisible(0);
    timers.current = FIELDS.map((_, i) =>
      window.setTimeout(() => setVisible(i + 1), 450 + i * 260)
    );
  };

  return (
    <>
      <section className="bg-[#070908] py-16 sm:py-24">
        <div className="mx-auto grid max-w-[1380px] gap-5 px-5 sm:px-8 lg:grid-cols-2 lg:px-10">
          <div className="reveal flex flex-col rounded-[28px] bg-[#F1F3EE] p-7 text-[#0B0F0D] sm:p-10">
            <h2 className="font-display text-3xl font-bold tracking-[-0.03em]">L’annonce</h2>
            <p className="mb-8 mt-6 whitespace-pre-line text-lg leading-relaxed">{LISTING}</p>
            <button
              type="button"
              onClick={run}
              disabled={running}
              className="mt-auto inline-flex min-h-[56px] items-center justify-center gap-2 self-start rounded-full bg-[#0B0F0D] px-7 text-base font-bold text-white transition-colors hover:bg-[#26302B] disabled:opacity-70"
            >
              <Sparkles className="h-5 w-5 text-[#3FE0A3]" />
              {running ? 'Analyse en cours' : 'Analyser l’annonce'}
            </button>
          </div>
          <div className="reveal rounded-[28px] bg-[#111815] p-7 sm:p-10">
            <h2 className="font-display text-3xl font-bold tracking-[-0.03em] text-white">
              Votre fiche
            </h2>
            <dl className="mt-6 divide-y divide-white/10">
              {FIELDS.map((f, i) => (
                <div key={f.key} className="flex flex-wrap justify-between gap-x-6 gap-y-1 py-4 text-base">
                  <dt className="text-[#A3AEA8]">{f.key}</dt>
                  <dd
                    className={`font-semibold text-white transition-opacity duration-300 ${
                      i < visible ? 'opacity-100' : 'opacity-0'
                    }`}
                  >
                    {f.value}
                  </dd>
                </div>
              ))}
            </dl>
          </div>
        </div>
      </section>
      <section className="bg-[#F1F3EE] py-20 text-[#0B0F0D] sm:py-28">
        <div className="mx-auto grid max-w-[1380px] gap-10 px-5 sm:px-8 md:grid-cols-3 lg:px-10">
          {USES.map((u) => (
            <div key={u.title} className="reveal border-t-[3px] border-[#0B0F0D] pt-6">
              <h2 className="font-display text-3xl font-bold tracking-[-0.03em]">{u.title}</h2>
              <p className="mt-3 text-base leading-relaxed text-[#47524C]">{u.body}</p>
            </div>
          ))}
        </div>
      </section>
    </>
  );
}
