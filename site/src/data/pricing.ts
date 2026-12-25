import { t } from '../lib/i18n';
export interface PricingPlan {
  id: 'free' | 'pro' | 'business';
  name: string;
  price: string;
  per?: string;
  pitch: string;
  features: string[];
  soon?: boolean;
  offer?: string;
}

export const PRICING_PLANS: PricingPlan[] = [
  {
    id: 'free',
    name: t('Gratuit'),
    price: '0 €',
    pitch: t('Pour faire vos premières affaires.'),
    features: [
      t('5 recherches par jour'),
      t('5 voitures en stock'),
      t('1 recherche enregistrée'),
      t('Calcul de marge et radar anti-arnaque'),
      t('Vérification des plaques néerlandaises'),
    ],
  },
  {
    id: 'pro',
    name: 'Pro',
    price: '19,99 €',
    per: t('par mois'),
    pitch: t('Pour acheter et revendre toute l’année.'),
    offer: t('14 jours offerts'),
    features: [
      t('Recherches et résultats illimités'),
      t('Stock illimité'),
      t('Recherches surveillées automatiquement sur votre téléphone'),
      t('Tout ce qu’il y a dans Gratuit'),
    ],
  },
  {
    id: 'business',
    name: 'Business',
    price: '49,99 €',
    per: t('par mois'),
    pitch: t('Pour travailler à plusieurs.'),
    features: [t('Plusieurs comptes'), t('Un stock partagé avec l’équipe'), t('Tout ce qu’il y a dans Pro')],
    soon: true,
  },
];

export const PRICING_COMPARISON: { feature: string; free: string; pro: string }[] = [
  { feature: t('Recherches par jour'), free: '5', pro: t('Illimitées') },
  { feature: t('Résultats par recherche'), free: '10', pro: t('Illimités') },
  { feature: t('Voitures en stock'), free: '5', pro: t('Illimitées') },
  { feature: t('Surveillance des recherches'), free: t('Non'), pro: t('Toutes les 15 min au mieux') },
  { feature: t('Neuf pays européens'), free: t('Oui'), pro: t('Oui') },
  { feature: t('Calcul de marge'), free: t('Oui'), pro: t('Oui') },
  { feature: t('Radar anti-arnaque'), free: t('Oui'), pro: t('Oui') },
  { feature: t('Vérification des plaques néerlandaises'), free: t('Oui'), pro: t('Oui') },
];
