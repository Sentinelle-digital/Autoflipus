import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { RectAreaLightUniformsLib } from 'three/addons/lights/RectAreaLightUniformsLib.js';

interface HeroScene3DProps {
  onUnavailable: () => void;
}

const _targetVec = new THREE.Vector3();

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

function buildFloorGridTexture(): THREE.CanvasTexture {
  const size = 512;
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    ctx.fillStyle = '#090C0B';
    ctx.fillRect(0, 0, size, size);
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.045)';
    ctx.lineWidth = 1;
    const step = 64;
    for (let i = 0; i <= size; i += step) {
      ctx.beginPath();
      ctx.moveTo(i, 0);
      ctx.lineTo(i, size);
      ctx.stroke();
      ctx.beginPath();
      ctx.moveTo(0, i);
      ctx.lineTo(size, i);
      ctx.stroke();
    }
    ctx.strokeStyle = 'rgba(63, 224, 163, 0.08)';
    ctx.lineWidth = 1.5;
    ctx.strokeRect(0, 0, size, size);
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(16, 16);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function buildContactShadowTexture(): THREE.CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = 512;
  canvas.height = 256;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    const grad = ctx.createRadialGradient(256, 128, 22, 256, 128, 220);
    grad.addColorStop(0, 'rgba(0, 0, 0, 0.88)');
    grad.addColorStop(0.55, 'rgba(0, 0, 0, 0.55)');
    grad.addColorStop(1, 'rgba(0, 0, 0, 0)');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 512, 256);
  }
  const tex = new THREE.CanvasTexture(canvas);
  return tex;
}

/**
 * Construit un coupé GT sculpté multi-composants (carrosserie biseautée, verrière,
 * roues à rayons, freins, diffuseur, signatures LED et rétroviseurs).
 */
