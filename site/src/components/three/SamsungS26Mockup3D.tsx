import { t } from '../../lib/i18n';
import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import {
  SAMSUNG_S26_SCREENS,
  type PhoneScreenTab,
  type PhoneScreenPreset,
} from '../../data/phoneScreen';

interface SamsungS26Mockup3DProps {
  className?: string;
}

function detectSoftwareWebGL(): boolean {
  try {
    const canvas = document.createElement('canvas');
    const gl = canvas.getContext('webgl2') || canvas.getContext('webgl');
    if (!gl) return true;
    const ext = gl.getExtension('WEBGL_debug_renderer_info');
    const param = ext ? ext.UNMASKED_RENDERER_WEBGL : gl.RENDERER;
    const gpu = String(gl.getParameter(param));
    gl.getExtension('WEBGL_lose_context')?.loseContext();
    return /SwiftShader|llvmpipe|softpipe|Software|Basic Render/i.test(gpu);
  } catch {
    return true;
  }
}

function roundRectPath(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

/**
 * Dessine l'interface Flipus sur un canvas 2D haute résolution (utilisé comme texture OLED du S26).
 */
function paintPhoneScreenCanvas(
  canvas: HTMLCanvasElement,
  preset: PhoneScreenPreset
) {
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const W = canvas.width;
  const H = canvas.height;

  // Fond sombre obsidienne
  const bg = ctx.createLinearGradient(0, 0, 0, H);
  bg.addColorStop(0, '#070A09');
  bg.addColorStop(0.5, '#0B100E');
  bg.addColorStop(1, '#070908');
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, W, H);

  // Halo Mojito Night très doux en haut
  const glow = ctx.createRadialGradient(W * 0.85, 90, 20, W * 0.85, 90, 280);
  glow.addColorStop(0, 'rgba(63, 224, 163, 0.22)');
  glow.addColorStop(1, 'rgba(63, 224, 163, 0)');
  ctx.fillStyle = glow;
  ctx.fillRect(0, 0, W, 380);

  // Barre d'état Android discrète + poinçon caméra centré S26
  ctx.fillStyle = '#B2BBB6';
  ctx.font = '600 18px "DM Sans Variable", sans-serif';
  ctx.textAlign = 'left';
  ctx.fillText('09:41', 36, 42);
  ctx.textAlign = 'right';
  ctx.fillText('5G · 92%', W - 36, 42);

  ctx.fillStyle = '#040504';
  ctx.beginPath();
  ctx.arc(W / 2, 34, 11, 0, Math.PI * 2);
  ctx.fill();
  ctx.strokeStyle = 'rgba(255,255,255,0.12)';
  ctx.lineWidth = 1.5;
  ctx.stroke();

  // En-tête application Flipus
  ctx.textAlign = 'left';
  ctx.fillStyle = '#3FE0A3';
  ctx.font = '600 17px "DM Sans Variable", sans-serif';
  ctx.fillText(preset.headerSubtitle, 36, 102);

  ctx.fillStyle = '#F4F5F2';
  ctx.font = '700 38px "Manrope Variable", sans-serif';
  ctx.fillText(preset.headerTitle, 36, 148);

  // Sélecteur visuel d'onglets
  const tabs = [t('Trouver'), t('Calculer'), t('Importer')];
  const tabY = 180;
  const tabW = (W - 72 - 16) / 3;
  tabs.forEach((label, idx) => {
    const tx = 36 + idx * (tabW + 8);
    const active =
      (idx === 0 && preset.id === 'sourcing') ||
      (idx === 1 && preset.id === 'rentabilite') ||
      (idx === 2 && preset.id === 'import');
    roundRectPath(ctx, tx, tabY, tabW, 46, 12);
    ctx.fillStyle = active ? '#0F241C' : '#121714';
    ctx.fill();
    ctx.strokeStyle = active
      ? 'rgba(63, 224, 163, 0.55)'
      : 'rgba(255, 255, 255, 0.08)';
    ctx.lineWidth = 1.5;
    ctx.stroke();

    ctx.fillStyle = active ? '#3FE0A3' : '#9AA59F';
    ctx.font = '600 17px "DM Sans Variable", sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(label, tx + tabW / 2, tabY + 29);
  });

  // Carte principale véhicule / dossier
  roundRectPath(ctx, 36, 252, W - 72, 260, 22);
  ctx.fillStyle = '#111714';
  ctx.fill();
  ctx.strokeStyle = 'rgba(255,255,255,0.10)';
  ctx.lineWidth = 1.5;
  ctx.stroke();

  ctx.textAlign = 'left';
  ctx.fillStyle = '#8F9A94';
  ctx.font = '500 16px "DM Sans Variable", sans-serif';
  ctx.fillText(t('Exemple'), 60, 290);

  ctx.fillStyle = '#F4F5F2';
  ctx.font = '700 28px "Manrope Variable", sans-serif';
  ctx.fillText(preset.vehicleName, 60, 332);

  ctx.fillStyle = '#A3AEA8';
  ctx.font = '400 18px "DM Sans Variable", sans-serif';
  ctx.fillText(preset.vehicleMeta, 60, 362);

  // Ligne séparatrice
  ctx.strokeStyle = 'rgba(255,255,255,0.08)';
  ctx.beginPath();
  ctx.moveTo(60, 392);
  ctx.lineTo(W - 60, 392);
  ctx.stroke();

  // 3 indicateurs clés
  const cols = [
    { l: preset.priceLabel, v: preset.priceValue, c: '#F4F5F2' },
    { l: preset.highlightLabel, v: preset.highlightValue, c: '#3FE0A3' },
    { l: t(preset.riskLabel), v: preset.riskValue, c: '#E6EAE7' },
  ];
  cols.forEach((col, idx) => {
    const cx = 60 + idx * 140;
    ctx.fillStyle = '#7F8A84';
    ctx.font = '400 15px "DM Sans Variable", sans-serif';
    ctx.fillText(col.l, cx, 428);
    ctx.fillStyle = col.c;
    ctx.font = '600 22px "DM Sans Variable", sans-serif';
    ctx.fillText(col.v, cx, 462);
  });

  // Liste structurée de détails
  let rowY = 556;
  ctx.fillStyle = '#8F9A94';
  ctx.font = '500 17px "DM Sans Variable", sans-serif';
  ctx.fillText(t('En un coup d’œil'), 36, rowY - 12);

  preset.rows.forEach((row) => {
    roundRectPath(ctx, 36, rowY + 6, W - 72, 68, 14);
    ctx.fillStyle = '#101513';
    ctx.fill();
    ctx.strokeStyle = 'rgba(255,255,255,0.07)';
    ctx.lineWidth = 1;
    ctx.stroke();

    ctx.textAlign = 'left';
    ctx.fillStyle = '#E6EAE7';
    ctx.font = '500 19px "DM Sans Variable", sans-serif';
    ctx.fillText(row.label, 58, rowY + 47);

    ctx.textAlign = 'right';
    ctx.fillStyle = row.accent ? '#3FE0A3' : '#C7D0CB';
    ctx.font = '600 19px "DM Sans Variable", sans-serif';
    ctx.fillText(row.value, W - 58, rowY + 47);
    rowY += 80;
  });

  // Bouton CTA principal dans l'app
  roundRectPath(ctx, 36, H - 148, W - 72, 68, 16);
  ctx.fillStyle = '#3FE0A3';
  ctx.fill();
  ctx.textAlign = 'center';
  ctx.fillStyle = '#070908';
  ctx.font = '700 21px "Manrope Variable", sans-serif';
  ctx.fillText(preset.actionLabel, W / 2, H - 106);

  // Barre de navigation gestuelle Android
  roundRectPath(ctx, W / 2 - 72, H - 38, 144, 6, 3);
  ctx.fillStyle = 'rgba(255,255,255,0.45)';
  ctx.fill();
}

