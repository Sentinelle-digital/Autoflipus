import { localPath, t } from '../../lib/i18n';
import type { AppRoute } from '../navigation/Header';
import { FooterScene3D } from '../three/FooterScene3D';

const LINKS: { title: string; items: { label: string; route: AppRoute }[] }[] = [
  {
    title: t('Découvrir'),
    items: [
      { label: t('Comment ça marche'), route: '/produit' },
      { label: t('Pays et import'), route: '/marches' },
      { label: t('Tarifs'), route: '/tarifs' },
      { label: t('Questions'), route: '/faq' },
    ],
  },
  {
    title: t('Informations'),
    items: [
      { label: t('Contact'), route: '/contact' },
      { label: t('Confidentialité'), route: '/confidentialite' },
      { label: t('Mentions légales'), route: '/mentions-legales' },
      { label: t('Conditions d’utilisation'), route: '/conditions' },
    ],
  },
];

export function Footer({ onNavigate }: { onNavigate: (route: AppRoute) => void }) {
  const go = (e: React.MouseEvent<HTMLAnchorElement>, route: AppRoute) => {
    e.preventDefault();
    onNavigate(route);
  };

  return (
    <footer className="relative overflow-hidden bg-[#070908] pb-24 pt-20 sm:pb-28">
      <FooterScene3D />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-gradient-to-b from-[#070908]/92 via-[#070908]/70 to-[#070908]/25"
      />
      <div className="relative z-10 mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="flex flex-col gap-12 lg:flex-row lg:justify-between">
          <div>
            <a href={localPath('/')} onClick={(e) => go(e, '/')} className="inline-block">
              <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="h-20 w-auto" />
            </a>
            <p className="mt-5 max-w-xs text-lg leading-relaxed text-[#C2CBC6]">{t('Achetez mieux. Revendez plus vite.')}</p>
          </div>
          <div className="grid grid-cols-2 gap-10 sm:gap-24">
            {LINKS.map((group) => (
              <div key={group.title}>
                <h2 className="font-display text-base font-bold text-white">{group.title}</h2>
                <ul className="mt-3 text-base text-[#C2CBC6]">
                  {group.items.map((item) => (
                    <li key={item.route}>
                      <a
                        href={localPath(item.route)}
                        onClick={(e) => go(e, item.route)}
                        className="inline-block py-1.5 transition-colors hover:text-[#3FE0A3]"
                      >
                        {item.label}
                      </a>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </div>
        <div className="mt-16 flex flex-col gap-2 text-sm text-[#A3AEA8] sm:flex-row sm:justify-between">
          <p>© {new Date().getFullYear()} Flipus</p>
          <p>{t('Voiture 3D : vicent091036 (CC BY 4.0)')}</p>
        </div>
      </div>
    </footer>
  );
}
