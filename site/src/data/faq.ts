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
      ? 'Sur un téléphone Android, ouvrez la page Télécharger et suivez les quatre étapes. Flipus n’est pas encore sur le Play Store, ni sur iPhone.'
      : 'Bientôt, sur téléphone Android. Le lien de téléchargement sera affiché sur ce site. En attendant, vous pouvez essayer la démo en ligne.',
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
      'Non. Si une annonce vous intéresse, vous partagez le lien ou vous collez le texte. Flipus ne lit rien d’autre.',
  },
  {
    id: 'free-plan',
    question: 'Que contient la formule Gratuit ?',
    answer:
      '5 recherches et 2 analyses IA par jour, 5 voitures en stock, 1 recherche enregistrée, le calcul de marge et le radar anti-arnaque.',
  },
  {
    id: 'pro-plan',
    question: 'Que m’apporte Pro ?',
    answer:
      'Pour 19,99 € par mois, vous n’avez plus de limite sur les recherches, les résultats, les analyses IA et le stock. Vos recherches sont aussi surveillées automatiquement sur votre téléphone. L’abonnement n’est pas encore en vente.',
  },
  {
    id: 'business',
    question: 'Et la formule Business ?',
    answer:
      'Elle arrivera plus tard, à 49,99 € par mois, pour travailler à plusieurs avec un stock partagé.',
  },
];
