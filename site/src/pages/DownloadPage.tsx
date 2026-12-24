import { Download } from 'lucide-react';
import { ASSETS } from '../data/assets';
import { APK_FACTS, APK_URL } from '../data/android';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';

const STEPS = [
  {
    title: 'Téléchargez le fichier',
    text: 'Ouvrez cette page sur votre téléphone et appuyez sur le bouton. Si le navigateur vous demande de confirmer, acceptez le fichier Flipus.apk.',
  },
  {
    title: 'Autorisez votre navigateur',
    text: 'Ouvrez Flipus.apk. Android demande l’autorisation d’installer une application venue de votre navigateur : appuyez sur Paramètres, activez-la, puis revenez en arrière.',
  },
  {
    title: 'Laissez Play Protect vérifier',
    text: 'Appuyez sur Installer. Si Google Play Protect propose d’analyser l’application, acceptez. S’il la signale comme dangereuse, arrêtez l’installation.',
  },
  {
    title: 'Créez votre compte',
    text: 'Ouvrez Flipus et inscrivez-vous avec votre e-mail ou Google. Dès que votre adresse est confirmée, vos 14 jours de Pro commencent. Vous pouvez ensuite retirer l’autorisation donnée à votre navigateur.',
  },
];

const NOTES = [
  {
    title: 'Vous avez un Samsung ?',
    text: 'Le « Bloqueur automatique » peut refuser les applications hors Play Store. Il se trouve dans Paramètres, Sécurité et confidentialité. Si vous le désactivez pour installer Flipus, réactivez-le juste après.',
  },
  {
    title: 'Les mises à jour',
    text: 'L’application vous prévient quand une nouvelle version est prête. Téléchargez-la et installez-la par-dessus l’ancienne, sans la désinstaller.',
  },
  {
    title: 'Hors du Play Store',
    text: 'Flipus se télécharge sur flipus.be, pas sur le Play Store. Ne l’installez pas depuis un autre site. L’application est réservée aux personnes de 18 ans et plus.',
  },
];

function DownloadButton({ className = '' }: { className?: string }) {
  return (
    <a href={APK_URL} className={`btn-main ${className}`}>
      <Download className="h-5 w-5" />
      <span>Télécharger Flipus</span>
    </a>
  );
}

export function DownloadPage() {
  return (
    <>
      <PageHeaderBlock
        title="Flipus sur votre Android."
        subtitle="Quatre étapes, quelques minutes, et vous cherchez votre première affaire."
        image={ASSETS.ctaHorizon}
      />
      <section className="bg-[#F1F3EE] py-16 text-[#0B0F0D] sm:py-24">
        <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
          <div className="flex flex-wrap items-center gap-x-6 gap-y-4">
            <DownloadButton />
            <p className="text-base font-semibold text-[#47524C]">{APK_FACTS}</p>
          </div>
          <ol className="mt-12 grid gap-4 sm:grid-cols-2">
            {STEPS.map((step, i) => (
              <li key={step.title} className="flex gap-5 rounded-[28px] bg-white p-6 sm:p-8">
                <span className="font-display text-5xl font-bold leading-none text-[#0E8F61]">{i + 1}</span>
                <div>
                  <h2 className="font-display text-2xl font-bold">{step.title}</h2>
                  <p className="mt-3 text-lg leading-relaxed text-[#47524C]">{step.text}</p>
                </div>
              </li>
            ))}
          </ol>
        </div>
      </section>
      <section className="bg-[#070908] py-16 sm:py-24">
        <div className="mx-auto grid max-w-[1380px] gap-10 px-5 sm:px-8 lg:grid-cols-3 lg:px-10">
          {NOTES.map((note) => (
            <div key={note.title}>
              <h2 className="font-display text-2xl font-bold text-white">{note.title}</h2>
              <p className="mt-3 text-lg leading-relaxed text-[#C2CBC6]">{note.text}</p>
            </div>
          ))}
        </div>
      </section>
    </>
  );
}
