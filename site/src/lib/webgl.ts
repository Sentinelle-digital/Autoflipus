let cached: boolean | null = null;

/**
 * Vrai si l'appareil peut afficher la 3D sans ralentir la page : WebGL avec une
 * vraie carte graphique, animations acceptées, pas d'économie de données.
 * Sinon les images fixes restent en place.
 */
export function canUse3D(): boolean {
  if (cached === null) cached = detect();
  return cached;
}

function detect(): boolean {
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return false;
  const net = (navigator as Navigator & {
    connection?: { saveData?: boolean; effectiveType?: string };
  }).connection;
  if (net?.saveData || /2g|3g/.test(net?.effectiveType ?? '')) return false;
  try {
    const gl = document.createElement('canvas').getContext('webgl2');
    if (!gl) return false;
    const ext = gl.getExtension('WEBGL_debug_renderer_info');
    const gpu = String(gl.getParameter(ext ? ext.UNMASKED_RENDERER_WEBGL : gl.RENDERER));
    gl.getExtension('WEBGL_lose_context')?.loseContext();
    return !/SwiftShader|llvmpipe|softpipe|Software|Basic Render/i.test(gpu);
  } catch {
    return false;
  }
}
