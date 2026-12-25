import { Component, Suspense, useRef, type ReactNode } from 'react';
import { useNearViewport } from '../../hooks/useNearViewport';
import { canUse3D } from '../../lib/webgl';

/** Un fichier 3D qui ne se charge pas ne doit jamais casser la page. */
class Silent extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() {
    return { failed: true };
  }
  render() {
    return this.state.failed ? null : this.props.children;
  }
}

/**
 * Monte une scène 3D décorative une fois la page affichée, quand son
 * emplacement approche de l'écran, et seulement si l'appareil suit.
 */
export function Lazy3D({ children, className }: { children: ReactNode; className: string }) {
  const ref = useRef<HTMLDivElement>(null);
  const near = useNearViewport(ref);

  return (
    <div ref={ref} aria-hidden="true" className={className}>
      {near && canUse3D() ? (
        <Silent>
          <Suspense fallback={null}>{children}</Suspense>
        </Silent>
      ) : null}
    </div>
  );
}
