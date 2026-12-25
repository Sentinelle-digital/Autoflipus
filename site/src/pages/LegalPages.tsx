import { t } from '../lib/i18n';
import type { AppRoute } from '../components/navigation/Header';

type LegalRoute = '/contact' | '/confidentialite' | '/mentions-legales' | '/conditions';

const PAGES: Record<LegalRoute, { title: string; sections: { title?: string; text: string }[] }> = {
  '/contact': {
    title: t('Contact'),
    sections: [
      {
        text: t('Écrivez-nous à contact@flipus.be. Pour les réponses les plus demandées, voyez aussi la page Questions.'),
      },
    ],
  },
  '/confidentialite': {
    title: t('Confidentialité'),
    sections: [
      {
        title: t('Le responsable'),
        text: t('Nordine Bouklil est responsable des données traitées par ce site et par l’application Flipus. Contact : contact@flipus.be.'),
      },
      {
        title: t('Ce que ce site collecte'),
        text: t('Ce site n’a ni compte, ni formulaire, ni cookie publicitaire, ni outil de mesure d’audience. Vous pouvez le visiter sans donner d’informations personnelles.'),
      },
      {
        title: t('Hébergement'),
        text: t('Le site est hébergé par Cloudflare, qui traite des données techniques comme l’adresse IP pour afficher les pages et les protéger.'),
      },
      {
        title: t('L’application : votre compte'),
        text: t('Pour créer un compte, Flipus utilise votre adresse e-mail, et votre nom si vous passez par Google. Votre stock, vos notes, vos frais et vos recherches enregistrées sont liés à ce compte. Ils sont conservés avec Firebase, un service de Google, dans un centre de données en Europe.'),
      },
      {
        title: t('L’application : recherches et alertes'),
        text: t('Votre téléphone consulte directement les sites d’annonces, qui voient donc votre adresse IP. Si vous utilisez les alertes rapides, votre recherche et l’identifiant de notification de votre téléphone sont envoyés à notre serveur, hébergé par Fly.io à Francfort. Si vous vérifiez une plaque néerlandaise, votre téléphone envoie cette plaque au registre officiel néerlandais (RDW), et rien d’autre.'),
      },
      {
        title: t('L’application : votre position'),
        text: t('La fonction « Près de moi » est facultative, et vous pouvez taper votre ville au lieu de donner votre position. Si vous touchez « Utiliser ma position », Android vous demande l’autorisation de lire votre position approximative. Flipus la lit une seule fois à ce moment-là, l’arrondit à environ un kilomètre et la garde sur votre téléphone. Elle ne nous est jamais envoyée. Elle est effacée quand vous vous déconnectez ou quand vous choisissez « Ne plus filtrer par distance ».'),
      },
      {
        title: t('La version web : app.flipus.be'),
        text: t('Elle utilise le même compte et les mêmes données que l’application Android. Quand vous cherchez une voiture, votre recherche est envoyée à notre serveur, hébergé par Fly.io à Francfort, qui lit les sites d’annonces à votre place. Les photos des annonces s’affichent depuis ces sites, qui voient donc votre adresse IP. Si vous vérifiez une plaque néerlandaise, votre navigateur l’envoie directement au registre officiel néerlandais (RDW). Si vous utilisez « Près de moi », votre position reste dans votre navigateur et n’est jamais envoyée.'),
      },
      {
        title: t('La version web : alertes sur ordinateur'),
        text: t('Ces alertes sont facultatives et coupées au départ. Si vous les activez, notre serveur garde un identifiant de notification de votre navigateur, fourni par Firebase Cloud Messaging, un service de Google, et la langue choisie. Ils sont effacés quand vous coupez les alertes, quand vous vous déconnectez ou quand vous supprimez votre compte. Votre navigateur garde aussi la liste des annonces déjà signalées, pour ne pas vous prévenir deux fois.'),
      },
      {
        title: t('Pourquoi ces données'),
        text: t('Elles servent à faire fonctionner l’application et à la protéger contre les abus. Elles ne sont ni vendues, ni utilisées pour la publicité. Elles sont gardées tant que votre compte existe, sauf l’empreinte décrite ci-dessous.'),
      },
      {
        title: t('L’essai et la réservation de Pro'),
        text: t('Pour offrir l’essai une seule fois par personne, notre serveur garde une empreinte de votre adresse e-mail : un code calculé à partir de l’adresse, qui ne l’affiche pas. Cette empreinte est conservée même après la suppression du compte. Si vous réservez Pro, la réservation est effacée avec votre compte. Si vous envoyez une demande de rétractation, elle est conservée pour pouvoir la traiter.'),
      },
      {
        title: t('Vos messages privés'),
        text: t('Flipus ne lit pas vos conversations WhatsApp ou Facebook. Vous choisissez les annonces à coller ou à partager. Si vous ouvrez un groupe dans l’application avec votre compte, elle relève les annonces affichées à l’écran. Elle n’ouvre aucun groupe toute seule et ne publie rien.'),
      },
      {
        title: t('Vos droits'),
        text: t('Vous pouvez demander à voir, corriger, récupérer ou effacer vos données, ou supprimer votre compte. La suppression se fait dans l’application, onglet Compte. Vous pouvez aussi tout demander à contact@flipus.be depuis l’adresse de votre compte. Nous répondons dans un délai d’un mois. Vous pouvez aussi vous adresser à l’Autorité de protection des données, en Belgique.'),
      },
    ],
  },
  '/mentions-legales': {
    title: t('Mentions légales'),
    sections: [
      {
        title: t('Le site'),
        text: t('Flipus est une application gratuite, sur Android et sur le web. Contact : contact@flipus.be. Aucune société n’est encore créée, et rien n’est vendu sur ce site. L’identité et les coordonnées de l’éditeur seront publiées ici avant toute vente.'),
      },
      {
        title: t('Hébergement'),
        text: t('Cloudflare, Inc., 101 Townsend Street, San Francisco, CA 94107, États-Unis (cloudflare.com).'),
      },
      {
        title: t('Marques et images'),
        text: t('Les marques automobiles citées appartiennent à leurs propriétaires. Flipus n’est lié à aucun constructeur. Le modèle 3D de voiture est de vicent091036, sous licence CC BY 4.0.'),
      },
    ],
  },
  '/conditions': {
    title: t('Conditions d’utilisation'),
    sections: [
      {
        title: t('Des exemples'),
        text: t('Les annonces, les prix, les marges et les messages montrés sur ce site sont des exemples. Ils ne correspondent pas à des voitures en vente.'),
      },
      {
        title: t('Une aide, pas une garantie'),
        text: t('Flipus aide à décider. Il ne garantit ni une marge, ni l’absence d’arnaque ou de défaut caché. Les règles de TVA, de douane et d’immatriculation changent : vérifiez-les auprès des autorités avant d’acheter.'),
      },
      {
        title: t('Tarifs'),
        text: t('La formule Gratuit ne coûte rien. Chaque nouveau compte reçoit 14 jours de Pro, une fois par personne et sans carte. Tant que l’abonnement n’est pas en vente, l’essai continue, et sa vraie fin est annoncée dans l’application au moins 7 jours avant. Les prix de Pro et Business sont annoncés à l’avance. Aucun abonnement n’est encore en vente et aucun paiement n’est possible sur ce site.'),
      },
    ],
  },
};

interface LegalPagesProps {
  route: LegalRoute;
  onNavigate: (route: AppRoute) => void;
}

export function LegalPages({ route, onNavigate }: LegalPagesProps) {
  const page = PAGES[route];
  return (
    <article className="min-h-[80vh] bg-[#070908] pb-28 pt-40 sm:pt-48">
      <div className="mx-auto max-w-3xl px-5 sm:px-8">
        <h1 className="font-display text-[clamp(2.5rem,5.6vw,4.5rem)] font-semibold leading-none tracking-[-0.045em] text-white">
          {page.title}
        </h1>
        <div className="mt-12 space-y-10">
          {page.sections.map((s) => (
            <section key={s.title ?? s.text}>
              {s.title ? (
                <h2 className="mb-3 font-display text-2xl font-semibold text-white">{s.title}</h2>
              ) : null}
              <p className="text-lg leading-relaxed text-[#C2CBC6]">{s.text}</p>
            </section>
          ))}
        </div>
        {route === '/contact' ? (
          <button type="button" onClick={() => onNavigate('/faq')} className="btn-main mt-10">{t('Lire les questions')}</button>
        ) : null}
      </div>
    </article>
  );
}