function buildGrandTourerCoupe(disposables: {
  geometries: THREE.BufferGeometry[];
  materials: THREE.Material[];
}): THREE.Group {
  const car = new THREE.Group();

  const bodyPaint = new THREE.MeshPhysicalMaterial({
    color: 0x161c1a,
    metalness: 0.9,
    roughness: 0.19,
    clearcoat: 1.0,
    clearcoatRoughness: 0.06,
    reflectivity: 1.0,
  });

  const trimCarbon = new THREE.MeshStandardMaterial({
    color: 0x0b0e0d,
    metalness: 0.35,
    roughness: 0.62,
  });

  const glassMat = new THREE.MeshPhysicalMaterial({
    color: 0x0d1514,
    metalness: 0.15,
    roughness: 0.05,
    clearcoat: 1.0,
    clearcoatRoughness: 0.04,
    transparent: true,
    opacity: 0.88,
  });

  const alloyMat = new THREE.MeshStandardMaterial({
    color: 0x9aa49f,
    metalness: 0.95,
    roughness: 0.24,
  });

  const tireMat = new THREE.MeshStandardMaterial({
    color: 0x111312,
    metalness: 0.05,
    roughness: 0.86,
  });

  const brakeMat = new THREE.MeshStandardMaterial({
    color: 0x3fe0a3,
    metalness: 0.72,
    roughness: 0.3,
  });

  const headLightMat = new THREE.MeshBasicMaterial({ color: 0xf4f8f5 });
  const tailLightMat = new THREE.MeshBasicMaterial({ color: 0xd94848 });
  const accentStripMat = new THREE.MeshBasicMaterial({ color: 0x3fe0a3 });

  disposables.materials.push(
    bodyPaint,
    trimCarbon,
    glassMat,
    alloyMat,
    tireMat,
    brakeMat,
    headLightMat,
    tailLightMat,
    accentStripMat
  );

  // 1. Silhouette principale biseautée (profil latéral coupé GT)
  const hullShape = new THREE.Shape();
  hullShape.moveTo(-2.22, 0.24);
  hullShape.lineTo(-2.12, 0.56);
  hullShape.quadraticCurveTo(-2.05, 0.76, -1.78, 0.82);
  hullShape.lineTo(-1.02, 0.88);
  hullShape.quadraticCurveTo(-0.55, 0.93, -0.32, 0.94);
  hullShape.lineTo(1.25, 0.96);
  hullShape.quadraticCurveTo(1.78, 0.95, 2.08, 0.82);
  hullShape.lineTo(2.19, 0.62);
  hullShape.lineTo(2.15, 0.26);
  hullShape.lineTo(1.82, 0.22);
  hullShape.absarc(1.36, 0.36, 0.42, 0, Math.PI, false);
  hullShape.lineTo(-0.92, 0.22);
  hullShape.absarc(-1.38, 0.36, 0.42, 0, Math.PI, false);
  hullShape.lineTo(-2.22, 0.24);

  const hullGeo = new THREE.ExtrudeGeometry(hullShape, {
    depth: 1.56,
    bevelEnabled: true,
    bevelThickness: 0.16,
    bevelSize: 0.08,
    bevelSegments: 8,
    curveSegments: 24,
  });
  hullGeo.center();
  hullGeo.translate(0, 0.56, 0);
  disposables.geometries.push(hullGeo);

  const hullMesh = new THREE.Mesh(hullGeo, bodyPaint);
  hullMesh.castShadow = true;
  hullMesh.receiveShadow = true;
  car.add(hullMesh);

  // 2. Pavillon / verrière fastback
  const cabinShape = new THREE.Shape();
  cabinShape.moveTo(-0.94, 0.02);
  cabinShape.quadraticCurveTo(-0.42, 0.38, 0.16, 0.43);
  cabinShape.quadraticCurveTo(0.84, 0.44, 1.52, 0.03);
  cabinShape.lineTo(-0.94, 0.02);

  const cabinGeo = new THREE.ExtrudeGeometry(cabinShape, {
    depth: 1.24,
    bevelEnabled: true,
    bevelThickness: 0.12,
    bevelSize: 0.05,
    bevelSegments: 6,
    curveSegments: 20,
  });
  cabinGeo.center();
  cabinGeo.translate(0.18, 1.07, 0);
  disposables.geometries.push(cabinGeo);

  const cabinMesh = new THREE.Mesh(cabinGeo, glassMat);
  cabinMesh.castShadow = true;
  car.add(cabinMesh);

  // 3. Arche de toit métallique
  const roofGeo = new THREE.BoxGeometry(1.06, 0.06, 1.12);
  disposables.geometries.push(roofGeo);
  const roofMesh = new THREE.Mesh(roofGeo, bodyPaint);
  roofMesh.position.set(0.18, 1.285, 0);
  car.add(roofMesh);

  // 4. Splitter avant & bas de caisse carbone
  const splitterGeo = new THREE.BoxGeometry(4.42, 0.07, 1.72);
  disposables.geometries.push(splitterGeo);
  const splitterMesh = new THREE.Mesh(splitterGeo, trimCarbon);
  splitterMesh.position.set(0, 0.21, 0);
  car.add(splitterMesh);

  // 5. Filets lumineux latéraux Mojito Night (très discrets)
  const skirtLightGeo = new THREE.BoxGeometry(1.9, 0.015, 0.018);
  disposables.geometries.push(skirtLightGeo);
  const skirtL = new THREE.Mesh(skirtLightGeo, accentStripMat);
  skirtL.position.set(-0.02, 0.22, 0.94);
  const skirtR = skirtL.clone();
  skirtR.position.z = -0.94;
  car.add(skirtL, skirtR);

  // 6. Signature LED avant & calandre sombre
  const grilleGeo = new THREE.BoxGeometry(0.1, 0.22, 1.08);
  const headGeo = new THREE.BoxGeometry(0.08, 0.032, 0.36);
  const tailBarGeo = new THREE.BoxGeometry(0.08, 0.032, 1.38);
  disposables.geometries.push(grilleGeo, headGeo, tailBarGeo);

  const grille = new THREE.Mesh(grilleGeo, trimCarbon);
  grille.position.set(-2.22, 0.42, 0);
  car.add(grille);

  const hlLeft = new THREE.Mesh(headGeo, headLightMat);
  hlLeft.position.set(-2.18, 0.61, 0.62);
  hlLeft.rotation.y = -0.18;
  const hlRight = new THREE.Mesh(headGeo, headLightMat);
  hlRight.position.set(-2.18, 0.61, -0.62);
  hlRight.rotation.y = 0.18;
  car.add(hlLeft, hlRight);

  const tailBar = new THREE.Mesh(tailBarGeo, tailLightMat);
  tailBar.position.set(2.21, 0.66, 0);
  car.add(tailBar);

  // 7. Rétroviseurs profilés
  const mirrorGeo = new THREE.BoxGeometry(0.16, 0.075, 0.18);
  disposables.geometries.push(mirrorGeo);
  const mLeft = new THREE.Mesh(mirrorGeo, bodyPaint);
  mLeft.position.set(-0.56, 0.95, 0.88);
  const mRight = mLeft.clone();
  mRight.position.z = -0.88;
  car.add(mLeft, mRight);

  // 8. Diffuseur arrière
  const diffGeo = new THREE.BoxGeometry(0.24, 0.16, 1.44);
  disposables.geometries.push(diffGeo);
  const diffuser = new THREE.Mesh(diffGeo, trimCarbon);
  diffuser.position.set(2.14, 0.27, 0);
  car.add(diffuser);

  // 9. Quatre roues complètes (pneu + jante alliage + disque + étrier Mojito)
  const wheelPositions: [number, number, number][] = [
    [-1.38, 0.36, 0.84],
    [-1.38, 0.36, -0.84],
    [1.36, 0.36, 0.84],
    [1.36, 0.36, -0.84],
  ];

  const tireGeo = new THREE.CylinderGeometry(0.36, 0.36, 0.24, 32);
  tireGeo.rotateX(Math.PI / 2);
  const rimGeo = new THREE.CylinderGeometry(0.245, 0.245, 0.255, 24);
  rimGeo.rotateX(Math.PI / 2);
  const spokeGeo = new THREE.BoxGeometry(0.036, 0.44, 0.265);
  const hubGeo = new THREE.CylinderGeometry(0.07, 0.07, 0.275, 16);
  hubGeo.rotateX(Math.PI / 2);
  const caliperGeo = new THREE.BoxGeometry(0.11, 0.16, 0.08);
  disposables.geometries.push(tireGeo, rimGeo, spokeGeo, hubGeo, caliperGeo);

  wheelPositions.forEach(([x, y, z]) => {
    const wheelGroup = new THREE.Group();
    wheelGroup.position.set(x, y, z);

    const tire = new THREE.Mesh(tireGeo, tireMat);
    tire.castShadow = true;
    const rim = new THREE.Mesh(rimGeo, alloyMat);
    const innerDark = new THREE.Mesh(
      new THREE.CylinderGeometry(0.21, 0.21, 0.26, 20).rotateX(Math.PI / 2),
      trimCarbon
    );
    disposables.geometries.push(innerDark.geometry);

    wheelGroup.add(tire, rim, innerDark);

    for (let s = 0; s < 5; s++) {
      const spoke = new THREE.Mesh(spokeGeo, alloyMat);
      spoke.rotation.z = (s * Math.PI) / 5;
      wheelGroup.add(spoke);
    }

    const hub = new THREE.Mesh(hubGeo, alloyMat);
    const caliper = new THREE.Mesh(caliperGeo, brakeMat);
    caliper.position.set(0.14, 0.04, z > 0 ? 0.04 : -0.04);
    wheelGroup.add(hub, caliper);

    car.add(wheelGroup);
  });

  // Orientation trois-quarts avant élégante
  car.rotation.y = -0.52;
  return car;
}

