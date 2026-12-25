import type { ReactNode } from 'react';

export function Group({ title, text, children }: { title: string; text?: string; children: ReactNode }) {
  return (
    <section>
      <h2 className="text-xl font-semibold">{title}</h2>
      {text && <p className="mt-1 text-mist">{text}</p>}
      <div className="panel mt-4 divide-y divide-line">{children}</div>
    </section>
  );
}

/** One setting: what it is on the left, what to do with it on the right. */
export function Row({ title, text, children }: { title: string; text?: ReactNode; children?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3 p-5">
      <div className="min-w-0 flex-1 basis-56">
        <p className="font-medium">{title}</p>
        {text && <p className="mt-0.5 text-sm break-words text-mist">{text}</p>}
      </div>
      {children}
    </div>
  );
}
