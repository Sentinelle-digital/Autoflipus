export interface PricingPlan {
  id: 'free' | 'pro' | 'business';
  name: string;
  price: string;
  per?: string;
  pitch: string;
  features: string[];
  soon?: boolean;
}

export const PRICING_PLANS: PricingPlan[] = [
  {
    id: 'free',
    name: 'Gratuit',
    price: '0 €',
    pitch: 'Pour faire vos premières affaires.',
    features: [
      '5 recherches par jour',
      '2 analyses IA par jour',
      '5 voitures en stock',
      '1 recherche enregistrée',
      'Calcul de marge et radar anti-arnaque',
    ],
  },
  {
    id: 'pro',
    name: 'Pro',
    price: '19,99 €',
    per: 'par mois',
    pitch: 'Pour acheter et revendre toute l’année.',
    features: [
      'Recherches et résultats illimités',
      'Analyses IA illimitées',
      'Stock illimité',
      'Recherches surveillées automatiquement sur votre téléphone',
      'Tout ce qu’il y a dans Gratuit',
    ],
  },
  {
    id: 'business',
    name: 'Business',
    price: '49,99 €',
    per: 'par mois',
    pitch: 'Pour travailler à plusieurs.',
    features: ['Plusieurs comptes', 'Un stock partagé avec l’équipe', 'Tout ce qu’il y a dans Pro'],
    soon: true,
  },
];

export const PRICING_COMPARISON: { feature: string; free: string; pro: string }[] = [
  { feature: 'Recherches par jour', free: '5', pro: 'Illimitées' },
  { feature: 'Résultats par recherche', free: '10', pro: 'Illimités' },
  { feature: 'Analyses IA par jour', free: '2', pro: 'Illimitées' },
  { feature: 'Voitures en stock', free: '5', pro: 'Illimitées' },
  { feature: 'Surveillance des recherches', free: 'Non', pro: 'Toutes les 15 min au mieux' },
  { feature: 'Six pays européens', free: 'Oui', pro: 'Oui' },
  { feature: 'Calcul de marge', free: 'Oui', pro: 'Oui' },
  { feature: 'Radar anti-arnaque', free: 'Oui', pro: 'Oui' },
];
