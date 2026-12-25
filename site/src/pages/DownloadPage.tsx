import { t } from '../lib/i18n';
import { Download } from 'lucide-react';
import { ASSETS } from '../data/assets';
import { APK_FACTS, APK_URL } from '../data/android';
import { WEB_APP_URL } from '../data/webApp';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';

const STEPS = [
  {
    title: t('Téléchargez le fichier'),
    text: t('Ouvrez cette page sur votre téléphone et appuyez sur le bouton. Si le navigateur vous demande de confirmer, acceptez le fichier Flipus.apk.'),
  },
  {
    title: t('Autorisez votre navigateur'),
    text: t('Ouvrez Flipus.apk. Android demande l’autorisation d’installer une application venue de votre navigateur : appuyez sur Paramètres, activez-la, puis revenez en arrière.'),
  },
  {
    title: t('Laissez Play Protect vérifier'),
    text: t('Appuyez sur Installer. Si Google Play Protect propose d’analyser l’application, acceptez. S’il la signale comme dangereuse, arrêtez l’installation.'),
  },
  {
    title: t('Créez votre compte'),
    text: t('Ouvrez Flipus et inscrivez-vous avec votre e-mail ou Google. Dès que votre adresse est confirmée, vos 14 jours de Pro commencent. Vous pouvez ensuite retirer l’autorisation donnée à votre navigateur.'),
  },
];

const NOTES = [
  {
    title: t('Vous avez un Samsung ?'),
    text: t('Le « Bloqueur automatique » peut refuser les applications hors Play Store. Il se trouve dans Paramètres, Sécurité et confidentialité. Si vous le désactivez pour installer Flipus, réactivez-le juste après.'),
  },
  {
    title: t('Les mises à jour'),
    text: t('L’application vous prévient quand une nouvelle version est prête. Téléchargez-la et installez-la par-dessus l’ancienne, sans la désinstaller.'),
  },
  {
    title: t('Hors du Play Store'),
    text: t('Flipus se télécharge sur flipus.be, pas sur le Play Store. Ne l’installez pas depuis un autre site. L’application est réservée aux personnes de 18 ans et plus.'),
  },
];

function DownloadButton({ className = '' }: { className?: string }) {
  return (
    <a href={APK_URL} className={`btn-main ${className}`}>
      <Download className="h-5 w-5" />
      <span>{t('Télécharger Flipus')}</span>
    </a>
  );
}

export function DownloadPage() {
  return (
    <>
      <PageHeaderBlock
        title={t('Flipus sur votre Android.')}
        subtitle={t('Quatre étapes, quelques minutes, et vous cherchez votre première affaire.')}
        image={ASSETS.ctaHorizon}
      />
      <section className="bg-[#EFF1EC] py-16 text-[#0B0F0D] sm:py-24">
        <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
          <div className="flex flex-wrap items-center gap-x-6 gap-y-4">
            <DownloadButton />
            <p className="text-base font-semibold text-[#47524C]">{APK_FACTS}</p>
          </div>
          <p className="mt-6 text-lg text-[#47524C]">
            {t('Sur iPhone ou sur ordinateur, rien à installer :')}{' '}
            <a href={WEB_APP_URL} className="font-semibold text-[#0B7A52] underline underline-offset-4">
              {t('ouvrez la version web')}
            </a>
          </p>
          <ol className="mt-12 grid border-t border-[#0B0F0D] sm:grid-cols-2 sm:gap-x-12">
            {STEPS.map((step, i) => (
              <li key={step.title} className="flex gap-6 border-b border-[#0B0F0D]/15 py-8">
                <span className="font-display w-8 shrink-0 text-3xl font-semibold leading-none text-[#5A655F]">{i + 1}</span>
                <div>
                  <h2 className="font-display text-2xl font-semibold">{step.title}</h2>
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
            <div key={note.title} className="border-t border-white/25 pt-6">
              <h2 className="font-display text-2xl font-semibold text-white">{note.title}</h2>
              <p className="mt-3 text-lg leading-relaxed text-[#C2CBC6]">{note.text}</p>
            </div>
          ))}
        </div>
      </section>
    </>
  );
}
