import { Loader2, X } from 'lucide-react';
import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { errorText } from '../lib/errors';
import { formatNumber, parseAmount } from '../lib/format';
import { t } from '../lib/i18n';

export const Spinner = () => <Loader2 className="size-5 animate-spin" aria-hidden />;

export function PageTitle({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <h1 className="text-3xl font-semibold md:text-4xl">{title}</h1>
      {children}
    </header>
  );
}

/** The Google photo of the account, else the first letter of the name. */
export function Avatar({ name, photoUrl, large }: { name: string; photoUrl?: string; large?: boolean }) {
  const [failed, setFailed] = useState(false);
  return (
    <span className={`grid shrink-0 place-items-center overflow-hidden rounded-[0.625rem] bg-raised font-display font-semibold uppercase ${large ? 'size-18 text-3xl' : 'size-10'}`} aria-hidden>
      {photoUrl?.startsWith('https://') && !failed
        ? <img src={photoUrl} alt="" referrerPolicy="no-referrer" onError={() => setFailed(true)} className="size-full object-cover" />
        : name.trim().charAt(0)}
    </span>
  );
}

export function Switch({ label, on, disabled, onChange }: { label: string; on: boolean; disabled?: boolean; onChange: () => void }) {
  return (
    <button
      type="button" role="switch" aria-checked={on} aria-label={label} disabled={disabled} onClick={onChange}
      className={`flex h-8 w-14 shrink-0 items-center rounded-full p-1 transition-colors disabled:opacity-50 ${on ? 'justify-end bg-mojito' : 'bg-white/15'}`}
    >
      <span className="size-6 rounded-full bg-obsidian" />
    </button>
  );
}

export function Notice({ tone = 'info', children }: { tone?: 'info' | 'error'; children: ReactNode }) {
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={`rounded-[0.625rem] border px-4 py-3 text-[0.95rem] ${
        tone === 'error' ? 'border-coral/35 bg-coral/10 text-coral' : 'border-line bg-white/4 text-mist'
      }`}
    >
      {children}
    </div>
  );
}

export function Empty({ icon, title, text, children }: { icon: ReactNode; title: string; text: string; children?: ReactNode }) {
  return (
    <div className="panel flex flex-col items-center px-6 py-14 text-center">
      <span className="mb-4 text-muted">{icon}</span>
      <h2 className="text-xl font-bold">{title}</h2>
      <p className="mt-2 max-w-md text-mist">{text}</p>
      {children && <div className="mt-6">{children}</div>}
    </div>
  );
}

export function Field({ label, children }: { label: string; children: (id: string) => ReactNode }) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-mist">{label}</label>
      {children(id)}
    </div>
  );
}

/**
 * Whole number with thousands separators; `plain` for a year. Saves when the person leaves the
 * field, or at each key with `live`.
 */
export function NumberField({ label, value, unit, plain, live, onSave }: {
  label: string;
  value: number | undefined;
  unit?: string;
  plain?: boolean;
  live?: boolean;
  onSave: (value: number | undefined) => void;
}) {
  const show = (n: number | undefined) => (n ? (plain ? String(n) : formatNumber(n)) : '');
  const [text, setText] = useState(show(value));
  const [editing, setEditing] = useState(false);
  useEffect(() => {
    if (!editing) setText(show(value));
  }, [value, editing]);
  const save = () => {
    const next = parseAmount(text);
    setText(show(next));
    if ((next || undefined) !== (value || undefined)) onSave(next);
  };
  return (
    <Field label={unit ? `${label} (${unit})` : label}>
      {(id) => (
        <input
          id={id}
          className="field tabular-nums"
          inputMode="numeric"
          autoComplete="off"
          value={text}
          onFocus={() => setEditing(true)}
          onChange={(event) => {
            setText(event.target.value);
            if (live) onSave(parseAmount(event.target.value));
          }}
          onBlur={() => {
            setEditing(false);
            save();
          }}
          onKeyDown={(event) => event.key === 'Enter' && save()}
        />
      )}
    </Field>
  );
}

/** Panel from the right on a computer, full screen on a phone. */
export function Drawer({ title, onClose, children, footer }: {
  title: string;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current!;
    dialog.showModal();
    document.documentElement.style.overflow = 'hidden';
    return () => {
      document.documentElement.style.overflow = '';
      dialog.close();
    };
  }, []);
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClick={(event) => event.target === ref.current && onClose()}
      className="slide m-0 ml-auto h-dvh max-h-none w-full max-w-none border-line bg-obsidian text-ivory backdrop:bg-black/65 backdrop:backdrop-blur-sm md:max-w-xl md:border-l"
    >
      <div className="flex h-full flex-col">
        <header className="flex items-center justify-between gap-4 border-b border-line px-5 py-3">
          <h2 className="truncate text-lg font-bold">{title}</h2>
          <button type="button" className="grid size-11 shrink-0 place-items-center rounded-full hover:bg-white/8" onClick={onClose} aria-label={t('Fermer')}>
            <X className="size-5" />
          </button>
        </header>
        <div className="flex-1 overflow-y-auto px-5 py-5">{children}</div>
        {footer && <footer className="flex gap-2 border-t border-line px-4 *:min-w-0 *:px-3! py-4 pb-[max(1rem,env(safe-area-inset-bottom))]">{footer}</footer>}
      </div>
    </dialog>
  );
}

/** Runs one action at a time and keeps its error text for the screen. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  async function run(action: () => Promise<unknown>): Promise<boolean> {
    setBusy(true);
    setError(undefined);
    try {
      await action();
      return true;
    } catch (failure) {
      setError(errorText(failure));
      return false;
    } finally {
      setBusy(false);
    }
  }
  return { busy, error, run };
}

/** 2ememain, 2dehands and Marktplaats serve the same photo in several sizes; 86 is the large one. */
export const largePhoto = (url?: string) => url?.replace(/(rule=ecg_[a-z_]+(?:\$|%24)_)\d+/i, '$186');

export function CarPhoto({ url, large, className = '' }: { url?: string; large?: boolean; className?: string }) {
  const best = large ? largePhoto(url) : url;
  const [failed, setFailed] = useState<string[]>([]);
  const shown = [best, url].find((source) => source?.startsWith('https://') && !failed.includes(source));
  return (
    <div className={`grid place-items-center overflow-hidden bg-raised ${className}`}>
      {shown ? (
        <img src={shown} alt="" loading="lazy" referrerPolicy="no-referrer" onError={() => setFailed([...failed, shown])} className="size-full object-cover" />
      ) : (
        <svg viewBox="0 0 64 28" className="w-1/3 max-w-24 text-white/15" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" aria-hidden>
          <path d="M4 20v-5l9-3 8-8h18l10 8 9 2 2 6h-5M20 20h22M4 20h6" />
          <circle cx="15" cy="20" r="5" />
          <circle cx="49" cy="20" r="5" />
        </svg>
      )}
    </div>
  );
}
