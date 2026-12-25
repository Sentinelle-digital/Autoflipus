import { localPath, t } from '../../lib/i18n';
import { useEffect, useRef } from 'react';
import { X, Download } from 'lucide-react';

export type AccessModalMode = 'discover' | 'notify' | 'contact';

interface EarlyAccessModalProps {
  isOpen: boolean;
  mode: AccessModalMode;
  onClose: () => void;
}

const MODAL_COPY: Record<AccessModalMode, { title: string; description: string }> = {
  discover: {
    title: t('Flipus sur Android'),
    description:
      t('Une application pour trouver, calculer et suivre vos voitures.'),
  },
  notify: {
    title: t('14 jours de Pro offerts'),
    description:
      t('Installez Flipus et confirmez votre e-mail : Pro s’active sans carte. L’abonnement à 19,99 € par mois n’est pas encore en vente, vous pouvez le réserver dans l’application, page Compte.'),
  },
  contact: {
    title: t('Pour les équipes'),
    description:
      t('Business réunira plusieurs comptes et un stock partagé, pour 49,99 € par mois. La formule n’est pas encore ouverte.'),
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
      <div className="relative w-full max-w-lg rounded-[14px] bg-[#EFF1EC] p-7 text-[#0B0F0D] sm:p-10">
        <button
          type="button"
          onClick={onClose}
          aria-label={t('Fermer la fenêtre')}
          className="absolute right-4 top-4 inline-flex h-10 w-10 items-center justify-center rounded-lg text-[#0B0F0D] hover:bg-black/8 transition-colors"
        >
          <X className="h-5 w-5" />
        </button>

        <h2
          id="af-modal-title"
          className="pr-8 text-3xl font-semibold"
        >
          {copy.title}
        </h2>
        <p className="mt-4 text-lg leading-relaxed text-[#47524C]">
          {copy.description}
        </p>

        <div className="mt-6 flex flex-wrap gap-3">
          <a
            href={localPath('/telecharger')}
            className="btn-main"
          >
            <Download className="h-5 w-5" />
            <span>{t('Télécharger Flipus')}</span>
          </a>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            className="min-h-[52px] rounded-[10px] px-6 font-semibold transition-colors hover:bg-black/8"
          >{t('Fermer')}</button>
        </div>
      </div>
    </div>
  );
}
