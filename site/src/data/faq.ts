import { ANDROID_OPEN } from './android';

export interface FaqItem {
  id: string;
  question: string;
  answer: string;
}

export const FAQ_ITEMS: FaqItem[] = [
  {
    id: 'what-is',
    question: 'Qu’est-ce que Flipus ?',
    answer:
      'Une application pour acheter et revendre des voitures. Elle cherche les annonces dans six pays, calcule votre marge avec tous les frais, vous aide à repérer les annonces douteuses et suit votre stock.',
  },
  {
    id: 'access',
    question: ANDROID_OPEN ? 'Comment installer Flipus ?' : 'Quand pourrai-je l’utiliser ?',
    answer: ANDROID_OPEN
      ? 'Sur un téléphone Android, ouvrez la page Télécharger et suivez les quatre étapes. Flipus n’est pas sur le Play Store, ni sur iPhone.'
      : 'Le téléchargement est fermé pour le moment.',
  },
  {
    id: 'countries',
    question: 'Dans quels pays cherche Flipus ?',
    answer:
      'En Belgique, aux Pays-Bas, au Luxembourg, en France, en Allemagne et en Espagne. Les annonces affichées dépendent des sites disponibles au moment de votre recherche.',
  },
  {
    id: 'profitability',
    question: 'Comment la marge est-elle calculée ?',
    answer:
      'Flipus part du prix de revente estimé, puis retire le prix d’achat, le transport, l’import et la préparation. Vous voyez le résultat selon trois scénarios, et le prix d’achat à ne pas dépasser.',
  },
  {
    id: 'anti-scam',
    question: 'Le radar anti-arnaque me protège-t-il à 100 % ?',
    answer:
      'Non, aucun outil ne le peut. Il repère les signes suspects et vous donne la liste des points à contrôler. La vérification de la voiture et des papiers reste indispensable.',
  },
  {
    id: 'private-messages',
    question: 'Flipus lit-il mes messages WhatsApp ou Facebook ?',
    answer:
      'Non. Si une annonce vous intéresse, vous collez son texte dans l’application. Flipus ne lit rien d’autre.',
  },
  {
    id: 'free-plan',
    question: 'Que contient la formule Gratuit ?',
    answer:
      '5 recherches par jour, 5 voitures en stock, 1 recherche enregistrée, le calcul de marge et le radar anti-arnaque.',
  },
  {
    id: 'pro-trial',
    question: 'Comment marche l’essai de Pro ?',
    answer:
      'Chaque nouveau compte reçoit 14 jours de Pro complet, une fois par personne, dès que l’adresse e-mail est confirmée. Tant que l’abonnement n’est pas en vente, l’essai continue. L’application vous prévient au moins 7 jours avant la vraie fin. Ensuite, vous repassez en Gratuit et vos données restent.',
  },
  {
    id: 'pro-charge',
    question: 'Vais-je être débité après l’essai ?',
    answer:
      'Non. L’essai se fait sans carte. Rien n’est débité tant que vous n’avez pas vous-même donné une carte et accepté l’abonnement.',
  },
  {
    id: 'pro-plan',
    question: 'Que m’apporte Pro ?',
    answer:
      'Pour 19,99 € par mois, vous n’avez plus de limite sur les recherches, les résultats et le stock. Vos recherches sont aussi surveillées automatiquement sur votre téléphone. L’abonnement n’est pas encore en vente : vous pouvez le réserver dans l’application, page Compte, sans carte et sans engagement.',
  },
  {
    id: 'business',
    question: 'Et la formule Business ?',
    answer:
      'Elle n’est pas encore ouverte. Elle coûtera 49,99 € par mois et servira à travailler à plusieurs avec un stock partagé.',
  },
];
