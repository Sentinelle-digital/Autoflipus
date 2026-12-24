export type PricePublicationStatus =
  | 'validated'
  | 'indicative'
  | 'launch_hypothesis'
  | 'uncommercialized';

export type FeatureAvailability = 'available' | 'planned' | 'upcoming';

export interface PlanFeatureItem {
  label: string;
  detail?: string;
  availability: FeatureAvailability;
}

export interface PricingPlan {
  id: 'free' | 'pro' | 'business';
  name: string;
  tagline: string;
  priceStatus: PricePublicationStatus;
  /** Contrôle explicite de l'affichage public des prix non définitivement validés */
  publicPriceApproved: boolean;
  priceDisplay: {
    monthly: string;
    annual?: string;
    launchHypothesis?: string;
    periodNote: string;
  };
  statusLabel: string;
  recommended: boolean;
  ctaLabel: string;
  ctaAction: 'download' | 'notify' | 'contact';
  summaryNote: string;
  features: PlanFeatureItem[];
}

export interface ComparisonRow {
  category: string;
  feature: string;
  free: string;
  pro: string;
  business: string;
  caveat?: string;
}

/**
 * Configuration centralisée et contrôlée des tarifs Flipus.
 * Règle produit : tant que `PRICING_PUBLICATION_CONFIG.validatedPublicCheckout`
 * reste false, aucun sélecteur mensuel/annuel commercial n'est présenté comme tarif définitif,
 * et aucun faux paiement n'est déclenché.
 */
export const PRICING_PUBLICATION_CONFIG = {
  /** Passer à true uniquement lorsque les prix publics Pro / Business sont officiellement validés */
  validatedPublicPrices: false,
  /** Passer à true uniquement lorsqu'un vrai prestataire de paiement (ex. Google Play Billing) est intégré */
  liveBillingIntegrated: false,
  publicationBannerTitle: 'État de publication tarifaire contrôlé',
  publicationBannerText:
    'L’offre Gratuit constitue le socle accessible. Les tarifs Pro et Business présentés ci-dessous sont des hypothèses documentées et indicatives, en cours de validation avant ouverture commerciale définitive. Aucun paiement en ligne n’est actif sur cette page.',
} as const;

export const PRICING_PLANS: PricingPlan[] = [
  {
    id: 'free',
    name: 'Gratuit',
    tagline: 'Pour structurer vos premières analyses et piloter votre activité locale.',
    priceStatus: 'validated',
    publicPriceApproved: true,
    priceDisplay: {
      monthly: '0 €',
      periodNote: 'Prix validé · sans abonnement',
    },
    statusLabel: 'Socle disponible',
    recommended: false,
    ctaLabel: 'Découvrir l’application',
    ctaAction: 'download',
    summaryNote: 'Accès au socle local sans engagement ni carte bancaire.',
    features: [
      { label: 'Socle local de l’application Android', availability: 'available' },
      { label: 'Gestion locale de stock et dossiers', availability: 'available' },
      { label: 'Calculateur de marge et scénarios', availability: 'available' },
      { label: 'Radar anti-arnaque et checklists', availability: 'available' },
      {
        label: 'Sourcing multi-marchés',
        detail: 'Selon la disponibilité des sources accessibles',
        availability: 'available',
      },
      { label: '2 analyses IA par jour', availability: 'available' },
      {
        label: '5 recherches par jour',
        detail: '10 résultats visibles par recherche',
        availability: 'available',
      },
      { label: '5 véhicules en stock', availability: 'available' },
      { label: '1 recherche sauvegardée', availability: 'available' },
      { label: 'Export CSV local de votre portefeuille', availability: 'available' },
    ],
  },
  {
    id: 'pro',
    name: 'Pro',
    tagline: 'Pour les professionnels et indépendants actifs en sourcing européen.',
    priceStatus: 'launch_hypothesis',
    publicPriceApproved: false,
    priceDisplay: {
      monthly: '49,99 € / mois',
      periodNote: 'Tarifs documentés · à valider avant commercialisation',
    },
    statusLabel: 'Tarification à valider',
    recommended: true,
    ctaLabel: 'Être informé du lancement',
    ctaAction: 'notify',
    summaryNote:
      'Inclut le socle Gratuit avec veille serveur et capacité élargie. Les plafonds anti-abus d’analyses IA restent à définir.',
    features: [
      { label: 'Tout le socle de l’offre Gratuit', availability: 'available' },
      {
        label: 'Alertes serveur push (FCM)',
        detail: 'Soumis aux conditions de plan et d’infrastructure actives',
        availability: 'planned',
      },
      { label: 'Recherches sauvegardées illimitées', availability: 'planned' },
      {
        label: 'Analyses IA étendues',
        detail: 'Limites anti-abus à définir (usage réellement illimité non garanti)',
        availability: 'planned',
      },
      { label: 'Fonctionnalités Pro associées au copilote', availability: 'planned' },
      { label: 'Suivi de veille multi-marchés priorisé', availability: 'planned' },
    ],
  },
  {
    id: 'business',
    name: 'Business',
    tagline: 'Pour les structures souhaitant collaborer à plusieurs utilisateurs.',
    priceStatus: 'indicative',
    publicPriceApproved: false,
    priceDisplay: {
      monthly: '99,99 € / mois',
      periodNote: 'Prix indicatif · offre non encore commercialisée',
    },
    statusLabel: 'À venir · Non disponible',
    recommended: false,
    ctaLabel: 'Contacter l’équipe',
    ctaAction: 'contact',
    summaryNote:
      'Le multi-comptes et le travail d’équipe ne sont pas encore implémentés. Présenté à titre de perspective produit.',
    features: [
      { label: 'Base fonctionnelle de l’offre Pro', availability: 'upcoming' },
      {
        label: 'Multi-comptes utilisateurs',
        detail: 'En préparation, non disponible actuellement',
        availability: 'upcoming',
      },
      {
        label: 'Travail collaboratif en équipe',
        detail: 'Partage de dossiers et suivi centralisé à venir',
        availability: 'upcoming',
      },
      {
        label: 'Gestion des droits et accès par profil',
        detail: 'En étude technique',
        availability: 'upcoming',
      },
    ],
  },
];

