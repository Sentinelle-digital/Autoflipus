import { ASSETS } from '../../data/assets';
import { t } from '../../lib/i18n';
import { SafeImage } from '../ui/SafeImage';
import { SectionTitle } from '../ui/SectionTitle';

const CHAPTERS = [
  {
    title: t('Trouver'),
    text: t('Vous tapez un modèle une fois. Flipus cherche dans neuf pays et affiche la marge estimée à côté du prix demandé.'),
    points: [
      t('Prix, année, kilométrage, carburant et boîte'),
      t('Voitures, motos, utilitaires et camping-cars'),
      t('Distance depuis votre ville avec « Près de moi »'),
      t('Groupes Facebook belges conseillés, à ajouter en un geste'),
    ],
    image: ASSETS.demoHatch,
    alt: t('Compacte sportive grise dans un showroom'),
  },
  {
    title: t('Vérifier'),
    text: t('Un acompte versé trop vite coûte plus cher qu’une mauvaise voiture. Le radar relit l’annonce avant vous.'),
    points: [
      t('Prix anormalement bas pour le modèle'),
      t('Demande de paiement à distance'),
      t('Papiers et kilométrage à réclamer'),
      t('Plaque néerlandaise contrôlée au registre officiel'),
    ],
    image: ASSETS.demoTouring,
    alt: t('Break noir sous la pluie, de nuit'),
  },
  {
    title: t('Négocier'),
    text: t('Vous partez avec un prix cible et un prix à ne pas dépasser. Le message au vendeur est déjà écrit.'),
    points: [
      t('Message en français, néerlandais, allemand ou espagnol'),
      t('Prix à proposer et plafond d’achat'),
      t('Transport, import et préparation déjà comptés'),
      t('Vous relisez et vous envoyez vous-même'),
    ],
    image: ASSETS.demoSuv,
    alt: t('SUV gris dans un garage en béton'),
  },
  {
    title: t('Gérer'),
    text: t('Une fois la voiture achetée, chaque dépense entre dans son dossier. Votre vraie marge reste à jour.'),
    points: [
      t('Achats, dépenses et ventes par voiture'),
      t('Étapes, de la négociation à la vente'),
      t('Documents et notes au même endroit'),
      t('Le même stock sur le téléphone et sur le web'),
    ],
    image: ASSETS.heroCoupe,
    alt: t('Coupé de sport noir dans un garage en béton'),
  },
];

export function HomeWork() {
  return (
    <section className="bg-[#0C0F0D] py-20 sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('Tout le travail, de l’annonce à la revente.')}
          text={t('Fini les onglets, le tableur et les calculs sur un coin de papier.')}
        />
        <div className="mt-12 sm:mt-16">
          {CHAPTERS.map((chapter) => (
            <article
              key={chapter.title}
              className="reveal grid gap-6 border-t border-white/9 py-9 md:grid-cols-12 md:items-center md:gap-10 lg:py-12"
            >
              <div className="overflow-hidden rounded-[14px] md:col-span-5 lg:col-span-4">
                <SafeImage src={chapter.image} alt={chapter.alt} className="aspect-[16/10] w-full object-cover" />
              </div>
              <div className="md:col-span-7 lg:col-span-4">
                <h3 className="font-display text-3xl font-semibold tracking-[-0.03em] text-white lg:text-4xl">{chapter.title}</h3>
                <p className="mt-4 text-lg leading-relaxed text-[#B2BBB6]">{chapter.text}</p>
              </div>
              <ul className="text-base text-[#D5DCD8] md:col-span-12 md:grid md:grid-cols-2 md:gap-x-10 lg:col-span-4 lg:block">
                {chapter.points.map((point) => (
                  <li key={point} className="border-b border-white/9 py-3 lg:last:border-b-0">{point}</li>
                ))}
              </ul>
            </article>
          ))}
        </div>
      </div>
    </section>
  );
}
