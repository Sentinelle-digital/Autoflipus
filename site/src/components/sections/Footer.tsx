import { localPath, t } from '../../lib/i18n';
import { lazy, useState } from 'react';
import { WORDMARK, WORDMARK_DESCENT, WORDMARK_HEIGHT, WORDMARK_WIDTH } from '../../data/wordmark';
import type { AppRoute } from '../navigation/Header';
import { Lazy3D } from '../three/Lazy3D';

const FooterScene3D = lazy(() => import('../three/FooterScene3D'));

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
  const [scene, setScene] = useState(false);
  const go = (e: React.MouseEvent<HTMLAnchorElement>, route: AppRoute) => {
    e.preventDefault();
    onNavigate(route);
  };

  return (
    <footer className="relative overflow-hidden bg-[#070908] pt-20">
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
      </div>

      <div className="relative mt-8 h-[180px] sm:h-[250px] lg:h-[310px]">
        {/* Le nom reste affiché quand la 3D ne démarre pas. */}
        <svg
          aria-hidden="true"
          viewBox={`0 0 ${WORDMARK_WIDTH} ${WORDMARK_HEIGHT + WORDMARK_DESCENT}`}
          className={`absolute inset-x-0 top-1/2 mx-auto w-[62%] max-w-[460px] -translate-y-1/2 transition-opacity duration-1000 ${
            scene ? 'opacity-0' : ''
          }`}
        >
          <defs>
            <linearGradient id="af-wordmark" x1="0" y1="1" x2="0" y2="0">
              <stop offset="0" stopColor="#3FE0A3" stopOpacity="0.15" />
              <stop offset="1" stopColor="#3FE0A3" stopOpacity="0.75" />
            </linearGradient>
          </defs>
          <g transform={`translate(0 ${WORDMARK_HEIGHT}) scale(1 -1)`} fill="url(#af-wordmark)">
            {WORDMARK.map(({ id, path }) => (
              <path key={id} d={path} fill={id === 'leaf' ? '#3FE0A3' : undefined} />
            ))}
          </g>
        </svg>
        <Lazy3D
          className={`pointer-events-none absolute inset-0 transition-opacity duration-1000 ${
            scene ? 'opacity-100' : 'opacity-0'
          }`}
        >
          <FooterScene3D onReady={setScene} />
        </Lazy3D>
      </div>

      <div className="mx-auto flex max-w-[1380px] flex-col gap-2 px-5 pb-8 pt-4 text-sm text-[#A3AEA8] sm:flex-row sm:justify-between sm:px-8 lg:px-10">
        <p>© {new Date().getFullYear()} Flipus</p>
        <p>{t('Voiture 3D : vicent091036 (CC BY 4.0)')}</p>
      </div>
    </footer>
  );
}
