interface TextTabsProps<K extends string> {
  label: string;
  tabs: { key: K; label: string }[];
  active: K;
  onChange: (key: K) => void;
  className?: string;
}

/** Onglets en texte, soulignés, qui défilent sur téléphone. */
export function TextTabs<K extends string>({ label, tabs, active, onChange, className = '' }: TextTabsProps<K>) {
  return (
    <div role="tablist" aria-label={label} className={`tab-row flex gap-7 overflow-x-auto overflow-y-hidden border-b border-white/9 ${className}`}>
      {tabs.map((tab) => (
        <button
          key={tab.key}
          type="button"
          role="tab"
          aria-selected={tab.key === active}
          onClick={() => onChange(tab.key)}
          className={`min-h-[52px] shrink-0 whitespace-nowrap border-b-2 text-base font-semibold transition-colors ${
            tab.key === active ? 'border-white text-white' : 'border-transparent text-[#8F9A94] hover:text-white'
          }`}
        >
          {tab.label}
        </button>
      ))}
    </div>
  );
}
