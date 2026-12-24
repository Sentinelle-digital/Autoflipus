export interface FaqItem {
  id: string;
  question: string;
  answer: string;
}

export const FAQ_ITEMS: FaqItem[] = [
  {
    id: 'what-is',
    question: 'Qu’est-ce que Flipus ?',
    answer:
      'Flipus est un copilote intelligent d’achat-revente automobile conçu sur Android natif (Kotlin, Jetpack Compose, Material 3), appuyé par Firebase, un backend Python FastAPI et des capacités IA Gemini. Il centralise la recherche d’opportunités, l’analyse de rentabilité, la vigilance anti-arnaque, la négociation multilingue, les repères d’importation et la gestion de stock.',
  },
  {
    id: 'countries',
    question: 'Quels pays sont couverts ?',
    answer:
      'Six marchés européens sont couverts : la Belgique (BE), les Pays-Bas (NL), le Luxembourg (LU), la France (FR), l’Allemagne (DE) et l’Espagne (ES). La disponibilité des annonces et des portails dépend des sources accessibles au moment de votre consultation.',
  },
  {
    id: 'vehicles',
    question: 'Quels véhicules sont pris en charge ?',
    answer:
      'La plateforme s’adapte aux véhicules de tourisme et modèles professionnels couramment traités en achat-revente (citadines, compactes, berlines, breaks, SUV, coupés, thermiques, hybrides ou électriques), dès lors que les caractéristiques essentielles sont présentes ou saisies manuellement.',
  },
  {
    id: 'profitability',
    question: 'Comment fonctionne l’analyse de rentabilité ?',
    answer:
      'À partir du prix d’achat, des frais estimés d’importation et de préparation ainsi que de la revente envisagée, Flipus structure trois scénarios (prudent, réaliste, ambitieux), déduit la marge nette, calcule un prix cible et propose un plafond d’achat pour vous aider à rester discipliné en négociation.',
  },
  {
    id: 'anti-scam',
    question: 'Comment fonctionne le radar anti-arnaque ?',
    answer:
      'Il croise les informations disponibles de l’annonce avec des règles de vigilance et des checklists structurées (cohérence prix, kilométrage, documents, points techniques à contrôler). Il s’agit d’un outil d’aide à la vérification qui ne constitue jamais une garantie contre les arnaques.',
  },
  {
    id: 'alerts',
    question: 'Comment fonctionnent les alertes ?',
    answer:
      'Vous pouvez sauvegarder vos recherches et organiser une veille ciblée. Les alertes serveur automatisées via Firebase Cloud Messaging (FCM) sont prévues dans l’offre Pro sous réserve de disponibilité du plan et des conditions techniques correspondantes. L’import depuis WhatsApp ou Facebook fonctionne par partage ou collage manuel, sans lecture automatique de vos conversations privées.',
  },
  {
    id: 'stock',
    question: 'Peut-on gérer son stock ?',
    answer:
      'Oui. L’espace Stock et CRM permet de suivre vos véhicules par statut, d’enregistrer vos dépenses, transactions, notes et documents, de visualiser votre portefeuille et d’exporter vos données au format CSV.',
  },
  {
    id: 'free-plan',
    question: 'Comment fonctionne l’offre Gratuit ?',
    answer:
      'L’offre Gratuit (0 €) donne accès au socle local de l’application : gestion locale, calcul de marge, radar anti-arnaque, sourcing selon les sources disponibles, 2 analyses IA et 5 recherches par jour, 1 recherche sauvegardée et 5 véhicules en stock. Elle n’inclut pas les alertes serveur Pro.',
  },
  {
    id: 'pro-plan',
    question: 'Qu’apporte Pro ?',
    answer:
      'L’offre Pro (tarification documentée en cours de validation : 49,99 €/mois à titre indicatif) vise à ajouter les alertes serveur FCM, les recherches sauvegardées illimitées et des analyses IA étendues avec des limites anti-abus qui restent à préciser.',
  },
  {
    id: 'business',
    question: 'Business est-il déjà disponible ?',
    answer:
      'Non. L’offre Business (99,99 €/mois à titre indicatif) prévoit le multi-comptes et le travail en équipe, mais ces fonctionnalités ne sont pas encore implémentées. Elle n’est donc pas commercialisée aujourd’hui.',
  },
  {
    id: 'access',
    question: 'Comment accéder à l’application ?',
    answer:
      'Flipus est développé comme application Android native. Le lien officiel de téléchargement sera communiqué via les canaux officiels (Google Play / page de lancement) dès ouverture publique. En attendant, vous pouvez demander à être averti ou consulter le dépôt technique de référence.',
  },
];
