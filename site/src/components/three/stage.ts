import * as THREE from 'three';
import { MENU_EVENT, isMenuOpen } from '../../lib/menu';

export interface Stage {
  renderer: THREE.WebGLRenderer;
  scene: THREE.Scene;
  camera: THREE.PerspectiveCamera;
  /** Position du pointeur, lissée, de -1 à 1. Reste à 0 sur écran tactile. */
  pointer: { x: number; y: number };
  start: (frame: (dt: number, elapsed: number) => void) => void;
  dispose: () => void;
}

interface StageOptions {
  container: HTMLElement;
  fov: number;
  onResize: (width: number, height: number) => void;
  /** Scène du menu : la seule qui tourne quand il est ouvert. */
  inMenu?: boolean;
  /** L'appareil ne suit pas, même en basse définition. */
  onTooSlow: () => void;
}

const TARGET_MS = 24;
const TOO_SLOW_MS = 55;

/**
 * Rendu, boucle et nettoyage communs aux scènes du site. La boucle s'arrête
 * hors de l'écran et la définition baisse seule quand les images tardent.
 */
export function createStage({ container, fov, onResize, onTooSlow, inMenu = false }: StageOptions): Stage {
  const touch = window.matchMedia('(pointer: coarse)').matches;
  const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.setClearColor(0x000000, 0);
  renderer.domElement.style.display = 'block';
  container.appendChild(renderer.domElement);

  let ratio = Math.min(window.devicePixelRatio, touch ? 1.5 : 1.75);
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(fov, 1, 0.1, 80);

  const resize = () => {
    const w = container.clientWidth;
    const h = Math.max(container.clientHeight, 1);
    renderer.setPixelRatio(ratio);
    renderer.setSize(w, h);
    camera.aspect = w / h;
    onResize(w, h);
    camera.updateProjectionMatrix();
  };
  const observer = new ResizeObserver(resize);

  const target = { x: 0, y: 0 };
  const pointer = { x: 0, y: 0 };
  const onPointer = (e: PointerEvent) => {
    if (e.pointerType !== 'mouse') return;
    target.x = (e.clientX / window.innerWidth) * 2 - 1;
    target.y = (e.clientY / window.innerHeight) * 2 - 1;
  };
  window.addEventListener('pointermove', onPointer, { passive: true });

  let frameId = 0;
  let last = 0;
  let elapsed = 0;
  let samples = 0;
  let total = 0;
  let onScreen = false;
  let frame: ((dt: number, elapsed: number) => void) | null = null;

  const measure = (ms: number) => {
    // Une longue pause vient d'un onglet en arrière-plan, pas de la 3D.
    if (ms > 400) return;
    total += ms;
    if (++samples < 45) return;
    const average = total / samples;
    samples = total = 0;
    if (average < TARGET_MS) return;
    if (ratio > 0.8) {
      ratio = Math.max(0.75, ratio * 0.75);
      resize();
    } else if (average > TOO_SLOW_MS) {
      onTooSlow();
    }
  };

  const tick = (now: number) => {
    frameId = requestAnimationFrame(tick);
    const ms = last ? now - last : 16;
    last = now;
    measure(ms);
    const dt = Math.min(ms / 1000, 0.05);
    elapsed += dt;
    const ease = 1 - Math.exp(-dt * 4);
    pointer.x += (target.x - pointer.x) * ease;
    pointer.y += (target.y - pointer.y) * ease;
    frame?.(dt, elapsed);
    renderer.render(scene, camera);
  };
  const update = () => {
    cancelAnimationFrame(frameId);
    last = samples = total = 0;
    const covered = isMenuOpen() && !inMenu;
    if (frame && onScreen && !covered && !document.hidden) frameId = requestAnimationFrame(tick);
  };
  const visibility = new IntersectionObserver(([entry]) => {
    onScreen = entry.isIntersecting;
    update();
  });
  document.addEventListener('visibilitychange', update);
  window.addEventListener(MENU_EVENT, update);

  return {
    renderer,
    scene,
    camera,
    pointer,
    start(next) {
      frame = next;
      resize();
      observer.observe(container);
      visibility.observe(container);
    },
    dispose() {
      cancelAnimationFrame(frameId);
      frame = null;
      observer.disconnect();
      visibility.disconnect();
      document.removeEventListener('visibilitychange', update);
      window.removeEventListener(MENU_EVENT, update);
      window.removeEventListener('pointermove', onPointer);
      scene.traverse((obj) => {
        const mesh = obj as THREE.Mesh;
        mesh.geometry?.dispose();
        for (const m of [mesh.material ?? []].flat()) {
          (m as THREE.MeshBasicMaterial).map?.dispose();
          m.dispose();
        }
      });
      scene.environment?.dispose();
      renderer.dispose();
      renderer.forceContextLoss();
      renderer.domElement.remove();
    },
  };
}

/** Studio noir à néons : ce sont ses reflets qui dessinent la carrosserie. */
export function neonEnvironment(renderer: THREE.WebGLRenderer): THREE.Texture {
  const room = new THREE.Scene();
  room.background = new THREE.Color(0x141b18);
  const box = new THREE.BoxGeometry(1, 1, 1);
  const lamp = (color: number, power: number, size: number[], at: number[]) => {
    const material = new THREE.MeshBasicMaterial({ color });
    material.color.multiplyScalar(power);
    const mesh = new THREE.Mesh(box, material);
    mesh.scale.set(size[0], size[1], size[2]);
    mesh.position.set(at[0], at[1], at[2]);
    room.add(mesh);
  };
  lamp(0xffffff, 14, [0.5, 0.1, 14], [-2.2, 5, 0]);
  lamp(0xffffff, 14, [0.5, 0.1, 14], [2.2, 5, 0]);
  // Grandes surfaces douces : sans elles, des pans entiers restent noirs.
  lamp(0xdfeee8, 0.55, [18, 7, 0.1], [0, 3.5, -10]);
  lamp(0xdfeee8, 0.4, [18, 7, 0.1], [0, 3.5, 10]);
  lamp(0xdfeee8, 5, [14, 0.5, 0.1], [0, 2.4, -9]);
  lamp(0xffffff, 6, [12, 0.7, 0.1], [0, 4.2, 9]);
  lamp(0x3fe0a3, 9, [0.1, 1.1, 9], [-9, 1.6, 1]);
  lamp(0xfff1dc, 5, [0.1, 1.6, 5], [9, 2.2, -2]);
  lamp(0x3fe0a3, 4, [8, 0.3, 0.1], [0, 1, 9]);
  const pmrem = new THREE.PMREMGenerator(renderer);
  const texture = pmrem.fromScene(room, 0.015).texture;
  pmrem.dispose();
  box.dispose();
  room.traverse((o) => ((o as THREE.Mesh).material as THREE.Material | undefined)?.dispose());
  return texture;
}

/** Halo rond, pour les phares et les néons. */
export function glowTexture(): THREE.CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 128;
  const ctx = canvas.getContext('2d')!;
  const g = ctx.createRadialGradient(64, 64, 0, 64, 64, 64);
  g.addColorStop(0, 'rgba(255,255,255,1)');
  g.addColorStop(0.18, 'rgba(255,255,255,0.45)');
  g.addColorStop(0.5, 'rgba(255,255,255,0.09)');
  g.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 128, 128);
  return new THREE.CanvasTexture(canvas);
}