export const PRICING_COMPARISON: ComparisonRow[] = [
  {
    category: 'Socle & Gestion',
    feature: 'Application Android native & gestion locale',
    free: 'Inclus',
    pro: 'Inclus',
    business: 'Inclus (à venir)',
  },
  {
    category: 'Socle & Gestion',
    feature: 'Calcul de marge & scénarios de revente',
    free: 'Inclus',
    pro: 'Inclus',
    business: 'Inclus (à venir)',
  },
  {
    category: 'Socle & Gestion',
    feature: 'Radar anti-arnaque & checklist',
    free: 'Inclus',
    pro: 'Inclus',
    business: 'Inclus (à venir)',
    caveat: 'Outil d’aide à la vigilance, ne constitue pas une garantie.',
  },
  {
    category: 'Sourcing & Veille',
    feature: 'Sourcing multi-marchés (BE, NL, LU, FR, DE, ES)',
    free: 'Selon sources',
    pro: 'Selon sources',
    business: 'Selon sources',
    caveat: 'Dépend de l’accessibilité réelle des portails externes.',
  },
  {
    category: 'Sourcing & Veille',
    feature: 'Recherches sauvegardées',
    free: '1 maximum',
    pro: 'Illimitées (prévu)',
    business: 'Illimitées (à venir)',
  },
  {
    category: 'Sourcing & Veille',
    feature: 'Alertes serveur Firebase Cloud Messaging (FCM)',
    free: 'Non inclus',
    pro: 'Inclus (prévu)',
    business: 'Inclus (à venir)',
  },
  {
    category: 'Intelligence Artificielle',
    feature: 'Analyses IA (extraction, négociation, aide)',
    free: '2 / jour',
    pro: 'Quota élargi*',
    business: 'Quota équipe*',
    caveat: '*Plafonds anti-abus en cours de définition avant lancement.',
  },
  {
    category: 'Pilotage & Équipe',
    feature: 'Portefeuille stock, dépenses, notes & export CSV',
    free: 'Local',
    pro: 'Inclus (prévu)',
    business: 'Inclus (à venir)',
  },
  {
    category: 'Pilotage & Équipe',
    feature: 'Multi-comptes & collaboration en équipe',
    free: 'Non inclus',
    pro: 'Non inclus',
    business: 'En préparation',
    caveat: 'Fonctionnalité non encore implémentée.',
  },
];

export const PRICING_FAQ = [
  {
    question: 'Pourquoi les prix Pro et Business portent-ils la mention « à valider » ?',
    answer:
      'Par souci de transparence, nous distinguons l’offre Gratuit validée des hypothèses tarifaires documentées pour Pro (49,99 €/mois indicatif) et Business (99,99 €/mois indicatif). Aucun prélèvement ni checkout n’est activé sur le site tant que la grille commerciale définitive n’est pas confirmée.',
  },
  {
    question: 'L’analyse IA de l’offre Pro sera-t-elle vraiment illimitée ?',
    answer:
      'Non, nous préférons être explicites : le catalogue actuel ne dispose pas encore d’un plafond anti-abus finalisé permettant de promettre un usage sans réserve. Des limites techniques raisonnables seront précisées avant toute souscription.',
  },
  {
    question: 'Puis-je déjà commander l’offre Business pour mon équipe ?',
    answer:
      'Pas encore. La gestion multi-comptes et le travail collaboratif en équipe ne sont pas encore implémentés. Vous pouvez contacter l’équipe pour exprimer votre besoin et être prévenu de son ouverture.',
  },
  {
    question: 'Comment fonctionne le paiement actuellement ?',
    answer:
      'Aucun moyen de paiement réel (Stripe ou Google Play Billing) n’est connecté sur cette vitrine de lancement. Les boutons d’action permettent de découvrir l’application, de demander à être informé du lancement ou de contacter l’équipe.',
  },
];
