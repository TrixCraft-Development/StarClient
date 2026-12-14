import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import {
  type AnimatedCosmeticRig,
  buildAuraRig,
  buildHeadwearRig,
  buildPetRig,
  buildWingsRig,
  disposeCosmeticRig,
} from '../utils/cosmetic3dBuilders';

export type AnimationPose = 'idle' | 'walk' | 'run' | 'static';

interface Skin3DCanvasProps {
  skinCanvas: HTMLCanvasElement;
  textureVersion: number;
  variant: 'classic' | 'slim';
  showOverlay: boolean;
  pose: AnimationPose;
  capeDataUrl: string | null;
  capeWaveSpeed: number;
  capeWaveAmplitude: number;
  wingsId?: string | null;
  headwearId?: string | null;
  petId?: string | null;
  auraId?: string | null;
  auraIntensity?: string;
  paintMode: boolean;
  onPaintPixel?: (px: number, py: number, phase: 'down' | 'move') => void;
}

function setMinecraftBoxUvs(
  geo: THREE.BoxGeometry,
  u: number,
  v: number,
  w: number,
  h: number,
  d: number,
  texW = 64,
  texH = 64,
) {
  // BoxGeometry material groups: 0:+X(left), 1:-X(right), 2:+Y(top), 3:-Y(bottom), 4:+Z(front), 5:-Z(back)
  const faces: [number, number, number, number][] = [
    [u, v + d, d, h],               // +X (character left)
    [u + d + w, v + d, d, h],       // -X (character right)
    [u + d, v, w, d],               // +Y (top)
    [u + d + w, v, w, d],           // -Y (bottom)
    [u + d, v + d, w, h],           // +Z (front)
    [u + d + w + d, v + d, w, h],   // -Z (back)
  ];

  const uvAttr = geo.attributes.uv as THREE.BufferAttribute;
  for (let faceIdx = 0; faceIdx < 6; faceIdx++) {
    const [fx, fy, fw, fh] = faces[faceIdx];
    const u0 = fx / texW;
    const u1 = (fx + fw) / texW;
    const v1 = 1 - fy / texH;
    const v0 = 1 - (fy + fh) / texH;

    // 4 vertices per face in BoxGeometry
    const base = faceIdx * 4;
    uvAttr.setXY(base + 0, u0, v1);
    uvAttr.setXY(base + 1, u1, v1);
    uvAttr.setXY(base + 2, u0, v0);
    uvAttr.setXY(base + 3, u1, v0);
  }
  uvAttr.needsUpdate = true;
}

