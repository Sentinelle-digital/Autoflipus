import { LANG, setLang, type Lang } from '../lib/i18n';

const LANGUAGES: [Lang, string][] = [['fr', 'Français'], ['nl', 'Nederlands']];

export function LanguageSwitch() {
  return (
    <div className="flex gap-2">
      {LANGUAGES.map(([lang, name]) => (
        <button key={lang} type="button" lang={lang} className="chip" aria-pressed={lang === LANG} onClick={() => lang !== LANG && setLang(lang)}>
          {name}
        </button>
      ))}
    </div>
  );
}
