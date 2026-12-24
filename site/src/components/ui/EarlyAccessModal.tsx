import { useEffect, useRef } from 'react';
import { X, ArrowRight } from 'lucide-react';
import { ANDROID_OPEN } from '../../data/android';

export type AccessModalMode = 'discover' | 'notify' | 'contact';

interface EarlyAccessModalProps {
  isOpen: boolean;
  mode: AccessModalMode;
  onClose: () => void;
}

const MODAL_COPY: Record<AccessModalMode, { title: string; description: string }> = {
  discover: {
    title: 'L’application arrive bientôt',
    description:
      'Flipus sortira sur Android. Le lien de téléchargement sera affiché ici. En attendant, essayez la démo.',
  },
  notify: {
    title: ANDROID_OPEN ? 'Pro arrive bientôt' : 'Pro ouvrira avec l’application',
    description:
      'L’abonnement coûtera 19,99 € par mois. Il n’est pas encore en vente : rien n’est à payer aujourd’hui.',
  },
  contact: {
    title: 'Business arrive plus tard',
    description:
      'Plusieurs comptes et un stock partagé avec votre équipe, pour 49,99 € par mois.',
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
      <div className="relative w-full max-w-lg rounded-[28px] bg-[#F1F3EE] p-7 text-[#0B0F0D] sm:p-10">
        <button
          type="button"
          onClick={onClose}
          aria-label="Fermer la fenêtre"
          className="absolute right-4 top-4 inline-flex h-10 w-10 items-center justify-center rounded-lg text-[#0B0F0D] hover:bg-black/8 transition-colors"
        >
          <X className="h-5 w-5" />
        </button>

        <h2
          id="af-modal-title"
          className="pr-8 text-3xl font-bold"
        >
          {copy.title}
        </h2>
        <p className="mt-4 text-lg leading-relaxed text-[#47524C]">
          {copy.description}
        </p>

        <div className="mt-6 flex flex-wrap gap-3">
          <a
            href="/produit"
            className="btn-main"
          >
            <span>Essayer la démo</span>
            <ArrowRight className="h-4 w-4" />
          </a>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            className="min-h-[56px] rounded-full px-6 font-bold transition-colors hover:bg-black/8"
          >
            Fermer
          </button>
        </div>
      </div>
    </div>
  );
}
