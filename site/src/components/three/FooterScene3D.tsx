import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { DRACOLoader } from 'three/addons/loaders/DRACOLoader.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';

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

/**
 * Scène 3D Three.js du pied de page chargeant le véritable modèle 3D GLB
 * (`/models/ferrari.glb`, décompressé localement via Draco) habillé aux couleurs
 * Flipus (obsidienne métallisé & reflets Mojito Night) circulant sur
 * l'horizon perspective.
 */
export function FooterScene3D() {
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced) return;

    const isSoftwareGl = detectSoftwareWebGL();
    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({
        antialias: !isSoftwareGl,
        alpha: true,
        powerPreference: 'low-power',
      });
    } catch {
      return;
    }

    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.25;
    renderer.setPixelRatio(isSoftwareGl ? 1 : Math.min(window.devicePixelRatio, 1.5));
    renderer.setSize(container.clientWidth, Math.max(container.clientHeight, 1));
    renderer.setClearColor(0x000000, 0);
    container.appendChild(renderer.domElement);

    const disposables: {
      geometries: THREE.BufferGeometry[];
      materials: THREE.Material[];
      textures: THREE.Texture[];
    } = { geometries: [], materials: [], textures: [] };

    const scene = new THREE.Scene();
    scene.fog = new THREE.FogExp2(0x070908, 0.06);

    const getFooterCamZ = (aspect: number) => (aspect < 0.9 ? 9.2 : 7.3);
    const initialAspect = container.clientWidth / Math.max(container.clientHeight, 1);
    const camera = new THREE.PerspectiveCamera(40, initialAspect, 0.1, 60);
    camera.position.set(0, 1.95, getFooterCamZ(initialAspect));
    camera.lookAt(0, 0.25, -0.4);

    // Environnement studio procedural indispensable pour la carrosserie métallisée GLB
    const pmrem = new THREE.PMREMGenerator(renderer);
    const envTarget = pmrem.fromScene(new RoomEnvironment(), 0.04);
    scene.environment = envTarget.texture;
    pmrem.dispose();

    const hemi = new THREE.HemisphereLight(0xe5f5ef, 0x0b0f0d, 1.0);
    const keyLight = new THREE.DirectionalLight(0xfff5e8, 2.6);
    keyLight.position.set(5, 7, 6);
    const rimLight = new THREE.DirectionalLight(0x3fe0a3, 2.1);
    rimLight.position.set(-6, 3.2, -3.5);
    scene.add(hemi, keyLight, rimLight);

    // Grille perspective métallique Mojito Night
    const gridGeo = new THREE.PlaneGeometry(40, 22, 40, 22);
    gridGeo.rotateX(-Math.PI / 2);
    const baseY = new Float32Array(gridGeo.attributes.position.count);
    for (let i = 0; i < gridGeo.attributes.position.count; i++) {
      baseY[i] = gridGeo.attributes.position.getY(i);
    }
    const gridMat = new THREE.MeshBasicMaterial({
      color: 0x3fe0a3,
      wireframe: true,
      transparent: true,
      opacity: 0.12,
    });
    disposables.geometries.push(gridGeo);
    disposables.materials.push(gridMat);
    const gridMesh = new THREE.Mesh(gridGeo, gridMat);
    gridMesh.position.set(0, -0.55, -2.2);
    scene.add(gridMesh);

    // Lignes lumineuses de la voie de circulation
    const laneGeo = new THREE.PlaneGeometry(44, 0.05);
    laneGeo.rotateX(-Math.PI / 2);
    const laneMat = new THREE.MeshBasicMaterial({
      color: 0x3fe0a3,
      transparent: true,
      opacity: 0.34,
    });
    disposables.geometries.push(laneGeo);
    disposables.materials.push(laneMat);
    const laneFront = new THREE.Mesh(laneGeo, laneMat);
    laneFront.position.set(0, -0.34, 3.15);
    const laneBack = laneFront.clone();
    laneBack.position.z = 1.45;
    scene.add(laneFront, laneBack);

    // Conteneur racine du véhicule GLB (faisceaux lumineux + modèle chargé)
    const carRig = new THREE.Group();
    carRig.position.set(-3.2, -0.34, 2.3);
    scene.add(carRig);

    // Faisceaux de phares doux projetés devant le modèle (axe +X)
    const beamGeo = new THREE.PlaneGeometry(3.8, 0.56);
    beamGeo.rotateX(-Math.PI / 2);
    const beamMat = new THREE.MeshBasicMaterial({
      color: 0xeafff6,
      transparent: true,
      opacity: 0.12,
      depthWrite: false,
      blending: THREE.AdditiveBlending,
      side: THREE.DoubleSide,
    });
    const beamL = new THREE.Mesh(beamGeo, beamMat);
    beamL.position.set(3.45, 0.08, -0.45);
    const beamR = beamL.clone();
    beamR.position.z = 0.45;
    carRig.add(beamL, beamR);

    // Traînées lumineuses rouges arrière (axe -X)
    const trailGeo = new THREE.PlaneGeometry(3.0, 0.075);
    trailGeo.rotateX(-Math.PI / 2);
    const trailMat = new THREE.MeshBasicMaterial({
      color: 0xff4b4b,
      transparent: true,
      opacity: 0.24,
      depthWrite: false,
      blending: THREE.AdditiveBlending,
      side: THREE.DoubleSide,
    });
    const trailL = new THREE.Mesh(trailGeo, trailMat);
    trailL.position.set(-3.1, 0.56, -0.5);
    const trailR = trailL.clone();
    trailR.position.z = 0.5;
    carRig.add(trailL, trailR);

    disposables.geometries.push(beamGeo, trailGeo);
    disposables.materials.push(beamMat, trailMat);

    // Particules fines atmosphériques
    const count = 48;
    const pPos = new Float32Array(count * 3);
    for (let i = 0; i < count; i++) {
      pPos[i * 3] = (Math.random() - 0.5) * 22;
      pPos[i * 3 + 1] = Math.random() * 4.2 - 0.2;
      pPos[i * 3 + 2] = (Math.random() - 0.5) * 12 - 2;
    }
    const pGeo = new THREE.BufferGeometry();
    pGeo.setAttribute('position', new THREE.BufferAttribute(pPos, 3));
    const pMat = new THREE.PointsMaterial({
      color: 0x62e8b5,
      size: 0.055,
      transparent: true,
      opacity: 0.34,
    });
    disposables.geometries.push(pGeo);
    disposables.materials.push(pMat);
    const particles = new THREE.Points(pGeo, pMat);
    scene.add(particles);

    // Chargement du vrai modèle GLB via Draco local
    const dracoLoader = new DRACOLoader();
    dracoLoader.setDecoderPath('/draco/gltf/');
    const gltfLoader = new GLTFLoader();
    gltfLoader.setDRACOLoader(dracoLoader);

    let disposed = false;
    let modelLoaded = false;
    const wheels: THREE.Object3D[] = [];

    // Matériaux sur-mesure Flipus pour sublimer la carrosserie et les détails du GLB
    const bodyMaterial = new THREE.MeshPhysicalMaterial({
      color: 0x161d1a,
      metalness: 0.92,
      roughness: 0.16,
      clearcoat: 1.0,
      clearcoatRoughness: 0.05,
      envMapIntensity: 1.35,
    });
    const detailMaterial = new THREE.MeshStandardMaterial({
      color: 0xb6c0bb,
      metalness: 0.96,
      roughness: 0.22,
    });
    const glassMaterial = new THREE.MeshPhysicalMaterial({
      color: 0x0e1916,
      metalness: 0.2,
      roughness: 0.05,
      clearcoat: 1.0,
      transparent: true,
      opacity: 0.85,
    });
    const brakeCaliperMat = new THREE.MeshStandardMaterial({
      color: 0x3fe0a3,
      metalness: 0.65,
      roughness: 0.32,
    });
    disposables.materials.push(
      bodyMaterial,
      detailMaterial,
      glassMaterial,
      brakeCaliperMat
    );

    gltfLoader.load(
      '/models/ferrari.glb',
      (gltf) => {
        if (disposed) {
          gltf.scene.traverse((obj) => {
            if ((obj as THREE.Mesh).isMesh) {
              const mesh = obj as THREE.Mesh;
              mesh.geometry.dispose();
            }
          });
          return;
        }

        const carModel = gltf.scene.children[0] ?? gltf.scene;

        // Personnalisation matériaux fidèle à la charte Flipus
        const bodyMesh = carModel.getObjectByName('body') as THREE.Mesh | undefined;
        if (bodyMesh) bodyMesh.material = bodyMaterial;

        ['rim_fl', 'rim_fr', 'rim_rl', 'rim_rr'].forEach((name) => {
          const rim = carModel.getObjectByName(name) as THREE.Mesh | undefined;
          if (rim) rim.material = detailMaterial;
        });

        const glassMesh = carModel.getObjectByName('glass') as THREE.Mesh | undefined;
        if (glassMesh) glassMesh.material = glassMaterial;

        const caliperMesh = carModel.getObjectByName('yellow_trim') as THREE.Mesh | undefined;
        if (caliperMesh) caliperMesh.material = brakeCaliperMat;

        carModel.traverse((child) => {
          if ((child as THREE.Mesh).isMesh) {
            const mesh = child as THREE.Mesh;
            disposables.geometries.push(mesh.geometry);
            const mat = mesh.material;
            if (Array.isArray(mat)) {
              mat.forEach((m) => disposables.materials.push(m));
            } else if (mat) {
              disposables.materials.push(mat);
            }
          }
        });

        // Récupérer les 4 roues réelles du modèle GLB pour la rotation continue
        ['wheel_fl', 'wheel_fr', 'wheel_rl', 'wheel_rr'].forEach((name) => {
          const w = carModel.getObjectByName(name);
          if (w) wheels.push(w);
        });

        // Orienter le nez du véhicule (-Z natif) vers +X (de gauche à droite)
        carModel.rotation.y = -Math.PI / 2;
        carModel.scale.setScalar(1.06);
        carModel.position.set(0, 0.0, 0);

        carRig.add(carModel);
        modelLoaded = true;
      },
      undefined,
      () => {
        // En cas d'erreur de chargement, la grille 3D continue de s'animer proprement
      }
    );

    const onResize = () => {
      if (!container) return;
      const w = container.clientWidth;
      const h = Math.max(container.clientHeight, 1);
      const aspect = w / h;
      camera.aspect = aspect;
      camera.position.z = getFooterCamZ(aspect);
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    };
    window.addEventListener('resize', onResize);

    let frameId = 0;
    let visible = false;
    let lastTime = performance.now();
    let elapsed = 0;
    let carX = -5.8;

    const io = new IntersectionObserver(
      (entries) => {
        visible = entries[0]?.isIntersecting ?? false;
      },
      { threshold: 0.02 }
    );
    io.observe(container);

    function afterDraw(cb: () => void) {
      const gl = renderer.getContext() as WebGL2RenderingContext;
      const sync = gl.fenceSync ? gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0) : null;
      gl.flush();
      const poll = () => {
        if (disposed) return;
        const state = sync && gl.getSyncParameter ? gl.getSyncParameter(sync, gl.SYNC_STATUS) : null;
        if (state === gl.UNSIGNALED) frameId = window.setTimeout(poll, 6);
        else {
          if (sync && gl.deleteSync) gl.deleteSync(sync);
          frameId = window.setTimeout(cb, 90);
        }
      };
      frameId = window.setTimeout(poll, 6);
    }

    const tick = () => {
      if (disposed) return;
      const now = performance.now();
      const dt = Math.min((now - lastTime) / 1000, 0.05);
      lastTime = now;
      elapsed += dt;

      if (visible) {
        const pos = gridGeo.attributes.position;
        for (let i = 0; i < pos.count; i++) {
          const x = pos.getX(i);
          const z = pos.getZ(i);
          pos.setY(
            i,
            baseY[i] +
              Math.sin(x * 0.34 + elapsed * 0.72) * 0.18 +
              Math.cos(z * 0.4 + elapsed * 0.55) * 0.15
          );
        }
        pos.needsUpdate = true;

        if (modelLoaded) {
          const speed = 2.85;
          carX += speed * dt;
          if (carX > 12.2) carX = -12.2;
          carRig.position.x = carX;
          carRig.position.y = -0.34 + Math.sin(elapsed * 5.0) * 0.008;

          const rollDelta = (speed / 0.31) * dt;
          wheels.forEach((w) => {
            w.rotation.x -= rollDelta;
          });
        }

        particles.rotation.y = elapsed * 0.025;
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
      window.removeEventListener('resize', onResize);
      dracoLoader.dispose();
      disposables.geometries.forEach((g) => g.dispose());
      disposables.materials.forEach((m) => m.dispose());
      disposables.textures.forEach((t) => t.dispose());
      envTarget.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, []);

  return (
    <div
      ref={containerRef}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 overflow-hidden opacity-95"
    />
  );
}
