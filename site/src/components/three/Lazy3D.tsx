import { Component, Suspense, useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import { useNearViewport } from '../../hooks/useNearViewport';
import { canUse3D } from '../../lib/webgl';

/** Passé ce délai, l'image fixe prend la place de la 3D pour de bon. */
const GIVE_UP_MS = 12_000;

/** Un fichier 3D qui ne se charge pas ne doit jamais casser la page. */
class Guard extends Component<{ children: ReactNode; onError: () => void }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() {
    return { failed: true };
  }
  componentDidCatch() {
    this.props.onError();
  }
  render() {
    return this.state.failed ? null : this.props.children;
  }
}

interface Lazy3DProps {
  /** Reçoit la fonction à appeler : vrai à la première image, faux en cas d'échec. */
  scene: (onReady: (ready: boolean) => void) => ReactNode;
  /** Montré seulement si la 3D ne peut pas tourner, jamais pendant son chargement. */
  fallback?: ReactNode;
  className: string;
  /** Démarre sans attendre la fin du chargement de la page. */
  eager?: boolean;
}

/**
 * Scène 3D décorative. Pendant le chargement, le fond de la page reste vide,
 * puis la scène apparaît en fondu. L'image fixe ne la précède jamais.
 */
export function Lazy3D({ scene, fallback, className, eager = false }: Lazy3DProps) {
  const ref = useRef<HTMLDivElement>(null);
  const near = useNearViewport(ref, eager);
  const [state, setState] = useState<'waiting' | 'on' | 'off'>(() => (canUse3D() ? 'waiting' : 'off'));

  // Une fois l'image fixe affichée, on n'en change plus.
  const onReady = useCallback(
    (ready: boolean) => setState((now) => (now === 'off' || !ready ? 'off' : 'on')),
    []
  );

  useEffect(() => {
    if (!near || state !== 'waiting') return;
    const timer = window.setTimeout(() => onReady(false), GIVE_UP_MS);
    return () => window.clearTimeout(timer);
  }, [near, state, onReady]);

  return (
    <div ref={ref} aria-hidden="true" className={className}>
      {state === 'off' ? (
        fallback
      ) : near ? (
        <div className={`absolute inset-0 transition-opacity duration-[1200ms] ${state === 'on' ? '' : 'opacity-0'}`}>
          <Guard onError={() => onReady(false)}>
            <Suspense fallback={null}>{scene(onReady)}</Suspense>
          </Guard>
        </div>
      ) : null}
    </div>
  );
}
