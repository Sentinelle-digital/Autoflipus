import { useState } from 'react';
import { Bell, Share2, Check } from 'lucide-react';
import { DEMO_WATCHLISTS } from '../../../data/features';

export function DemoAlertsTab() {
  const [pastedText, setPastedText] = useState(
    'BMW 320d Touring 2020, 71 000 km, 24 800 €, Bruxelles'
  );
  const [imported, setImported] = useState(false);

  const handleSimulateImport = (e: React.FormEvent) => {
    e.preventDefault();
    if (!pastedText.trim()) return;
    setImported(true);
    window.setTimeout(() => setImported(false), 3000);
  };

  return (
    <div className="grid gap-8 lg:grid-cols-12">
      {/* Recherches sauvegardées et veille */}
      <div className="lg:col-span-7 space-y-4">
        <div className="flex items-center justify-between">
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            Vos recherches enregistrées
          </h4>
          <span className="text-sm text-[#8F9A94]">1 en Gratuit, illimitées en Pro</span>
        </div>

        <div className="divide-y divide-white/8 border-y border-white/8">
          {DEMO_WATCHLISTS.map((alert) => (
            <div
              key={alert.id}
              className="py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2"
            >
              <div>
                <p className="text-base font-medium text-[#F4F5F2] flex items-center gap-2">
                  <Bell className="h-3.5 w-3.5 text-[#3FE0A3] shrink-0" />
                  <span>{alert.name}</span>
                </p>
                <p className="mt-1 text-sm text-[#9AA59F] pl-5.5">
                  {alert.criteria}, {alert.markets.join(', ')}
                </p>
              </div>
              <span className="text-sm font-mono text-[#B2BBB6] pl-5.5 sm:pl-0 shrink-0">
                {alert.mode}
              </span>
            </div>
          ))}
        </div>

        <p className="text-sm leading-relaxed text-[#7F8A84]">
          Avec Pro, votre téléphone surveille vos recherches et vous prévient
          quand une voiture correspond.
        </p>
      </div>

      {/* Import volontaire par partage ou collage */}
      <div className="lg:col-span-5 rounded-xl border border-white/10 bg-[#0B0F0D] p-5 sm:p-6">
        <div className="flex items-center gap-2 text-sm font-medium text-[#3FE0A3] mb-2">
          <Share2 className="h-3.5 w-3.5" />
          <span>Partager une annonce</span>
        </div>
        <h4 className="text-base font-semibold text-[#F4F5F2]">
          Vue sur WhatsApp ou Facebook ?
        </h4>
        <p className="mt-2 text-sm leading-relaxed text-[#A3AEA8]">
          Collez le texte ou le lien : Flipus remplit la fiche. Il ne lit jamais
          vos conversations.
        </p>

        <form onSubmit={handleSimulateImport} className="mt-4 space-y-3">
          <label htmlFor="af-paste-import" className="sr-only">
            Texte ou lien de l’annonce
          </label>
          <textarea
            id="af-paste-import"
            rows={3}
            value={pastedText}
            onChange={(e) => setPastedText(e.target.value)}
            className="w-full rounded-xl bg-[#070908] border border-white/12 p-4 text-sm leading-relaxed text-[#F4F5F2] focus:border-[#3FE0A3] focus:outline-none resize-none"
          />
          <button
            type="submit"
            className="inline-flex h-12 w-full items-center justify-center gap-2 rounded-lg border border-white/15 bg-[#141A17] px-4 text-sm font-medium text-[#F4F5F2] hover:border-[#3FE0A3]/60 hover:text-[#3FE0A3] transition-colors"
          >
            {imported ? (
              <>
                <Check className="h-3.5 w-3.5 text-[#3FE0A3]" />
                <span>Annonce ajoutée</span>
              </>
            ) : (
              <span>Ajouter cette annonce</span>
            )}
          </button>
        </form>
      </div>
    </div>
  );
}