export function HeroScene3D({ onUnavailable }: HeroScene3DProps) {
  const containerRef = useRef<HTMLDivElement>(null);
  const unavailableRef = useRef(onUnavailable);
  unavailableRef.current = onUnavailable;

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced) {
      unavailableRef.current();
      return;
    }

    const isSoftwareGl = detectSoftwareWebGL();
    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({
        antialias: !isSoftwareGl,
        powerPreference: 'high-performance',
        alpha: false,
      });
    } catch {
      unavailableRef.current();
      return;
    }

    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.15;
    renderer.setPixelRatio(isSoftwareGl ? 1 : Math.min(window.devicePixelRatio, 2));
    renderer.shadowMap.enabled = !isSoftwareGl;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    renderer.setSize(container.clientWidth, container.clientHeight);
    container.appendChild(renderer.domElement);

    const disposables: {
      geometries: THREE.BufferGeometry[];
      materials: THREE.Material[];
      textures: THREE.Texture[];
    } = { geometries: [], materials: [], textures: [] };

    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0x070908);
    scene.fog = new THREE.FogExp2(0x070908, 0.058);

    const camera = new THREE.PerspectiveCamera(
      34,
      container.clientWidth / Math.max(container.clientHeight, 1),
      0.1,
      80
    );
    camera.position.set(0.9, 1.95, 7.6);

    // Environnement studio procedural (RoomEnvironment)
    const pmrem = new THREE.PMREMGenerator(renderer);
    const envTarget = pmrem.fromScene(new RoomEnvironment(), 0.04);
    scene.environment = envTarget.texture;
    pmrem.dispose();

    // Éclairage studio 3 points chaud / froid + accent Mojito Night
    const hemiLight = new THREE.HemisphereLight(0xd9e8e3, 0x0d1210, 0.72);
    scene.add(hemiLight);

    const keyLight = new THREE.DirectionalLight(0xfff4e6, 2.3);
    keyLight.position.set(5, 7.5, 4.5);
    if (!isSoftwareGl) {
      keyLight.castShadow = true;
      keyLight.shadow.mapSize.set(1024, 1024);
      keyLight.shadow.camera.left = -5;
      keyLight.shadow.camera.right = 5;
      keyLight.shadow.camera.top = 5;
      keyLight.shadow.camera.bottom = -5;
      keyLight.shadow.bias = -0.0005;
      keyLight.shadow.normalBias = 0.02;
    }
    scene.add(keyLight);

    const rimMojito = new THREE.DirectionalLight(0x3fe0a3, 1.45);
    rimMojito.position.set(-5.5, 2.6, -4.5);
    scene.add(rimMojito);

    if (!isSoftwareGl) {
      RectAreaLightUniformsLib.init();
      const overheadSoftbox = new THREE.RectAreaLight(0xfff8ee, 6.5, 6.2, 0.45);
      overheadSoftbox.position.set(0.2, 3.6, 0.2);
      overheadSoftbox.lookAt(0.2, 0.6, 0);
      scene.add(overheadSoftbox);
    }

    // Barre lumineuse architecturale visible au-dessus du véhicule
    const lightBarGeo = new THREE.BoxGeometry(5.6, 0.045, 0.14);
    const lightBarMat = new THREE.MeshBasicMaterial({ color: 0xfff8ee });
    disposables.geometries.push(lightBarGeo);
    disposables.materials.push(lightBarMat);
    const lightBar = new THREE.Mesh(lightBarGeo, lightBarMat);
    lightBar.position.set(0.2, 3.45, -0.4);
    scene.add(lightBar);

    // Sol béton sombre quadrillé subtil
    const floorTex = buildFloorGridTexture();
    disposables.textures.push(floorTex);
    const floorGeo = new THREE.PlaneGeometry(52, 52);
    const floorMat = new THREE.MeshStandardMaterial({
      map: floorTex,
      roughness: 0.34,
      metalness: 0.45,
      polygonOffset: true,
      polygonOffsetFactor: 1,
      polygonOffsetUnits: 1,
    });
    disposables.geometries.push(floorGeo);
    disposables.materials.push(floorMat);
    const floor = new THREE.Mesh(floorGeo, floorMat);
    floor.rotation.x = -Math.PI / 2;
    floor.receiveShadow = true;
    scene.add(floor);

    // Ombre de contact sous le coupé
    const shadowTex = buildContactShadowTexture();
    disposables.textures.push(shadowTex);
    const shadowPlaneGeo = new THREE.PlaneGeometry(6.2, 3.1);
    const shadowPlaneMat = new THREE.MeshBasicMaterial({
      map: shadowTex,
      transparent: true,
      depthWrite: false,
      opacity: 0.85,
    });
    disposables.geometries.push(shadowPlaneGeo);
    disposables.materials.push(shadowPlaneMat);
    const contactShadow = new THREE.Mesh(shadowPlaneGeo, shadowPlaneMat);
    contactShadow.rotation.x = -Math.PI / 2;
    contactShadow.rotation.z = 0.52;
    contactShadow.position.set(0.25, 0.015, 0);
    scene.add(contactShadow);

    // Cercle de scan analytique très fin au sol (rappel de l'analyse AutoFlip)
    const ringGeo = new THREE.RingGeometry(2.95, 2.97, 96);
    const ringMat = new THREE.MeshBasicMaterial({
      color: 0x3fe0a3,
      transparent: true,
      opacity: 0.28,
      side: THREE.DoubleSide,
      depthWrite: false,
    });
    disposables.geometries.push(ringGeo);
    disposables.materials.push(ringMat);
    const scanRing = new THREE.Mesh(ringGeo, ringMat);
    scanRing.rotation.x = -Math.PI / 2;
    scanRing.position.set(0.25, 0.025, 0);
    scene.add(scanRing);

    const outerRingGeo = new THREE.RingGeometry(3.55, 3.562, 96);
    const outerRingMat = new THREE.MeshBasicMaterial({
      color: 0xffffff,
      transparent: true,
      opacity: 0.1,
      side: THREE.DoubleSide,
      depthWrite: false,
    });
    disposables.geometries.push(outerRingGeo);
    disposables.materials.push(outerRingMat);
    const outerRing = new THREE.Mesh(outerRingGeo, outerRingMat);
    outerRing.rotation.x = -Math.PI / 2;
    outerRing.position.set(0.25, 0.022, 0);
    scene.add(outerRing);

    // Véhicule coupé sculpté
    const car = buildGrandTourerCoupe(disposables);
    car.position.set(0.45, 0, -0.15);
    scene.add(car);

    // Particules fines de profondeur atmosphérique
    const particleCount = 120;
    const pPositions = new Float32Array(particleCount * 3);
    for (let i = 0; i < particleCount; i++) {
      pPositions[i * 3] = (Math.random() - 0.5) * 16;
      pPositions[i * 3 + 1] = 0.25 + Math.random() * 4.5;
      pPositions[i * 3 + 2] = (Math.random() - 0.5) * 11;
    }
    const pGeo = new THREE.BufferGeometry();
    pGeo.setAttribute('position', new THREE.BufferAttribute(pPositions, 3));
    const pMat = new THREE.PointsMaterial({
      color: 0x9debd0,
      size: 0.032,
      transparent: true,
      opacity: 0.42,
      depthWrite: false,
    });
    disposables.geometries.push(pGeo);
    disposables.materials.push(pMat);
    const particles = new THREE.Points(pGeo, pMat);
    scene.add(particles);

    if (!isSoftwareGl) {
      renderer.compile(scene, camera);
    }

    // Interaction souris & défilement amortie
    const pointer = { x: 0, y: 0 };
    const onPointerMove = (e: PointerEvent) => {
      const rect = container.getBoundingClientRect();
      if (rect.width === 0 || rect.height === 0) return;
      pointer.x = ((e.clientX - rect.left) / rect.width - 0.5) * 2;
      pointer.y = ((e.clientY - rect.top) / rect.height - 0.5) * 2;
    };
    window.addEventListener('pointermove', onPointerMove, { passive: true });

    let scrollFactor = 0;
    const onScroll = () => {
      scrollFactor = Math.min(window.scrollY / Math.max(window.innerHeight, 1), 1.2);
    };
    window.addEventListener('scroll', onScroll, { passive: true });

    const onResize = () => {
      const w = container.clientWidth;
      const h = Math.max(container.clientHeight, 1);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    };
    window.addEventListener('resize', onResize);

    const onContextLost = (e: Event) => {
      e.preventDefault();
      unavailableRef.current();
    };
    renderer.domElement.addEventListener('webglcontextlost', onContextLost, false);

    let frameId = 0;
    let disposed = false;
    let lastTime = performance.now();
    let elapsed = 0;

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

      // Mouvement subtil du véhicule & des particules
      car.rotation.y = THREE.MathUtils.damp(
        car.rotation.y,
        -0.52 + Math.sin(elapsed * 0.28) * 0.045 + pointer.x * 0.11,
        2.6,
        dt
      );
      car.position.y = Math.sin(elapsed * 0.9) * 0.012;
      scanRing.rotation.z = elapsed * 0.08;
      particles.rotation.y = elapsed * 0.025;

      // Damping doux de caméra lié à la souris et au scroll
      const targetCamX = 0.85 + pointer.x * 0.55 - scrollFactor * 0.65;
      const targetCamY = 1.92 - pointer.y * 0.22 + scrollFactor * 0.55;
      const targetCamZ = 7.6 + scrollFactor * 1.4;

      camera.position.x = THREE.MathUtils.damp(camera.position.x, targetCamX, 3, dt);
      camera.position.y = THREE.MathUtils.damp(camera.position.y, targetCamY, 3, dt);
      camera.position.z = THREE.MathUtils.damp(camera.position.z, targetCamZ, 3, dt);

      _targetVec.set(-0.2, 0.65, -0.1);
      camera.lookAt(_targetVec);

      renderer.render(scene, camera);

      if (isSoftwareGl) {
        afterDraw(tick);
      } else {
        frameId = window.requestAnimationFrame(tick);
      }
    };

    tick();

    return () => {
      disposed = true;
      window.cancelAnimationFrame(frameId);
      window.clearTimeout(frameId);
      window.removeEventListener('pointermove', onPointerMove);
      window.removeEventListener('scroll', onScroll);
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
    };
  }, []);

  return <div ref={containerRef} className="w-full h-full" aria-hidden="true" />;
}
