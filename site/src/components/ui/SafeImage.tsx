import { useState } from 'react';
import { Car } from 'lucide-react';

interface SafeImageProps {
  src: string;
  alt: string;
  className?: string;
  fallbackTitle?: string;
  loading?: 'lazy' | 'eager';
}

/**
 * Composant image résilient garantissant l'absence de cadre cassé si un visuel échoue au chargement.
 */
export function SafeImage({
  src,
  alt,
  className = '',
  fallbackTitle,
  loading = 'lazy',
}: SafeImageProps) {
  const [failed, setFailed] = useState(false);

  if (failed) {
    return (
      <div
        role="img"
        aria-label={alt}
        className={`flex flex-col items-center justify-center bg-[#111613] text-[#7F8A84] ${className}`}
      >
        <Car className="h-8 w-8 text-[#3FE0A3]/70 mb-2" strokeWidth={1.5} />
        {fallbackTitle ? (
          <span className="text-xs text-[#B2BBB6] px-4 text-center">
            {fallbackTitle}
          </span>
        ) : null}
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={alt}
      loading={loading}
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={className}
    />
  );
}
