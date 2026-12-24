import { useEffect, useRef } from 'react';
import { X, ArrowRight } from 'lucide-react';

export type AccessModalMode = 'discover' | 'notify' | 'contact';

interface EarlyAccessModalProps {
  isOpen: boolean;
  mode: AccessModalMode;
  onClose: () => void;
}

const MODAL_COPY: Record<
  AccessModalMode,
  { kicker: string; title: string; description: string }
> = {
  discover: {
    kicker: 'Accès Flipus',
    title: 'L’application arrive bientôt',
    description:
      'Flipus est en cours de développement sur Android. Le lien de téléchargement officiel sera affiché ici dès l’ouverture publique.',
  },
  notify: {
    kicker: 'Offre Pro · Tarification à valider',
    title: 'L’offre Pro arrive bientôt',
    description:
      'L’offre Pro n’est pas encore en vente et aucun paiement n’est activé sur ce site. Elle ouvrira avec le lancement de l’application.',
  },
  contact: {
    kicker: 'Contact équipe',
    title: 'L’offre Business est en préparation',
    description:
      'L’offre Business (multi-comptes et travail en équipe) est en cours de préparation. Les modalités de contact seront publiées sur ce site.',
  },
};

export function EarlyAccessModal({
  isOpen,
  mode,
  onClose,
}: EarlyAccessModalProps) {
  const closeRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!isOpen) return;
    const t = window.setTimeout(() => closeRef.current?.focus(), 60);
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => {
      window.clearTimeout(t);
      window.removeEventListener('keydown', onKey);
    };
  }, [isOpen, mode, onClose]);

  if (!isOpen) return null;

  const copy = MODAL_COPY[mode];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80"
      role="dialog"
      aria-modal="true"
      aria-labelledby="af-modal-title"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="relative w-full max-w-lg rounded-2xl bg-[#111613] border border-white/12 p-6 sm:p-8 shadow-2xl">
        <button
          type="button"
          onClick={onClose}
          aria-label="Fermer la fenêtre"
          className="absolute right-4 top-4 inline-flex h-10 w-10 items-center justify-center rounded-lg text-[#B2BBB6] hover:bg-white/6 hover:text-[#F4F5F2] transition-colors"
        >
          <X className="h-5 w-5" />
        </button>

        <p className="text-xs font-medium tracking-[0.04em] text-[#3FE0A3] mb-2">
          {copy.kicker}
        </p>
        <h2
          id="af-modal-title"
          className="text-2xl font-semibold text-[#F4F5F2] pr-8"
        >
          {copy.title}
        </h2>
        <p className="mt-3 text-sm leading-relaxed text-[#B2BBB6]">
          {copy.description}
        </p>

        <div className="mt-6 flex flex-wrap gap-3">
          <a
            href="/produit"
            className="inline-flex h-11 items-center justify-center gap-2 rounded-lg bg-[#3FE0A3] px-5 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap"
          >
            <span>Tester la démo en ligne</span>
            <ArrowRight className="h-4 w-4" />
          </a>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            className="inline-flex h-11 items-center justify-center rounded-lg border border-white/15 px-5 text-sm font-medium text-[#F4F5F2] hover:border-white/35 transition-colors"
          >
            Fermer
          </button>
        </div>
      </div>
    </div>
  );
}
