import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { loadCar } from './car';
import { createStage, glowTexture, neonEnvironment, type Stage } from './stage';

const TUBES = 9;
const TUBE_GAP = 2.6;

function smooth(value: number): number {
  const x = THREE.MathUtils.clamp(value, 0, 1);
  return x * x * (3 - 2 * x);
}

/** Sol sombre qui laisse voir le reflet et se fond dans la page sur les bords. */
function floorTexture(): THREE.CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 256;
  const ctx = canvas.getContext('2d')!;
  const g = ctx.createRadialGradient(128, 128, 10, 128, 128, 128);
  g.addColorStop(0, 'rgba(12,20,17,0.8)');
  g.addColorStop(0.45, 'rgba(9,13,11,0.9)');
  g.addColorStop(1, 'rgba(7,9,8,1)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 256, 256);
  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  return texture;
}

/**
 * Haut de l'accueil : la voiture dans un tunnel de néons. Les phares s'allument,
 * les reflets glissent sur la carrosserie, la vue suit la souris et le défilement.
 */
export default function HeroScene3D({ onReady }: { onReady: (ready: boolean) => void }) {
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const container = ref.current;
    if (!container) return;
    let stage: Stage | null = null;
    let cancelled = false;
    const stop = () => {
      stage?.dispose();
      stage = null;
      onReady(false);
    };

    (async () => {
      const car = await loadCar();
      if (cancelled) return;

      let wide = true;
      let distance = 8;
      stage = createStage({
        container,
        fov: 30,
        onTooSlow: stop,
        onResize: (w, h) => {
          wide = w >= 1024;
          distance = wide ? Math.max(9.4, 15.5 / (w / h)) : w / h < 0.7 ? 15.6 : 10.5;
          // Décale la voiture à droite du texte, ou dessous sur téléphone.
          current.camera.setViewOffset(w, h, wide ? -w * 0.225 : 0, wide ? -h * 0.04 : -h * 0.27, w, h);
        },
      });
      const current = stage;
      const { scene, camera, renderer, pointer } = current;
      renderer.toneMappingExposure = 1.3;
      scene.environment = neonEnvironment(renderer);
      scene.fog = new THREE.Fog(0x070908, 9, 26);

      scene.add(car.model);
      const mirror = car.model.clone(true);
      mirror.scale.y = -1;
      scene.add(mirror);

      const floor = new THREE.Mesh(
        new THREE.CircleGeometry(16, 48).rotateX(-Math.PI / 2),
        new THREE.MeshBasicMaterial({ map: floorTexture(), transparent: true, fog: false, toneMapped: false })
      );
      scene.add(floor);

      const glow = glowTexture();
      const shadow = new THREE.Mesh(
        new THREE.PlaneGeometry(3.6, 6.6).rotateX(-Math.PI / 2),
        new THREE.MeshBasicMaterial({ map: glow, color: 0x000000, transparent: true, depthWrite: false })
      );
      shadow.position.y = 0.004;
      scene.add(shadow);

      // Néons du plafond, qui défilent au-dessus de la voiture.
      const tubes = new THREE.Group();
      const tubeGeometry = new THREE.BoxGeometry(5.4, 0.035, 0.06);
      const white = new THREE.MeshBasicMaterial({ color: 0xf2fff9 });
      const green = new THREE.MeshBasicMaterial({ color: 0x3fe0a3 });
      for (let i = 0; i < TUBES; i++) {
        const tube = new THREE.Mesh(tubeGeometry, i % 3 === 0 ? green : white);
        tube.position.set(0, 2.85, 0);
        tubes.add(tube);
      }
      scene.add(tubes);

      const beams = [-0.86, 0.86].map((x) => {
        const sprite = new THREE.Sprite(
          new THREE.SpriteMaterial({
            map: glow,
            color: 0xdffff2,
            transparent: true,
            depthWrite: false,
            blending: THREE.AdditiveBlending,
          })
        );
        sprite.position.set(x, 0.68, -1.76);
        scene.add(sprite);
        return sprite;
      });

      const rimLight = new THREE.DirectionalLight(0x3fe0a3, 2.2);
      rimLight.position.set(-5, 2.5, 4);
      scene.add(rimLight, new THREE.HemisphereLight(0xdfeee8, 0x070908, 0.35));

      const lookAt = new THREE.Vector3(0, 0.62, 0);
      let first = true;

      current.start((dt, elapsed) => {
        const intro = smooth(elapsed / 2.6);
        const scroll = THREE.MathUtils.clamp(window.scrollY / window.innerHeight, 0, 1);

        const angle =
          (wide ? -2.42 : -2.5) -
          (1 - intro) * 0.75 +
          Math.sin(elapsed * 0.22) * 0.1 +
          pointer.x * 0.32 +
          scroll * 1.1;
        const height = 1.25 + pointer.y * -0.35 + scroll * 1.5 + (1 - intro) * 0.5;
        const radius = distance + (1 - intro) * 1.6;
        camera.position.set(Math.sin(angle) * radius, height, Math.cos(angle) * radius);
        camera.lookAt(lookAt);

        scene.environmentIntensity = 0.12 + intro * 1.05;
        scene.environmentRotation.y = elapsed * 0.16;

        // Sur téléphone, le texte occupe le haut : pas de néons derrière lui.
        tubes.visible = wide;
        const span = TUBES * TUBE_GAP;
        tubes.children.forEach((tube, i) => {
          tube.position.z = ((i * TUBE_GAP + elapsed * 1.5) % span) - span * 0.62;
        });

        // Les phares clignotent deux fois puis restent allumés.
        const on = elapsed < 1.1 ? 0 : elapsed < 1.2 ? 0.8 : elapsed < 1.32 ? 0.1 : smooth((elapsed - 1.32) / 0.4);
        car.headlights.emissiveIntensity = on * 3;
        for (const beam of beams) {
          // Le halo ne se voit que de face.
          const facing = THREE.MathUtils.clamp(-camera.position.z / radius, 0, 1);
          beam.material.opacity = on * facing;
          beam.scale.setScalar(0.5 + facing * 0.55);
        }
        for (const wheel of car.wheels) wheel.rotation.x -= dt * 0.9;

        if (first) {
          first = false;
          onReady(true);
        }
      });
    })().catch(stop);

    return () => {
      cancelled = true;
      stage?.dispose();
      stage = null;
    };
  }, [onReady]);

  return <div ref={ref} className="absolute inset-0" />;
}
