import { t } from '../../lib/i18n';

const AUDIENCES = [
  {
    title: t('Vous êtes marchand'),
    body: t('Trouvez vos prochaines voitures plus vite et gardez l’œil sur la marge de chaque véhicule.'),
  },
  {
    title: t('Vous importez'),
    body: t('Comptez le transport, les taxes et les papiers avant de verser un acompte.'),
  },
  {
    title: t('Vous débutez'),
    body: t('Fixez votre prix maximum et suivez une liste de contrôle claire à chaque achat.'),
  },
];

export function AudienceSection() {
  return (
    <section className="bg-[#EFF1EC] py-16 text-[#0B0F0D] sm:py-24">
      <div className="wrap grid gap-10 md:grid-cols-3">
        {AUDIENCES.map((item) => (
          <div key={item.title} className="reveal border-t border-[#0B0F0D] pt-6">
            <h2 className="font-display text-2xl font-semibold tracking-[-0.03em]">{item.title}</h2>
            <p className="mt-3 text-lg leading-relaxed text-[#38423D]">{item.body}</p>
          </div>
        ))}
      </div>
    </section>
  );
}
