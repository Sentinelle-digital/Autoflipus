import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { DRACOLoader } from 'three/addons/loaders/DRACOLoader.js';

export interface Car {
  /** Nez vers -Z, roues posées sur y = 0. */
  model: THREE.Object3D;
  wheels: THREE.Object3D[];
  headlights: THREE.MeshStandardMaterial;
}

const WHEELS = ['wheel_fl', 'wheel_fr', 'wheel_rl', 'wheel_rr'];

/** Zones des logos et du nom du constructeur, retirés du modèle. */
const BADGES = [
  new THREE.Box3(new THREE.Vector3(-0.05, 0.24, -2.4), new THREE.Vector3(0.05, 0.34, -2.14)),
  new THREE.Box3(new THREE.Vector3(-0.06, 0.78, 2.15), new THREE.Vector3(0.06, 0.9, 2.4)),
  new THREE.Box3(new THREE.Vector3(-0.13, 0.93, 1.87), new THREE.Vector3(0.13, 0.97, 1.97)),
];

function removeBadges(model: THREE.Object3D): void {
  model.updateMatrixWorld(true);
  const point = new THREE.Vector3();
  for (const name of ['chrome', 'interior_dark']) {
    const mesh = model.getObjectByName(name) as THREE.Mesh | undefined;
    const index = mesh?.geometry.index;
    if (!mesh || !index) continue;
    const position = mesh.geometry.attributes.position;
    const isBadge = (i: number) => {
      point.fromBufferAttribute(position, index.getX(i)).applyMatrix4(mesh.matrixWorld);
      return BADGES.some((box) => box.containsPoint(point));
    };
    const kept: number[] = [];
    for (let i = 0; i < index.count; i += 3) {
      if (isBadge(i) && isBadge(i + 1) && isBadge(i + 2)) continue;
      kept.push(index.getX(i), index.getX(i + 1), index.getX(i + 2));
    }
    mesh.geometry.setIndex(kept);
  }
}

let source: Promise<THREE.Object3D> | null = null;

/** Le modèle n'est téléchargé et décodé qu'une fois pour toutes les scènes. */
function loadSource(): Promise<THREE.Object3D> {
  source ??= (async () => {
    const draco = new DRACOLoader().setDecoderPath('/draco/gltf/');
    try {
      const gltf = await new GLTFLoader().setDRACOLoader(draco).loadAsync('/models/ferrari.glb');
      const model = gltf.scene.children[0] ?? gltf.scene;
      removeBadges(model);
      return model;
    } finally {
      draco.dispose();
    }
  })().catch((error) => {
    source = null;
    throw error;
  });
  return source;
}

export async function loadCar(): Promise<Car> {
  const model = (await loadSource()).clone(true);

  const paint = new THREE.MeshPhysicalMaterial({
    color: 0x1a3a2e,
    metalness: 0.8,
    roughness: 0.3,
    clearcoat: 1,
    clearcoatRoughness: 0.03,
  });
  const dark = new THREE.MeshStandardMaterial({ color: 0x0b0e0d, metalness: 0.5, roughness: 0.5 });
  const rim = new THREE.MeshStandardMaterial({ color: 0x8f9a95, metalness: 1, roughness: 0.24 });
  const glass = new THREE.MeshPhysicalMaterial({
    color: 0x050807,
    metalness: 0.3,
    roughness: 0.04,
    transparent: true,
    opacity: 0.88,
  });
  const headlights = new THREE.MeshStandardMaterial({
    color: 0xdfe8e4,
    emissive: 0xeafff6,
    emissiveIntensity: 0,
    roughness: 0.15,
  });
  const taillights = new THREE.MeshStandardMaterial({
    color: 0x5a0a0a,
    emissive: 0xff2a2a,
    emissiveIntensity: 1.6,
    roughness: 0.3,
  });
  const byName: Record<string, THREE.Material> = {
    body: paint,
    glass,
    lights: headlights,
    leds: headlights,
    lights_red: taillights,
    centre: dark,
    yellow_trim: dark,
    blue: dark,
  };

  model.traverse((obj) => {
    const mesh = obj as THREE.Mesh;
    if (!mesh.isMesh) return;
    const custom = /^rim_/.test(mesh.name) ? rim : byName[mesh.name.replace(/_\d+$/, '')];
    // Copie propre à la scène : la libérer ne touche pas l'autre scène.
    mesh.material = custom ?? (mesh.material as THREE.Material).clone();
  });

  return {
    model,
    headlights,
    wheels: WHEELS.map((name) => model.getObjectByName(name)).filter((w) => w !== undefined),
  };
}