export function Skin3DCanvas({
  skinCanvas,
  textureVersion,
  variant,
  showOverlay,
  pose,
  capeDataUrl,
  capeWaveSpeed,
  capeWaveAmplitude,
  wingsId,
  headwearId,
  petId,
  auraId,
  auraIntensity = 'Normal',
  paintMode,
  onPaintPixel,
}: Skin3DCanvasProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const textureRef = useRef<THREE.CanvasTexture | null>(null);
  const capeTextureRef = useRef<THREE.Texture | null>(null);
  const capeMeshRef = useRef<THREE.Mesh | null>(null);
  const rootGroupRef = useRef<THREE.Group | null>(null);
  const headGroupRef = useRef<THREE.Group | null>(null);
  const wingsRigRef = useRef<AnimatedCosmeticRig | null>(null);
  const headwearRigRef = useRef<AnimatedCosmeticRig | null>(null);
  const petRigRef = useRef<AnimatedCosmeticRig | null>(null);
  const auraRigRef = useRef<AnimatedCosmeticRig | null>(null);

  const propsRef = useRef({
    pose,
    capeWaveSpeed,
    capeWaveAmplitude,
    paintMode,
    onPaintPixel,
  });
  propsRef.current = { pose, capeWaveSpeed, capeWaveAmplitude, paintMode, onPaintPixel };

  // Build scene cleanly whenever model variant or overlay visibility changes
  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const width = container.clientWidth || 380;
    const height = container.clientHeight || 460;

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(38, width / height, 0.1, 200);
    camera.position.set(0, 2, 46);

    const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
    renderer.setSize(width, height);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    container.innerHTML = '';
    container.appendChild(renderer.domElement);

    const ambient = new THREE.AmbientLight(0xffffff, 1.35);
    scene.add(ambient);
    const dirLight = new THREE.DirectionalLight(0xffffff, 0.75);
    dirLight.position.set(16, 28, 30);
    scene.add(dirLight);

    const tex = new THREE.CanvasTexture(skinCanvas);
    tex.magFilter = THREE.NearestFilter;
    tex.minFilter = THREE.NearestFilter;
    tex.colorSpace = THREE.SRGBColorSpace;
    tex.needsUpdate = true;
    textureRef.current = tex;

    const baseMat = new THREE.MeshLambertMaterial({ map: tex });
    const overlayMat = new THREE.MeshLambertMaterial({
      map: tex,
      transparent: true,
      alphaTest: 0.05,
      side: THREE.DoubleSide,
    });

    const root = new THREE.Group();
    scene.add(root);
    rootGroupRef.current = root;

    const armW = variant === 'slim' ? 3 : 4;
    const armOffsetX = variant === 'slim' ? 5.5 : 6;
    const paintableMeshes: THREE.Mesh[] = [];
    const disposables: (THREE.BufferGeometry | THREE.Material)[] = [baseMat, overlayMat];

    const addPart = (
      w: number,
      h: number,
      d: number,
      u: number,
      v: number,
      mat: THREE.Material,
      inflate = 0,
    ) => {
      const geo = new THREE.BoxGeometry(w + inflate, h + inflate, d + inflate);
      setMinecraftBoxUvs(geo, u, v, w, h, d, 64, 64);
      disposables.push(geo);
      const mesh = new THREE.Mesh(geo, mat);
      paintableMeshes.push(mesh);
      return mesh;
    };

    // Head pivot at neck y=8
    const headGroup = new THREE.Group();
    headGroup.position.set(0, 8, 0);
    headGroupRef.current = headGroup;
    const headBase = addPart(8, 8, 8, 0, 0, baseMat);
    headBase.position.y = 4;
    headGroup.add(headBase);
    if (showOverlay) {
      const hat = addPart(8, 8, 8, 32, 0, overlayMat, 0.65);
      hat.position.y = 4;
      headGroup.add(hat);
    }
    root.add(headGroup);

    // Body centered y=2
    const bodyBase = addPart(8, 12, 4, 16, 16, baseMat);
    bodyBase.position.y = 2;
    root.add(bodyBase);
    if (showOverlay) {
      const jacket = addPart(8, 12, 4, 16, 32, overlayMat, 0.45);
      jacket.position.y = 2;
      root.add(jacket);
    }

    // Right Arm (viewer-left, -X) pivot at shoulder y=8
    const rightArmGroup = new THREE.Group();
    rightArmGroup.position.set(-armOffsetX, 8, 0);
    const rArm = addPart(armW, 12, 4, 40, 16, baseMat);
    rArm.position.y = -6;
    rightArmGroup.add(rArm);
    if (showOverlay) {
      const rSleeve = addPart(armW, 12, 4, 40, 32, overlayMat, 0.45);
      rSleeve.position.y = -6;
      rightArmGroup.add(rSleeve);
    }
    root.add(rightArmGroup);

    // Left Arm (viewer-right, +X)
    const leftArmGroup = new THREE.Group();
    leftArmGroup.position.set(armOffsetX, 8, 0);
    const lArm = addPart(armW, 12, 4, 32, 48, baseMat);
    lArm.position.y = -6;
    leftArmGroup.add(lArm);
    if (showOverlay) {
      const lSleeve = addPart(armW, 12, 4, 48, 48, overlayMat, 0.45);
      lSleeve.position.y = -6;
      leftArmGroup.add(lSleeve);
    }
    root.add(leftArmGroup);

    // Right Leg (-X) pivot at hip y=-4
    const rightLegGroup = new THREE.Group();
    rightLegGroup.position.set(-2, -4, 0);
    const rLeg = addPart(4, 12, 4, 0, 16, baseMat);
    rLeg.position.y = -6;
    rightLegGroup.add(rLeg);
    if (showOverlay) {
      const rPants = addPart(4, 12, 4, 0, 32, overlayMat, 0.45);
      rPants.position.y = -6;
      rightLegGroup.add(rPants);
    }
    root.add(rightLegGroup);

    // Left Leg (+X)
    const leftLegGroup = new THREE.Group();
    leftLegGroup.position.set(2, -4, 0);
    const lLeg = addPart(4, 12, 4, 16, 48, baseMat);
    lLeg.position.y = -6;
    leftLegGroup.add(lLeg);
    if (showOverlay) {
      const lPants = addPart(4, 12, 4, 0, 48, overlayMat, 0.45);
      lPants.position.y = -6;
      leftLegGroup.add(lPants);
    }
    root.add(leftLegGroup);

    // 3D Cape attached to upper back
    const capeGeo = new THREE.BoxGeometry(10, 16, 1);
    setMinecraftBoxUvs(capeGeo, 0, 0, 10, 16, 1, 64, 32);
    const capeMat = new THREE.MeshLambertMaterial({ color: 0xffffff, visible: false });
    disposables.push(capeGeo, capeMat);
    const capePivot = new THREE.Group();
    capePivot.position.set(0, 8, -2.5);
    const capeMesh = new THREE.Mesh(capeGeo, capeMat);
    capeMesh.position.set(0, -8, -0.5);
    capePivot.add(capeMesh);
    root.add(capePivot);
    capeMeshRef.current = capeMesh;

    root.rotation.y = 0.45;
    root.rotation.x = 0.08;

    // Orbit + 3D Raycast Painting
    let isDragging = false;
    let isPainting = false;
    let prevX = 0;
    let prevY = 0;
    const raycaster = new THREE.Raycaster();
    const pointer = new THREE.Vector2();

    const tryRaycastPaint = (ev: PointerEvent, phase: 'down' | 'move') => {
      const rect = renderer.domElement.getBoundingClientRect();
      pointer.x = ((ev.clientX - rect.left) / rect.width) * 2 - 1;
      pointer.y = -((ev.clientY - rect.top) / rect.height) * 2 + 1;
      raycaster.setFromCamera(pointer, camera);
      const hits = raycaster.intersectObjects(paintableMeshes, false);
      if (hits.length > 0 && hits[0].uv) {
        const px = Math.min(63, Math.max(0, Math.floor(hits[0].uv.x * 64)));
        const py = Math.min(63, Math.max(0, Math.floor((1 - hits[0].uv.y) * 64)));
        propsRef.current.onPaintPixel?.(px, py, phase);
      }
    };

    const onDown = (ev: PointerEvent) => {
      if (propsRef.current.paintMode && ev.button === 0) {
        isPainting = true;
        tryRaycastPaint(ev, 'down');
        return;
      }
      isDragging = true;
      prevX = ev.clientX;
      prevY = ev.clientY;
    };

    const onMove = (ev: PointerEvent) => {
      if (isPainting) {
        tryRaycastPaint(ev, 'move');
        return;
      }
      if (!isDragging) return;
      const dx = ev.clientX - prevX;
      const dy = ev.clientY - prevY;
      prevX = ev.clientX;
      prevY = ev.clientY;
      root.rotation.y += dx * 0.012;
      root.rotation.x = Math.max(-0.9, Math.min(0.9, root.rotation.x + dy * 0.01));
    };

    const onUp = () => {
      isDragging = false;
      isPainting = false;
    };

    const onWheel = (ev: WheelEvent) => {
      ev.preventDefault();
      camera.position.z = Math.max(24, Math.min(80, camera.position.z + ev.deltaY * 0.03));
    };

    const dom = renderer.domElement;
    dom.addEventListener('pointerdown', onDown);
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
    dom.addEventListener('wheel', onWheel, { passive: false });

    const ro = new ResizeObserver(() => {
      if (!container) return;
      const w = container.clientWidth || 380;
      const h = container.clientHeight || 460;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    });
    ro.observe(container);

    let raf = 0;
    const startMs = performance.now();
    const renderLoop = (now: number) => {
      const t = (now - startMs) * 0.001;
      const cur = propsRef.current;

      if (cur.pose === 'static') {
        leftArmGroup.rotation.x = 0;
        rightArmGroup.rotation.x = 0;
        leftLegGroup.rotation.x = 0;
        rightLegGroup.rotation.x = 0;
        headGroup.rotation.y = 0;
      } else if (cur.pose === 'idle') {
        leftArmGroup.rotation.x = Math.sin(t * 1.4) * 0.06;
        rightArmGroup.rotation.x = -Math.sin(t * 1.4) * 0.06;
        leftLegGroup.rotation.x = 0;
        rightLegGroup.rotation.x = 0;
        headGroup.rotation.y = Math.sin(t * 0.8) * 0.14;
      } else {
        const speed = cur.pose === 'run' ? 8.5 : 4.2;
        const swing = cur.pose === 'run' ? 0.85 : 0.45;
        leftArmGroup.rotation.x = Math.sin(t * speed) * swing;
        rightArmGroup.rotation.x = -Math.sin(t * speed) * swing;
        leftLegGroup.rotation.x = -Math.sin(t * speed) * swing;
        rightLegGroup.rotation.x = Math.sin(t * speed) * swing;
        headGroup.rotation.y = 0;
      }

      const amp = Math.max(0.1, cur.capeWaveAmplitude);
      const spd = Math.max(0.1, cur.capeWaveSpeed);
      const baseTilt = cur.pose === 'run' ? 0.45 : cur.pose === 'walk' ? 0.25 : 0.1;
      capePivot.rotation.x = -baseTilt - Math.abs(Math.sin(t * 2.2 * spd)) * 0.12 * amp;

      wingsRigRef.current?.animate(t, cur.pose);
      headwearRigRef.current?.animate(t, cur.pose);
      petRigRef.current?.animate(t, cur.pose);
      auraRigRef.current?.animate(t, cur.pose);

      renderer.render(scene, camera);
      raf = requestAnimationFrame(renderLoop);
    };
    raf = requestAnimationFrame(renderLoop);

    return () => {
      cancelAnimationFrame(raf);
      ro.disconnect();
      dom.removeEventListener('pointerdown', onDown);
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
      dom.removeEventListener('wheel', onWheel);
      disposeCosmeticRig(wingsRigRef.current);
      wingsRigRef.current = null;
      disposeCosmeticRig(headwearRigRef.current);
      headwearRigRef.current = null;
      disposeCosmeticRig(petRigRef.current);
      petRigRef.current = null;
      disposeCosmeticRig(auraRigRef.current);
      auraRigRef.current = null;
      rootGroupRef.current = null;
      headGroupRef.current = null;
      tex.dispose();
      capeTextureRef.current?.dispose();
      capeTextureRef.current = null;
      disposables.forEach((d) => d.dispose());
      renderer.dispose();
    };
  }, [skinCanvas, variant, showOverlay]);

  // Refresh 3D skin texture instantaneously on paint strokes
  useEffect(() => {
    if (textureRef.current) {
      textureRef.current.needsUpdate = true;
    }
  }, [textureVersion]);

  // Update 3D cape texture cleanly without rebuilding the whole scene
  useEffect(() => {
    const mesh = capeMeshRef.current;
    if (!mesh) return;
    const mat = mesh.material as THREE.MeshLambertMaterial;
    if (!capeDataUrl) {
      mat.visible = false;
      mat.needsUpdate = true;
      return;
    }
    const img = new Image();
    img.onload = () => {
      capeTextureRef.current?.dispose();
      const cTex = new THREE.Texture(img);
      cTex.magFilter = THREE.NearestFilter;
      cTex.minFilter = THREE.NearestFilter;
      cTex.colorSpace = THREE.SRGBColorSpace;
      cTex.needsUpdate = true;
      capeTextureRef.current = cTex;
      mat.map = cTex;
      mat.visible = true;
      mat.needsUpdate = true;
    };
    img.src = capeDataUrl;
  }, [capeDataUrl, variant, showOverlay]);

  // Update 3D Wings without rebuilding scene
  useEffect(() => {
    disposeCosmeticRig(wingsRigRef.current);
    wingsRigRef.current = null;
    const root = rootGroupRef.current;
    if (!root || !wingsId || wingsId === 'none') return;
    const rig = buildWingsRig(wingsId);
    root.add(rig.group);
    wingsRigRef.current = rig;
    return () => {
      disposeCosmeticRig(wingsRigRef.current);
      if (wingsRigRef.current === rig) wingsRigRef.current = null;
    };
  }, [wingsId, variant, showOverlay]);

  // Update 3D Headwear attached to headGroup
  useEffect(() => {
    disposeCosmeticRig(headwearRigRef.current);
    headwearRigRef.current = null;
    const head = headGroupRef.current;
    if (!head || !headwearId || headwearId === 'none') return;
    const rig = buildHeadwearRig(headwearId);
    head.add(rig.group);
    headwearRigRef.current = rig;
    return () => {
      disposeCosmeticRig(headwearRigRef.current);
      if (headwearRigRef.current === rig) headwearRigRef.current = null;
    };
  }, [headwearId, variant, showOverlay]);

  // Update 3D Companion Pet beside player
  useEffect(() => {
    disposeCosmeticRig(petRigRef.current);
    petRigRef.current = null;
    const root = rootGroupRef.current;
    if (!root || !petId || petId === 'none') return;
    const rig = buildPetRig(petId);
    root.add(rig.group);
    petRigRef.current = rig;
    return () => {
      disposeCosmeticRig(petRigRef.current);
      if (petRigRef.current === rig) petRigRef.current = null;
    };
  }, [petId, variant, showOverlay]);

  // Update 3D Hybrid Aura around player
  useEffect(() => {
    disposeCosmeticRig(auraRigRef.current);
    auraRigRef.current = null;
    const root = rootGroupRef.current;
    if (!root || !auraId || auraId === 'none') return;
    const rig = buildAuraRig(auraId, auraIntensity);
    root.add(rig.group);
    auraRigRef.current = rig;
    return () => {
      disposeCosmeticRig(auraRigRef.current);
      if (auraRigRef.current === rig) auraRigRef.current = null;
    };
  }, [auraId, auraIntensity, variant, showOverlay]);

  return (
    <div
      ref={containerRef}
      className={`w-full h-full min-h-[380px] select-none ${
        paintMode ? 'cursor-crosshair' : 'cursor-grab active:cursor-grabbing'
      }`}
    />
  );
}
