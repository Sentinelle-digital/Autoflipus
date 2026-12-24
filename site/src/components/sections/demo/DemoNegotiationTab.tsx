import { useState } from 'react';
import { Copy, Check } from 'lucide-react';
import { NEGOTIATION_TEMPLATES } from '../../../data/features';

export function DemoNegotiationTab() {
  const [lang, setLang] = useState<'fr' | 'nl'>('fr');
  const [templateId, setTemplateId] = useState(NEGOTIATION_TEMPLATES[0].id);
  const [copied, setCopied] = useState(false);

  const template =
    NEGOTIATION_TEMPLATES.find((t) => t.id === templateId) ??
    NEGOTIATION_TEMPLATES[0];

  const messageText = lang === 'fr' ? template.fr : template.nl;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(messageText);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      setCopied(false);
    }
  };

  return (
    <div className="grid gap-8 lg:grid-cols-12">
      <div className="lg:col-span-4 space-y-5">
        <div>
          <p className="text-xs text-[#8F9A94] mb-2">Langue du vendeur</p>
          <div className="inline-flex rounded-lg border border-white/10 bg-[#070908] p-1 w-full">
            <button
              type="button"
              onClick={() => setLang('fr')}
              className={`flex-1 rounded-md py-2 text-xs font-medium transition-colors ${
                lang === 'fr'
                  ? 'bg-[#0F241C] text-[#3FE0A3]'
                  : 'text-[#8F9A94] hover:text-[#F4F5F2]'
              }`}
            >
              Français (FR)
            </button>
            <button
              type="button"
              onClick={() => setLang('nl')}
              className={`flex-1 rounded-md py-2 text-xs font-medium transition-colors ${
                lang === 'nl'
                  ? 'bg-[#0F241C] text-[#3FE0A3]'
                  : 'text-[#8F9A94] hover:text-[#F4F5F2]'
              }`}
            >
              Nederlands (NL)
            </button>
          </div>
        </div>

        <div>
          <p className="text-xs text-[#8F9A94] mb-2">Étape de négociation</p>
          <div className="space-y-2">
            {NEGOTIATION_TEMPLATES.map((item) => {
              const active = item.id === templateId;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setTemplateId(item.id)}
                  className={`w-full rounded-lg border px-4 py-3 text-left transition-colors ${
                    active
                      ? 'border-[#3FE0A3]/50 bg-[#0F241C]/60'
                      : 'border-white/8 bg-[#0B0F0D] hover:border-white/20'
                  }`}
                >
                  <p className="text-sm font-medium text-[#F4F5F2]">
                    {item.label}
                  </p>
                  <p className="text-xs text-[#8F9A94] mt-0.5">{item.tone}</p>
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {/* Interface de conversation illustrative */}
      <div className="lg:col-span-8 rounded-xl border border-white/10 bg-[#070908] p-5 sm:p-7 flex flex-col justify-between">
        <div className="space-y-5">
          <div className="flex items-center justify-between border-b border-white/8 pb-3 text-xs text-[#8F9A94]">
            <span>Aperçu conversation · Volkswagen Golf R (exemple)</span>
            <span className="font-mono">{lang.toUpperCase()}</span>
          </div>

          <div className="max-w-lg rounded-xl bg-[#111613] border border-white/8 p-4">
            <p className="text-[11px] text-[#7F8A84] mb-1">Vendeur (exemple)</p>
            <p className="text-sm leading-relaxed text-[#C7D0CB]">
              {lang === 'fr'
                ? 'Bonjour, le véhicule est toujours visible sur rendez-vous à Eindhoven. N’hésitez pas pour toute question.'
                : 'Goedendag, het voertuig is nog steeds op afspraak te bezichtigen in Eindhoven. Laat gerust weten als u vragen heeft.'}
            </p>
          </div>

          <div className="ml-auto max-w-xl rounded-xl bg-[#0F241C] border border-[#3FE0A3]/25 p-4">
            <p className="text-[11px] text-[#3FE0A3] mb-1">
              Brouillon généré · {template.label} ({lang.toUpperCase()})
            </p>
            <p className="text-sm leading-relaxed text-[#F4F5F2]">
              {messageText}
            </p>
          </div>
        </div>

        <div className="mt-6 pt-4 border-t border-white/8 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <p className="text-[11px] text-[#7F8A84]">
            Relecture recommandée avant tout envoi. Flipus n’envoie aucun
            message sans votre action.
          </p>
          <button
            type="button"
            onClick={handleCopy}
            className="inline-flex h-10 items-center justify-center gap-2 rounded-lg border border-white/15 bg-[#141A17] px-4 text-xs font-medium text-[#F4F5F2] hover:border-[#3FE0A3]/60 hover:text-[#3FE0A3] transition-colors whitespace-nowrap shrink-0"
          >
            {copied ? (
              <>
                <Check className="h-3.5 w-3.5 text-[#3FE0A3]" />
                <span>Message copié</span>
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5" />
                <span>Copier le brouillon</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
}
