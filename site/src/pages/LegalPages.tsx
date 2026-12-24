import type { AppRoute } from '../components/navigation/Header';

type LegalRoute = '/contact' | '/confidentialite' | '/mentions-legales' | '/conditions';

const PAGES: Record<LegalRoute, { title: string; sections: { title?: string; text: string }[] }> = {
  '/contact': {
    title: 'Contact',
    sections: [
      {
        text: 'Écrivez-nous à contact@flipus.be. Pour les réponses les plus demandées, voyez aussi la page Questions.',
      },
    ],
  },
  '/confidentialite': {
    title: 'Confidentialité',
    sections: [
      {
        title: 'Ce que ce site collecte',
        text: 'Ce site n’a ni compte, ni formulaire, ni cookie publicitaire, ni outil de mesure d’audience. Vous pouvez le visiter sans donner d’informations personnelles.',
      },
      {
        title: 'Hébergement',
        text: 'Le site est hébergé par Cloudflare, qui traite des données techniques comme l’adresse IP pour afficher les pages et les protéger.',
      },
      {
        title: 'L’application : votre compte',
        text: 'Pour créer un compte, Flipus utilise votre adresse e-mail, et votre nom si vous passez par Google. Votre stock, vos notes, vos frais et vos recherches enregistrées sont liés à ce compte. Ils sont conservés avec Firebase, un service de Google, dans un centre de données en Europe.',
      },
      {
        title: 'L’application : l’assistant IA',
        text: 'Quand vous lancez une analyse, le texte ou la capture de l’annonce est envoyé à Google, dont l’IA prépare la réponse. Des annonces trouvées par vos recherches lui sont aussi envoyées pour écarter les fausses. N’y ajoutez pas d’informations privées.',
      },
      {
        title: 'L’application : recherches et alertes',
        text: 'Votre téléphone consulte directement les sites d’annonces, qui voient donc votre adresse IP. Si vous utilisez les alertes rapides, votre recherche et l’identifiant de notification de votre téléphone sont envoyés à notre serveur, hébergé par Fly.io à Francfort.',
      },
      {
        title: 'Pourquoi ces données',
        text: 'Elles servent à faire fonctionner l’application et à la protéger contre les abus. Elles ne sont ni vendues, ni utilisées pour la publicité. Elles sont gardées tant que votre compte existe.',
      },
      {
        title: 'Vos messages privés',
        text: 'Vous choisissez les annonces à partager ou à coller. Flipus ne lit pas vos conversations WhatsApp ou Facebook.',
      },
      {
        title: 'Vos droits',
        text: 'Vous pouvez demander à voir, corriger, récupérer ou effacer vos données, ou supprimer votre compte, en écrivant à contact@flipus.be depuis l’adresse de votre compte. Nous répondons dans un délai d’un mois. Vous pouvez aussi vous adresser à l’Autorité de protection des données, en Belgique.',
      },
    ],
  },
  '/mentions-legales': {
    title: 'Mentions légales',
    sections: [
      {
        title: 'Le site',
        text: 'Flipus est un projet d’application en développement. Contact : contact@flipus.be. Aucune société n’est encore créée, et rien n’est vendu sur ce site. L’identité et les coordonnées de l’éditeur seront publiées ici avant toute vente.',
      },
      {
        title: 'Hébergement',
        text: 'Cloudflare, Inc., 101 Townsend Street, San Francisco, CA 94107, États-Unis (cloudflare.com).',
      },
      {
        title: 'Marques et images',
        text: 'Les marques automobiles citées appartiennent à leurs propriétaires. Flipus n’est lié à aucun constructeur. Le modèle 3D de voiture est de vicent091036, sous licence CC BY 4.0.',
      },
    ],
  },
  '/conditions': {
    title: 'Conditions d’utilisation',
    sections: [
      {
        title: 'Des exemples',
        text: 'Les annonces, les prix, les marges et les messages montrés sur ce site sont des exemples. Ils ne correspondent pas à des voitures en vente.',
      },
      {
        title: 'Une aide, pas une garantie',
        text: 'Flipus aide à décider. Il ne garantit ni une marge, ni l’absence d’arnaque ou de défaut caché. Les règles de TVA, de douane et d’immatriculation changent : vérifiez-les auprès des autorités avant d’acheter.',
      },
      {
        title: 'Tarifs',
        text: 'Les tarifs affichés sont ceux prévus au lancement. Aucun abonnement n’est encore en vente et aucun paiement n’est possible sur ce site.',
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
        <h1 className="font-display text-[clamp(2.5rem,5.6vw,4.5rem)] font-bold leading-none tracking-[-0.045em] text-white">
          {page.title}
        </h1>
        <div className="mt-12 space-y-10">
          {page.sections.map((s) => (
            <section key={s.title ?? s.text}>
              {s.title ? (
                <h2 className="mb-3 font-display text-2xl font-bold text-white">{s.title}</h2>
              ) : null}
              <p className="text-lg leading-relaxed text-[#C2CBC6]">{s.text}</p>
            </section>
          ))}
        </div>
        {route === '/contact' ? (
          <button type="button" onClick={() => onNavigate('/faq')} className="btn-main mt-10">
            Lire les questions
          </button>
        ) : null}
      </div>
    </article>
  );
}
