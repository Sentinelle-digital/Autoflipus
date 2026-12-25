import { useEffect, useState, type RefObject } from 'react';

/** Devient vrai une fois la page chargée et l'élément proche de l'écran. */
export function useNearViewport(ref: RefObject<HTMLElement | null>): boolean {
  const [near, setNear] = useState(false);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    let timer = 0;
    const start = () => {
      timer = window.setTimeout(() => setNear(true), 250);
    };
    const io = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        io.disconnect();
        if (document.readyState === 'complete') start();
        else window.addEventListener('load', start, { once: true });
      },
      { rootMargin: '500px 0px' }
    );
    io.observe(el);
    return () => {
      io.disconnect();
      window.clearTimeout(timer);
      window.removeEventListener('load', start);
    };
  }, [ref]);

  return near;
}
