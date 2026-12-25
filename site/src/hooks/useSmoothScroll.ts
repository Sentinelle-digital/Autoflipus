import { useEffect } from 'react';
import Lenis from 'lenis';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';

gsap.registerPlugin(ScrollTrigger);

/**
 * Initialise Lenis en synchronisation avec GSAP ScrollTrigger tout en respectant
 * prefers-reduced-motion et en garantissant un nettoyage propre au démontage.
 */
export function useSmoothScroll(routeKey: string) {
  useEffect(() => {
    const prefersReducedMotion = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;

    if (prefersReducedMotion) {
      ScrollTrigger.refresh();
      return;
    }

    const lenis = new Lenis({
      duration: 1.05,
      easing: (t) => Math.min(1, 1.001 - Math.pow(2, -10 * t)),
      orientation: 'vertical',
      smoothWheel: true,
      touchMultiplier: 1.5,
    });

    lenis.on('scroll', ScrollTrigger.update);

    const raf = (time: number) => {
      lenis.raf(time * 1000);
    };

    gsap.ticker.add(raf);
    gsap.ticker.lagSmoothing(0);

    // Exposer une méthode de défilement propre pour la navigation interne
    (window as Window & { __afLenis?: Lenis }).__afLenis = lenis;

    ScrollTrigger.refresh();

    return () => {
      gsap.ticker.remove(raf);
      lenis.destroy();
      delete (window as Window & { __afLenis?: Lenis }).__afLenis;
    };
  }, [routeKey]);
}

/** Arrête le défilement fluide et renvoie la fonction qui le relance. */
export function pauseSmoothScroll(): () => void {
  const lenis = (window as Window & { __afLenis?: Lenis }).__afLenis;
  lenis?.stop();
  return () => lenis?.start();
}

export function scrollToTarget(target: string) {
  const lenis = (window as Window & { __afLenis?: Lenis }).__afLenis;
  if (lenis) {
    lenis.scrollTo(target, { offset: -72, duration: 1.0 });
    return;
  }
  const el = document.querySelector(target);
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
}
