import { t } from '../lib/i18n';
import { ANDROID_OPEN } from './android';

export interface FaqItem {
  id: string;
  question: string;
  answer: string;
}

export const FAQ_ITEMS: FaqItem[] = [
  {
    id: 'what-is',
    question: t('Qu’est-ce que Flipus ?'),
    answer:
      t('Une application pour acheter et revendre des voitures. Elle cherche les annonces dans neuf pays, calcule votre marge avec tous les frais, vous aide à repérer les annonces douteuses et suit votre stock.'),
  },
  {
    id: 'access',
    question: ANDROID_OPEN ? t('Comment installer Flipus ?') : t('Quand pourrai-je l’utiliser ?'),
    answer: ANDROID_OPEN
      ? t('Sur un téléphone Android, ouvrez la page Télécharger et suivez les quatre étapes. Flipus n’est pas sur le Play Store. Sur iPhone ou sur ordinateur, utilisez la version web, sans rien installer : app.flipus.be.')
      : t('Le téléchargement est fermé pour le moment.'),
  },
  {
    id: 'web',
    question: t('Puis-je utiliser Flipus sur ordinateur ou iPhone ?'),
    answer:
      t('Oui, sur app.flipus.be, avec le même compte et le même stock que sur Android. La version web cherche en Belgique et aux Pays-Bas, ou au choix en France, en Allemagne, en Espagne, en Italie, en Autriche ou au Portugal. Les alertes, prévues d’abord pour le téléphone Android, surveillent la Belgique et les Pays-Bas.'),
  },
  {
    id: 'countries',
    question: t('Dans quels pays cherche Flipus ?'),
    answer:
      t('En Belgique, aux Pays-Bas, au Luxembourg, en France, en Allemagne et en Espagne, et aussi en Italie, en Autriche et au Portugal pour acheter. Les annonces affichées dépendent des sites disponibles au moment de votre recherche.'),
  },
  {
    id: 'profitability',
    question: t('Comment la marge est-elle calculée ?'),
    answer:
      t('Flipus part du prix de revente estimé, puis retire le prix d’achat, le transport, l’import et la préparation. Vous voyez le résultat selon trois scénarios, et le prix d’achat à ne pas dépasser.'),
  },
  {
    id: 'anti-scam',
    question: t('Le radar anti-arnaque me protège-t-il à 100 % ?'),
    answer:
      t('Non, aucun outil ne le peut. Il repère les signes suspects et vous donne la liste des points à contrôler. La vérification de la voiture et des papiers reste indispensable.'),
  },
  {
    id: 'dutch-plate',
    question: t('Puis-je vérifier une voiture néerlandaise ?'),
    answer:
      t('Oui, avec sa plaque, dans l’onglet Radar. Flipus lit le registre officiel néerlandais (RDW) : kilométrage logique ou non, contrôle technique, rappels, import ou export. C’est gratuit. Comparez toujours la marque, le modèle et l’année avec l’annonce, car une plaque peut être recopiée d’une autre voiture.'),
  },
  {
    id: 'language',
    question: t('L’application existe-t-elle en néerlandais ?'),
    answer:
      t('Oui. Elle suit la langue de votre téléphone : néerlandais sur un téléphone en néerlandais, français sinon. À partir d’Android 13, vous pouvez aussi choisir la langue de Flipus dans les paramètres du téléphone.'),
  },
  {
    id: 'private-messages',
    question: t('Flipus lit-il mes messages WhatsApp ou Facebook ?'),
    answer:
      t('Non. Vous collez ou partagez une annonce dans l’application. Vous pouvez aussi y ouvrir un groupe avec votre compte : Flipus relève alors les annonces affichées, sans rien publier. Il n’ouvre rien tout seul.'),
  },
  {
    id: 'free-plan',
    question: t('Que contient la formule Gratuit ?'),
    answer:
      t('5 recherches par jour, 5 voitures en stock, 1 recherche enregistrée, le calcul de marge et le radar anti-arnaque.'),
  },
  {
    id: 'pro-trial',
    question: t('Comment marche l’essai de Pro ?'),
    answer:
      t('Chaque nouveau compte reçoit 14 jours de Pro complet, une fois par personne, dès que l’adresse e-mail est confirmée. Tant que l’abonnement n’est pas en vente, l’essai continue. L’application vous prévient au moins 7 jours avant la vraie fin. Ensuite, vous repassez en Gratuit et vos données restent.'),
  },
  {
    id: 'pro-charge',
    question: t('Vais-je être débité après l’essai ?'),
    answer:
      t('Non. L’essai se fait sans carte. Rien n’est débité tant que vous n’avez pas vous-même donné une carte et accepté l’abonnement.'),
  },
  {
    id: 'pro-plan',
    question: t('Que m’apporte Pro ?'),
    answer:
      t('Pour 19,99 € par mois, vous n’avez plus de limite sur les recherches, les résultats et le stock. Vos recherches sont aussi surveillées automatiquement sur votre téléphone. L’abonnement n’est pas encore en vente : vous pouvez le réserver dans l’application, page Compte, sans carte et sans engagement.'),
  },
  {
    id: 'business',
    question: t('Et la formule Business ?'),
    answer:
      t('Elle n’est pas encore ouverte. Elle coûtera 49,99 € par mois et servira à travailler à plusieurs avec un stock partagé.'),
  },
];
