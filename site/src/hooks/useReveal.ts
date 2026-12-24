import { useEffect } from 'react';

/** Fades `.reveal` elements in the first time they enter the screen. */
export function useReveal(key: string) {
  useEffect(() => {
    const items = document.querySelectorAll<HTMLElement>('.reveal:not(.is-in)');
    const io = new IntersectionObserver(
      (entries) => {
        for (const e of entries) {
          if (!e.isIntersecting) continue;
          e.target.classList.add('is-in');
          io.unobserve(e.target);
        }
      },
      { rootMargin: '0px 0px -8% 0px' }
    );
    items.forEach((el) => io.observe(el));
    return () => io.disconnect();
  }, [key]);
}