function buildRoundedPhoneShape(w: number, h: number, r: number): THREE.Shape {
  const s = new THREE.Shape();
  const hw = w / 2;
  const hh = h / 2;
  s.moveTo(-hw + r, -hh);
  s.lineTo(hw - r, -hh);
  s.quadraticCurveTo(hw, -hh, hw, -hh + r);
  s.lineTo(hw, hh - r);
  s.quadraticCurveTo(hw, hh, hw - r, hh);
  s.lineTo(-hw + r, hh);
  s.quadraticCurveTo(-hw, hh, -hw, hh - r);
  s.lineTo(-hw, -hh + r);
  s.quadraticCurveTo(-hw, -hh, -hw + r, -hh);
  return s;
}

export function SamsungS26Mockup3D({ className = '' }: SamsungS26Mockup3DProps) {
  const mountRef = useRef<HTMLDivElement>(null);
  const [activeTab, setActiveTab] = useState<PhoneScreenTab>('sourcing');
  const [webglUnavailable, setWebglUnavailable] = useState(false);
  const screenCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const screenTexRef = useRef<THREE.CanvasTexture | null>(null);
  const preset = SAMSUNG_S26_SCREENS[activeTab];

  // Redessiner l'écran 3D quand l'utilisateur change d'onglet
  useEffect(() => {
    const canvas = screenCanvasRef.current;
    const tex = screenTexRef.current;
    if (!canvas || !tex) return;

    if (preset.screenshotUrl) {
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => {
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
          tex.needsUpdate = true;
        }
      };
      img.onerror = () => {
        paintPhoneScreenCanvas(canvas, preset);
        tex.needsUpdate = true;
      };
      img.src = preset.screenshotUrl;
    } else {
      const paint = () => {
        paintPhoneScreenCanvas(canvas, preset);
        tex.needsUpdate = true;
      };
      paint();
      // The canvas falls back to a system font until the web fonts are ready.
      let current = true;
      Promise.all([
        document.fonts.load('700 28px "Manrope Variable"'),
        document.fonts.load('500 18px "DM Sans Variable"'),
      ]).then(() => {
        if (current) paint();
      });
      return () => {
        current = false;
      };
    }
  }, [preset]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced) {
      setWebglUnavailable(true);
      return;
    }

    const isSoftwareGl = detectSoftwareWebGL();
    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({
        antialias: !isSoftwareGl,
        powerPreference: 'high-performance',
        alpha: true,
      });
    } catch {
      setWebglUnavailable(true);
      return;
    }

    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.15;
    renderer.setPixelRatio(isSoftwareGl ? 1 : Math.min(window.devicePixelRatio, 2));
    renderer.setSize(container.clientWidth, Math.max(container.clientHeight, 1));
    renderer.setClearColor(0x000000, 0);
    container.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    // Cadre serré sur le téléphone (4.29 haut × 2.07 large) pour qu'il paraisse grand et net sur mobile & web
    const getFitCameraZ = (aspect: number) =>
      aspect < 0.65 ? 8.8 : aspect < 0.9 ? 8.2 : 7.6;

    const initialAspect = container.clientWidth / Math.max(container.clientHeight, 1);
    const camera = new THREE.PerspectiveCamera(36, initialAspect, 0.1, 50);
    camera.position.set(0, 0.04, getFitCameraZ(initialAspect));

    const pmrem = new THREE.PMREMGenerator(renderer);
    const envTarget = pmrem.fromScene(new RoomEnvironment(), 0.04);
    scene.environment = envTarget.texture;
    pmrem.dispose();

    const hemi = new THREE.HemisphereLight(0xeef5f2, 0x0a0d0c, 0.9);
    const keyLight = new THREE.DirectionalLight(0xfff5e8, 2.4);
    keyLight.position.set(4, 5, 6);
    const rimLight = new THREE.DirectionalLight(0x3fe0a3, 1.85);
    rimLight.position.set(-4.5, 1.5, -2.5);
    scene.add(hemi, keyLight, rimLight);

    const disposables: {
      geometries: THREE.BufferGeometry[];
      materials: THREE.Material[];
      textures: THREE.Texture[];
    } = { geometries: [], materials: [], textures: [] };

    const phone = new THREE.Group();
    scene.add(phone);

    // Châssis Samsung S26 titane sombre aux bords plats et angles arrondis
    const bodyW = 2.02;
    const bodyH = 4.24;
    const bodyR = 0.24;
    const bodyShape = buildRoundedPhoneShape(bodyW, bodyH, bodyR);
    const chassisGeo = new THREE.ExtrudeGeometry(bodyShape, {
      depth: 0.16,
      bevelEnabled: true,
      bevelThickness: 0.032,
      bevelSize: 0.025,
      bevelSegments: 6,
      curveSegments: 24,
    });
    chassisGeo.center();

    const titaniumMat = new THREE.MeshPhysicalMaterial({
      color: 0x262d2a,
      metalness: 0.94,
      roughness: 0.22,
      clearcoat: 0.65,
      clearcoatRoughness: 0.2,
    });
    const chassisMesh = new THREE.Mesh(chassisGeo, titaniumMat);
    phone.add(chassisMesh);

    // Plaque arrière verre obsidienne mat
    const backShape = buildRoundedPhoneShape(bodyW - 0.06, bodyH - 0.06, bodyR - 0.03);
    const backGeo = new THREE.ShapeGeometry(backShape, 24);
    const backGlassMat = new THREE.MeshPhysicalMaterial({
      color: 0x0f1412,
      metalness: 0.35,
      roughness: 0.48,
      clearcoat: 0.4,
    });
    const backPlate = new THREE.Mesh(backGeo, backGlassMat);
    backPlate.rotation.y = Math.PI;
    backPlate.position.z = -0.114;
    phone.add(backPlate);

    // 3 objectifs arrière verticaux emblématiques style Galaxy S26
    const ringGeo = new THREE.TorusGeometry(0.155, 0.024, 16, 32);
    const lensGeo = new THREE.CylinderGeometry(0.135, 0.135, 0.04, 24);
    lensGeo.rotateX(Math.PI / 2);
    const ringMat = new THREE.MeshStandardMaterial({
      color: 0x8d9792,
      metalness: 0.96,
      roughness: 0.18,
    });
    const lensMat = new THREE.MeshPhysicalMaterial({
      color: 0x080d10,
      metalness: 0.8,
      roughness: 0.05,
      clearcoat: 1.0,
    });

    [1.34, 0.88, 0.42].forEach((ly) => {
      const ring = new THREE.Mesh(ringGeo, ringMat);
      ring.position.set(0.58, ly, -0.128);
      const lens = new THREE.Mesh(lensGeo, lensMat);
      lens.position.set(0.58, ly, -0.125);
      phone.add(ring, lens);
    });

    // Boutons latéraux volume & verrouillage
    const btnGeo = new THREE.BoxGeometry(0.038, 0.46, 0.06);
    const powerGeo = new THREE.BoxGeometry(0.038, 0.28, 0.06);
    const volBtn = new THREE.Mesh(btnGeo, ringMat);
    volBtn.position.set(bodyW / 2 + 0.032, 0.65, 0);
    const powerBtn = new THREE.Mesh(powerGeo, ringMat);
    powerBtn.position.set(bodyW / 2 + 0.032, 0.08, 0);
    phone.add(volBtn, powerBtn);

    // Écran OLED haute résolution via CanvasTexture éditable
    const screenCanvas = document.createElement('canvas');
    screenCanvas.width = 512;
    screenCanvas.height = 1080;
    paintPhoneScreenCanvas(screenCanvas, SAMSUNG_S26_SCREENS.sourcing);
    screenCanvasRef.current = screenCanvas;

    const screenTex = new THREE.CanvasTexture(screenCanvas);
    screenTex.colorSpace = THREE.SRGBColorSpace;
    screenTex.anisotropy = renderer.capabilities.getMaxAnisotropy();
    screenTexRef.current = screenTex;

    const screenShape = buildRoundedPhoneShape(bodyW - 0.14, bodyH - 0.14, bodyR - 0.06);
    const screenGeo = new THREE.ShapeGeometry(screenShape, 24);
    // Remapper proprement les UVs sur [0..1]
    const posAttr = screenGeo.attributes.position;
    const uvs = new Float32Array(posAttr.count * 2);
    const sw = bodyW - 0.14;
    const sh = bodyH - 0.14;
    for (let i = 0; i < posAttr.count; i++) {
      uvs[i * 2] = (posAttr.getX(i) + sw / 2) / sw;
      uvs[i * 2 + 1] = (posAttr.getY(i) + sh / 2) / sh;
    }
    screenGeo.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));

    const screenMat = new THREE.MeshBasicMaterial({ map: screenTex, toneMapped: false });
    const screenMesh = new THREE.Mesh(screenGeo, screenMat);
    screenMesh.position.z = 0.116;
    phone.add(screenMesh);

    // Anneaux lumineux ajustés à la taille du S26 pour ne pas forcer un dézoom excessif
    const haloRingGeo = new THREE.RingGeometry(1.76, 1.785, 96);
    const haloRingMat = new THREE.MeshBasicMaterial({
      color: 0x3fe0a3,
      transparent: true,
      opacity: 0.3,
      side: THREE.DoubleSide,
    });
    const haloRing = new THREE.Mesh(haloRingGeo, haloRingMat);
    haloRing.position.set(0, 0, -0.75);
    scene.add(haloRing);

    const haloRing2Geo = new THREE.RingGeometry(2.04, 2.055, 96);
    const haloRing2Mat = new THREE.MeshBasicMaterial({
      color: 0xffffff,
      transparent: true,
      opacity: 0.11,
      side: THREE.DoubleSide,
    });
    const haloRing2 = new THREE.Mesh(haloRing2Geo, haloRing2Mat);
    haloRing2.position.set(0, 0, -1.1);
    scene.add(haloRing2);

    disposables.geometries.push(
      chassisGeo,
      backGeo,
      ringGeo,
      lensGeo,
      btnGeo,
      powerGeo,
      screenGeo,
      haloRingGeo,
      haloRing2Geo
    );
    disposables.materials.push(
      titaniumMat,
      backGlassMat,
      ringMat,
      lensMat,
      screenMat,
      haloRingMat,
      haloRing2Mat
    );
    disposables.textures.push(screenTex);

    if (!isSoftwareGl) {
      renderer.compile(scene, camera);
    }

    // Interaction glisser/incliner à la souris ou au doigt
    const targetRot = { x: -0.06, y: -0.28 };
    let dragging = false;
    let lastX = 0;
    let lastY = 0;

    const onPointerDown = (e: PointerEvent) => {
      dragging = true;
      lastX = e.clientX;
      lastY = e.clientY;
    };
    const onPointerMove = (e: PointerEvent) => {
      if (dragging) {
        const dx = e.clientX - lastX;
        const dy = e.clientY - lastY;
        lastX = e.clientX;
        lastY = e.clientY;
        targetRot.y = THREE.MathUtils.clamp(targetRot.y + dx * 0.0085, -3.14, 3.14);
        targetRot.x = THREE.MathUtils.clamp(targetRot.x + dy * 0.006, -0.45, 0.45);
      } else {
        const rect = container.getBoundingClientRect();
        if (rect.width === 0 || rect.height === 0) return;
        const nx = (e.clientX - rect.left) / rect.width - 0.5;
        const ny = (e.clientY - rect.top) / rect.height - 0.5;
        targetRot.y = -0.22 + nx * 0.42;
        targetRot.x = -0.04 + ny * 0.16;
      }
    };
    const onPointerUp = () => {
      dragging = false;
    };

    renderer.domElement.style.touchAction = 'pan-y';
    renderer.domElement.style.cursor = 'grab';
    renderer.domElement.addEventListener('pointerdown', onPointerDown);
    window.addEventListener('pointermove', onPointerMove, { passive: true });
    window.addEventListener('pointerup', onPointerUp);

    const onResize = () => {
      if (!container) return;
      const w = container.clientWidth;
      const h = Math.max(container.clientHeight, 1);
      const aspect = w / h;
      camera.aspect = aspect;
      camera.position.z = getFitCameraZ(aspect);
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    };
    window.addEventListener('resize', onResize);

    const onContextLost = (e: Event) => {
      e.preventDefault();
      setWebglUnavailable(true);
    };
    renderer.domElement.addEventListener('webglcontextlost', onContextLost, false);

    let frameId = 0;
    let disposed = false;
    let lastTime = performance.now();
    let elapsed = 0;
    let visible = true;

    const io = new IntersectionObserver(
      (entries) => {
        visible = entries[0]?.isIntersecting ?? true;
      },
      { threshold: 0.05 }
    );
    io.observe(container);

    function afterDraw(cb: () => void) {
      const gl = renderer.getContext() as WebGL2RenderingContext;
      const sync = gl.fenceSync ? gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0) : null;
      gl.flush();
      const poll = () => {
        if (disposed) return;
        const state = sync && gl.getSyncParameter ? gl.getSyncParameter(sync, gl.SYNC_STATUS) : null;
        if (state === gl.UNSIGNALED) {
          frameId = window.setTimeout(poll, 5);
        } else {
          if (sync && gl.deleteSync) gl.deleteSync(sync);
          frameId = window.setTimeout(cb, 80);
        }
      };
      frameId = window.setTimeout(poll, 5);
    }

    const tick = () => {
      if (disposed) return;
      const now = performance.now();
      const dt = Math.min((now - lastTime) / 1000, 0.05);
      lastTime = now;
      elapsed += dt;

      if (visible) {
        const autoSway = dragging ? 0 : Math.sin(elapsed * 0.55) * 0.14;
        phone.rotation.y = THREE.MathUtils.damp(
          phone.rotation.y,
          targetRot.y + autoSway,
          3.4,
          dt
        );
        phone.rotation.x = THREE.MathUtils.damp(phone.rotation.x, targetRot.x, 3.4, dt);
        phone.position.y = Math.sin(elapsed * 1.1) * 0.075;
        haloRing.rotation.z = elapsed * 0.18;
        haloRing2.rotation.z = -elapsed * 0.1;
        renderer.render(scene, camera);
      }

      if (isSoftwareGl) afterDraw(tick);
      else frameId = window.requestAnimationFrame(tick);
    };

    tick();

    return () => {
      disposed = true;
      io.disconnect();
      window.cancelAnimationFrame(frameId);
      window.clearTimeout(frameId);
      renderer.domElement.removeEventListener('pointerdown', onPointerDown);
      window.removeEventListener('pointermove', onPointerMove);
      window.removeEventListener('pointerup', onPointerUp);
      window.removeEventListener('resize', onResize);
      renderer.domElement.removeEventListener('webglcontextlost', onContextLost);

      disposables.geometries.forEach((g) => g.dispose());
      disposables.materials.forEach((m) => m.dispose());
      disposables.textures.forEach((t) => t.dispose());
      envTarget.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
      screenCanvasRef.current = null;
      screenTexRef.current = null;
    };
  }, []);

  return (
    <div className={`flex flex-col items-center w-full ${className}`}>
      <div className="relative -mx-4 sm:mx-0 w-[calc(100%+2rem)] sm:w-full max-w-[700px] h-[500px] sm:h-[600px] lg:h-[670px] flex items-center justify-center">
        {/* Soft bokeh glow seamlessly floating behind the phone with no bounding box */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 rounded-full bg-[radial-gradient(circle_at_50%_48%,rgba(63,224,163,0.22)_0%,rgba(19,46,36,0.2)_38%,transparent_72%)]"
        />

        {webglUnavailable ? (
          <div className="relative z-10 w-[240px] rounded-[34px] border-4 border-[#2F3834] bg-[#0B0F0D] p-4 shadow-2xl">
            <div className="mx-auto mb-3 h-2.5 w-2.5 rounded-full bg-black border border-white/15" />
            <p className="font-mono text-[10px] text-[#3FE0A3]">
              {preset.headerSubtitle}
            </p>
            <p className="mt-1 font-display text-lg font-semibold text-[#F4F5F2]">
              {preset.headerTitle}
            </p>
            <div className="mt-3 rounded-xl border border-white/10 bg-[#111714] p-3">
              <p className="text-xs font-semibold text-[#F4F5F2]">
                {preset.vehicleName}
              </p>
              <p className="text-[10px] text-[#8F9A94] mt-0.5">
                {preset.vehicleMeta}
              </p>
              <div className="mt-3 flex items-baseline justify-between">
                <span className="font-mono text-xs text-[#F4F5F2]">
                  {preset.priceValue}
                </span>
                <span className="font-mono text-xs text-[#3FE0A3]">
                  {preset.highlightValue}
                </span>
              </div>
            </div>
            <div className="mt-3 space-y-1.5">
              {preset.rows.slice(0, 3).map((r) => (
                <div
                  key={r.label}
                  className="flex items-center justify-between rounded-lg bg-[#111613] px-2.5 py-2 text-[10px]"
                >
                  <span className="text-[#C7D0CB]">{r.label}</span>
                  <span className="font-mono text-[#3FE0A3]">{r.value}</span>
                </div>
              ))}
            </div>
            <div className="mt-4 rounded-xl bg-[#3FE0A3] py-2 text-center text-sm font-semibold text-[#070908]">
              {preset.actionLabel}
            </div>
          </div>
        ) : (
          <div ref={mountRef} className="relative z-10 w-full h-full" />
        )}
      </div>

      {/* Sélecteur d'écrans du Samsung S26 */}
      <div className="mt-2 flex flex-wrap items-center justify-center gap-1.5 rounded-full bg-black/30 p-1.5">
        {(Object.keys(SAMSUNG_S26_SCREENS) as PhoneScreenTab[]).map((key) => (
          <button
            key={key}
            type="button"
            onClick={() => setActiveTab(key)}
            className={`rounded-full px-5 py-2.5 text-base font-semibold transition-colors whitespace-nowrap ${
              activeTab === key
                ? 'bg-[#3FE0A3] text-[#070908]'
                : 'text-[#D5DCD8] hover:text-white'
            }`}
          >
            {SAMSUNG_S26_SCREENS[key].tabLabel}
          </button>
        ))}
      </div>

      <p className="mt-2.5 text-sm text-[#7F8A84] text-center">{t('Faites tourner le téléphone')}</p>
    </div>
  );
}
