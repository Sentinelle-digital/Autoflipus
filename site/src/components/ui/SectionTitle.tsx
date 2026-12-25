interface SectionTitleProps {
  title: string;
  text?: string;
}

/** Titre de section, avec une phrase d'introduction à droite sur grand écran. */
export function SectionTitle({ title, text }: SectionTitleProps) {
  return (
    <div className="reveal grid gap-5 lg:grid-cols-12 lg:items-end lg:gap-10">
      <h2 className="font-display text-[clamp(2rem,3.7vw,3.35rem)] font-semibold leading-[1.06] tracking-[-0.035em] lg:col-span-7">
        {title}
      </h2>
      {text ? <p className="max-w-lg text-lg leading-relaxed opacity-75 lg:col-span-5">{text}</p> : null}
    </div>
  );
}
