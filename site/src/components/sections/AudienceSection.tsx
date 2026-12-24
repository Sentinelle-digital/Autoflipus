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
    <section className="bg-[#F1F3EE] py-20 text-[#0B0F0D] sm:py-28">
      <div className="mx-auto grid max-w-[1380px] gap-10 px-5 sm:px-8 md:grid-cols-3 lg:px-10">
        {AUDIENCES.map((item) => (
          <div key={item.title} className="reveal border-t-[3px] border-[#0B0F0D] pt-6">
            <h2 className="font-display text-3xl font-bold tracking-[-0.03em]">{item.title}</h2>
            <p className="mt-3 text-base leading-relaxed text-[#47524C]">{item.body}</p>
          </div>
        ))}
      </div>
    </section>
  );
}
