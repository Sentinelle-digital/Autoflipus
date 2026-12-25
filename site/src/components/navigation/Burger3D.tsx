const FACES = ['front', 'back', 'top', 'bottom', 'left', 'right'];

/** Trois barres de métal en volume, qui pivotent et se croisent à l'ouverture. */
export function Burger3D({ open }: { open: boolean }) {
  return (
    <span aria-hidden="true" className={`burger ${open ? 'is-open' : ''}`}>
      <span className="burger-body">
        {[1, 2, 3].map((n) => (
          <span key={n} className={`burger-bar burger-bar-${n}`}>
            {FACES.map((face) => (
              <span key={face} className={`burger-face burger-${face}`} />
            ))}
          </span>
        ))}
      </span>
    </span>
  );
}
