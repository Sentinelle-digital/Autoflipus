import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { SVGLoader } from 'three/addons/loaders/SVGLoader.js';
import { WORDMARK, WORDMARK_WIDTH } from '../../data/wordmark';
import { loadCar, type Car } from './car';
import { createStage, glowTexture, neonEnvironment, type Stage } from './stage';

const HALF_WIDTH = 3.3;
const SCALE = (HALF_WIDTH * 2) / WORDMARK_WIDTH;
/** Le nom flotte au-dessus de la route : la voiture passe devant sans le cacher. */
const BASELINE = 1.2;
const ROAD_END = HALF_WIDTH + 7;
const CAR_SPEED = 4.2;

/** Les lettres du logo Flipus en volume, avec la feuille verte sur le « i ». */
function buildLetters(): THREE.Group {
  const face = new THREE.MeshPhysicalMaterial({
    color: 0xe6ecea,
    metalness: 1,
    roughness: 0.26,
    clearcoat: 1,
    clearcoatRoughness: 0.08,
  });
  const side = new THREE.MeshStandardMaterial({
    color: 0x0f6b4a,
    emissive: 0x3fe0a3,
    emissiveIntensity: 0.4,
    metalness: 0.4,
    roughness: 0.4,
  });
  const leaf = new THREE.MeshPhysicalMaterial({
    color: 0x00803f,
    emissive: 0x00a050,
    emissiveIntensity: 0.3,
    metalness: 0,
    envMapIntensity: 0.35,
    roughness: 0.25,
    clearcoat: 0.25,
  });
  const group = new THREE.Group();
  const loader = new SVGLoader();

  for (const { id, path } of WORDMARK) {
    const { paths } = loader.parse(`<svg xmlns="http://www.w3.org/2000/svg"><path d="${path}"/></svg>`);
    const geometry = new THREE.ExtrudeGeometry(paths[0].toShapes(), {
      depth: 42,
      bevelEnabled: true,
      bevelThickness: 3.5,
      bevelSize: 2.2,
      bevelSegments: 3,
      curveSegments: 14,
    });
    geometry.scale(SCALE, SCALE, SCALE);
    geometry.computeBoundingBox();
    const box = geometry.boundingBox!;
    const middle = (box.min.x + box.max.x) / 2;
    geometry.translate(-middle, 0, -(box.min.z + box.max.z) / 2);
    const letter = new THREE.Mesh(geometry, [id === 'leaf' ? leaf : face, side]);
    letter.position.set(middle - HALF_WIDTH, BASELINE, 0);
    group.add(letter);
  }
  return group;
}

/**
 * Bas de page : le nom Flipus en lettres de métal au bord de la route. La
 * voiture passe devant, ses phares éclairent les lettres, qui sautent un peu.
 */
export default function FooterScene3D({
  onReady,
  inMenu = false,
}: {
  onReady: (ready: boolean) => void;
  inMenu?: boolean;
}) {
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

    try {
      const view = new THREE.Vector3();
      stage = createStage({
        container,
        fov: 26,
        inMenu,
        onTooSlow: stop,
        onResize: (w, h) => {
          // Les lettres tiennent toujours dans la largeur.
          const half = Math.tan(THREE.MathUtils.degToRad(13)) * (w / h);
          view.set(0, 1.5, Math.max((HALF_WIDTH + 0.5) / half, 8.6) + 1);
        },
      });
      const { scene, camera, renderer, pointer } = stage;
      renderer.toneMappingExposure = 1.1;
      scene.environment = neonEnvironment(renderer);
      scene.fog = new THREE.Fog(0x070908, 16, 46);

      const letters = buildLetters();
      scene.add(letters);

      const roadMaterial = new THREE.MeshBasicMaterial({ color: 0x3fe0a3, transparent: true, opacity: 0.5 });
      for (const z of [1.05, 3.6]) {
        const line = new THREE.Mesh(new THREE.PlaneGeometry(80, 0.035).rotateX(-Math.PI / 2), roadMaterial);
        line.position.z = z;
        scene.add(line);
      }
      const dashes = new THREE.Group();
      const dash = new THREE.PlaneGeometry(1.1, 0.03).rotateX(-Math.PI / 2);
      const dashMaterial = new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.25 });
      for (let i = -12; i <= 12; i++) {
        const mesh = new THREE.Mesh(dash, dashMaterial);
        mesh.position.set(i * 2.4, 0, 2.35);
        dashes.add(mesh);
      }
      scene.add(dashes);

      const lamp = new THREE.PointLight(0xeafff6, 0, 9, 1.4);
      const rim = new THREE.DirectionalLight(0x3fe0a3, 1.4);
      rim.position.set(-6, 4, 3);
      scene.add(lamp, rim, new THREE.HemisphereLight(0xdfeee8, 0x070908, 0.4));

      const rig = new THREE.Group();
      rig.position.set(-ROAD_END, 0, 2.3);
      const halo = new THREE.Sprite(
        new THREE.SpriteMaterial({
          map: glowTexture(),
          color: 0xdffff2,
          transparent: true,
          opacity: 0.8,
          depthWrite: false,
          blending: THREE.AdditiveBlending,
        })
      );
      halo.position.set(1.86, 0.66, 0.92);
      halo.scale.setScalar(1.15);
      rig.add(halo);
      rig.visible = false;
      scene.add(rig);

      let car: Car | null = null;
      loadCar()
        .then((loaded) => {
          if (cancelled || !stage) return;
          car = loaded;
          car.model.rotation.y = -Math.PI / 2;
          car.headlights.emissiveIntensity = 3;
          rig.add(car.model);
          rig.visible = true;
        })
        // Sans la voiture, les lettres restent seules.
        .catch(() => undefined);

      let first = true;
      stage.start((dt, elapsed) => {
        camera.position.set(view.x + pointer.x * 1.6, view.y + pointer.y * -0.5, view.z);
        camera.lookAt(0, 1.22, 0);
        scene.environmentRotation.y = elapsed * 0.22;

        if (car) {
          rig.position.x += CAR_SPEED * dt;
          if (rig.position.x > ROAD_END) rig.position.x = -ROAD_END;
          for (const wheel of car.wheels) wheel.rotation.x -= (CAR_SPEED / 0.35) * dt;
          lamp.intensity = 26;
          lamp.position.set(rig.position.x + 3, 0.8, 1.7);
        }
        const ease = 1 - Math.exp(-dt * 7);
        for (const letter of letters.children) {
          const near = car ? Math.max(0, 1 - Math.abs(rig.position.x + 0.6 - letter.position.x) / 1.7) : 0;
          letter.position.y += (BASELINE + near * 0.2 - letter.position.y) * ease;
          const turn = pointer.x * 0.3 + Math.sin(elapsed * 0.6 + letter.position.x * 0.35) * 0.09;
          letter.rotation.y += (turn - letter.rotation.y) * ease;
          letter.rotation.x += (near * -0.12 - letter.rotation.x) * ease;
        }

        if (first) {
          first = false;
          onReady(true);
        }
      });
    } catch {
      stop();
    }

    return () => {
      cancelled = true;
      stage?.dispose();
      stage = null;
    };
  }, [onReady, inMenu]);

  return <div ref={ref} className="absolute inset-0" />;
}
