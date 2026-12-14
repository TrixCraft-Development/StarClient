import * as THREE from 'three';
import type { AnimationPose } from '../components/Skin3DCanvas';

export interface AnimatedCosmeticRig {
  group: THREE.Group;
  disposables: (THREE.BufferGeometry | THREE.Material)[];
  animate: (t: number, pose: AnimationPose) => void;
}

const AERIAL_PETS = new Set([
  'pet_star_wisp',
  'pet_mini_dragon',
  'pet_cyber_drone',
  'pet_phoenix_chick',
]);

export function isAerialPet(petId: string | null | undefined): boolean {
  return Boolean(petId && AERIAL_PETS.has(petId));
}

function makeMat(
  disposables: (THREE.BufferGeometry | THREE.Material)[],
  hex: number,
  emissive = false,
  opacity = 1,
): THREE.MeshLambertMaterial {
  const mat = new THREE.MeshLambertMaterial({
    color: hex,
    emissive: emissive ? hex : 0x000000,
    emissiveIntensity: emissive ? 0.55 : 0,
    transparent: opacity < 1,
    opacity,
  });
  disposables.push(mat);
  return mat;
}

function addBox(
  parent: THREE.Object3D,
  disposables: (THREE.BufferGeometry | THREE.Material)[],
  cx: number,
  cy: number,
  cz: number,
  w: number,
  h: number,
  d: number,
  hex: number,
  emissive = false,
  opacity = 1,
): THREE.Mesh {
  const geo = new THREE.BoxGeometry(w, h, d);
  disposables.push(geo);
  const mesh = new THREE.Mesh(geo, makeMat(disposables, hex, emissive, opacity));
  mesh.position.set(cx, cy, cz);
  parent.add(mesh);
  return mesh;
}

export function disposeCosmeticRig(rig: AnimatedCosmeticRig | null | undefined) {
  if (!rig) return;
  rig.group.parent?.remove(rig.group);
  for (const d of rig.disposables) {
    d.dispose();
  }
}

// =============================================================================
// 1. 3D WINGS RIG (12 DESIGNS) — attached to root at upper back (0, 6.2, -2.3)
// =============================================================================

export function buildWingsRig(wingsId: string): AnimatedCosmeticRig {
  const group = new THREE.Group();
  group.position.set(0, 6.2, -2.3);
  const disposables: (THREE.BufferGeometry | THREE.Material)[] = [];

  const leftWing = new THREE.Group();
  leftWing.position.set(-1.0, 0, -0.2);
  const rightWing = new THREE.Group();
  rightWing.position.set(1.0, 0, -0.2);
  group.add(leftWing, rightWing);

  const spinGears: { obj: THREE.Object3D; dir: number }[] = [];
  const floatSegments: { obj: THREE.Object3D; baseY: number; phase: number }[] = [];

  if (wingsId !== 'celestial_starlight') {
    const spineHex =
      wingsId === 'cyber_mecha'
        ? 0x0f172a
        : wingsId === 'steampunk_clockwork'
        ? 0x78350f
        : wingsId === 'bone_wither'
        ? 0xd6d3d1
        : wingsId === 'dragon_void'
        ? 0x1e0a3c
        : wingsId === 'demon_flame'
        ? 0x18181b
        : wingsId === 'phoenix_solar'
        ? 0x991b1b
        : wingsId === 'frost_crystal'
        ? 0x38bdf8
        : 0xe2e8f0;
    addBox(group, disposables, 0, -0.3, -0.2, 2.0, 2.5, 0.8, spineHex);
  }

  for (let side = 0; side < 2; side++) {
    const sign = side === 0 ? -1 : 1;
    const pivot = side === 0 ? leftWing : rightWing;

    switch (wingsId) {
      case 'dragon_void': {
        addBox(pivot, disposables, sign * 2.8, 0.4, -0.3, 5.8, 1.0, 0.8, 0x181029);
        addBox(pivot, disposables, sign * 8.6, 2.8, -0.6, 7.2, 1.1, 1.0, 0x1e1338);
        addBox(pivot, disposables, sign * 5.6, -1.6, -0.6, 1.0, 8.2, 0.9, 0x181029);
        addBox(pivot, disposables, sign * 12.6, 0.2, -0.7, 2.4, 5.2, 0.9, 0x2e1065);
        addBox(pivot, disposables, sign * 5.4, 3.0, -0.6, 1.4, 1.3, 1.1, 0xa855f7, true);
        addBox(pivot, disposables, sign * 8.8, -0.7, -0.6, 3.8, 0.8, 0.6, 0xc084fc, true);
        addBox(pivot, disposables, sign * 2.9, -2.0, -0.5, 4.6, 4.8, 0.45, 0x2e1065);
        addBox(pivot, disposables, sign * 8.8, -0.8, -0.6, 6.2, 5.8, 0.45, 0x3b0764);
        break;
      }
      case 'demon_flame': {
        addBox(pivot, disposables, sign * 3.0, 0.3, -0.3, 6.0, 1.0, 0.8, 0x18181b);
        addBox(pivot, disposables, sign * 9.2, 3.0, -0.6, 7.4, 1.1, 0.9, 0x09090b);
        addBox(pivot, disposables, sign * 12.8, 4.0, -0.6, 1.3, 2.2, 0.8, 0x7f1d1d);
        addBox(pivot, disposables, sign * 3.2, -2.0, -0.5, 4.8, 4.2, 0.4, 0x450a0a);
        addBox(pivot, disposables, sign * 8.6, -0.6, -0.6, 5.8, 5.8, 0.45, 0x7f1d1d);
        addBox(pivot, disposables, sign * 3.4, -1.3, -0.5, 2.2, 0.8, 0.6, 0xf97316, true);
        addBox(pivot, disposables, sign * 8.6, 0.3, -0.6, 3.2, 0.9, 0.6, 0xfacc15, true);
        addBox(pivot, disposables, sign * 10.0, -2.2, -0.6, 1.9, 1.5, 0.55, 0xea580c, true);
        break;
      }
      case 'fairy_prismatic': {
        addBox(pivot, disposables, sign * 1.4, -0.1, -0.2, 2.2, 2.2, 0.6, 0xfde68a, true);
        addBox(pivot, disposables, sign * 6.4, 1.8, -0.4, 9.0, 4.8, 0.3, 0xf472b6, true, 0.72);
        addBox(pivot, disposables, sign * 8.6, 3.8, -0.45, 7.0, 3.2, 0.3, 0x67e8f9, true, 0.72);
        addBox(pivot, disposables, sign * 4.8, -3.4, -0.45, 6.4, 4.8, 0.3, 0xa855f7, true, 0.72);
        break;
      }
      case 'cyber_mecha': {
        addBox(pivot, disposables, sign * 2.1, -0.1, -0.3, 3.6, 2.8, 1.2, 0x1e293b);
        addBox(pivot, disposables, sign * 7.8, 2.7, -0.5, 8.6, 2.2, 0.8, 0x0f172a);
        addBox(pivot, disposables, sign * 6.8, -0.1, -0.55, 7.2, 2.2, 0.8, 0x1e293b);
        addBox(pivot, disposables, sign * 5.6, -2.9, -0.6, 5.4, 2.0, 0.75, 0x334155);
        addBox(pivot, disposables, sign * 8.0, 3.6, -0.5, 8.6, 0.7, 0.9, 0x22d3ee, true);
        addBox(pivot, disposables, sign * 7.0, 0.8, -0.55, 7.2, 0.7, 0.9, 0x38bdf8, true);
        addBox(pivot, disposables, sign * 5.8, -2.0, -0.6, 5.6, 0.7, 0.85, 0x22d3ee, true);
        addBox(pivot, disposables, sign * 1.9, -0.1, -0.4, 1.3, 1.3, 1.35, 0x38bdf8, true);
        break;
      }
      case 'phoenix_solar': {
        addBox(pivot, disposables, sign * 2.8, 0.3, -0.3, 5.2, 2.5, 0.9, 0x991b1b);
        addBox(pivot, disposables, sign * 8.8, 3.2, -0.5, 9.0, 2.6, 0.8, 0xdc2626);
        addBox(pivot, disposables, sign * 7.6, 0.0, -0.55, 8.2, 2.6, 0.75, 0xf97316);
        addBox(pivot, disposables, sign * 5.8, -2.9, -0.6, 7.0, 2.5, 0.7, 0xfacc15, true);
        addBox(pivot, disposables, sign * 12.8, 4.1, -0.5, 2.8, 1.9, 0.85, 0xfde047, true);
        addBox(pivot, disposables, sign * 11.4, -0.1, -0.55, 2.6, 1.7, 0.8, 0xfef08a, true);
        break;
      }
      case 'frost_crystal': {
        addBox(pivot, disposables, sign * 1.9, 0.0, -0.3, 3.2, 1.9, 0.9, 0x0ea5e9, true);
        addBox(pivot, disposables, sign * 3.7, 0.3, -0.45, 2.9, 5.8, 0.6, 0xe0f2fe);
        addBox(pivot, disposables, sign * 5.1, 2.8, -0.45, 3.2, 5.0, 0.65, 0x38bdf8, true, 0.78);
        addBox(pivot, disposables, sign * 8.6, 2.9, -0.55, 4.4, 3.2, 0.65, 0x7dd3fc, true, 0.78);
        addBox(pivot, disposables, sign * 7.5, -1.7, -0.6, 4.8, 3.4, 0.6, 0x38bdf8, false, 0.78);
        addBox(pivot, disposables, sign * 4.8, -4.2, -0.65, 3.8, 4.0, 0.55, 0xe0f2fe, true, 0.78);
        break;
      }
      case 'celestial_starlight': {
        const seg1 = addBox(pivot, disposables, sign * 2.7, -0.1, -0.4, 2.2, 2.8, 0.7, 0xfde047, true);
        const seg2 = addBox(pivot, disposables, sign * 6.8, 2.5, -0.55, 4.2, 2.6, 0.7, 0x38bdf8, true);
        const seg3 = addBox(pivot, disposables, sign * 11.6, 4.1, -0.65, 3.5, 2.5, 0.7, 0xa855f7, true);
        const seg4 = addBox(pivot, disposables, sign * 6.0, -2.4, -0.55, 3.2, 2.8, 0.65, 0x818cf8, true);
        const seg5 = addBox(pivot, disposables, sign * 9.7, -3.7, -0.65, 2.9, 2.8, 0.65, 0xfacc15, true);
        floatSegments.push(
          { obj: seg1, baseY: -0.1, phase: 0 },
          { obj: seg2, baseY: 2.5, phase: 1.1 },
          { obj: seg3, baseY: 4.1, phase: 2.2 },
          { obj: seg4, baseY: -2.4, phase: 1.4 },
          { obj: seg5, baseY: -3.7, phase: 2.6 },
        );
        break;
      }
      case 'monarch_butterfly': {
        addBox(pivot, disposables, sign * 6.0, 1.9, -0.45, 10.8, 5.1, 0.5, 0x18181b);
        addBox(pivot, disposables, sign * 5.8, 1.9, -0.45, 9.1, 3.8, 0.65, 0xf97316);
        addBox(pivot, disposables, sign * 7.5, 2.0, -0.45, 3.5, 2.2, 0.75, 0xfacc15);
        addBox(pivot, disposables, sign * 10.2, 3.2, -0.45, 1.3, 1.3, 0.8, 0xfef3c7, true);
        addBox(pivot, disposables, sign * 4.4, -3.5, -0.5, 7.2, 5.1, 0.5, 0x18181b);
        addBox(pivot, disposables, sign * 4.2, -3.3, -0.5, 5.6, 3.8, 0.65, 0xfb923c);
        addBox(pivot, disposables, sign * 4.4, -3.4, -0.5, 2.4, 1.8, 0.75, 0xfde047);
        break;
      }
      case 'bone_wither': {
        addBox(pivot, disposables, sign * 3.0, 0.2, -0.4, 6.0, 1.1, 0.8, 0xd6d3d1);
        addBox(pivot, disposables, sign * 9.1, 3.3, -0.55, 7.3, 1.3, 0.9, 0xe7e5e4);
        addBox(pivot, disposables, sign * 12.5, 4.0, -0.55, 1.3, 2.2, 0.8, 0x18181b);
        addBox(pivot, disposables, sign * 5.9, -1.3, -0.55, 1.0, 8.3, 0.7, 0xd6d3d1);
        addBox(pivot, disposables, sign * 8.4, -0.8, -0.6, 1.0, 7.3, 0.7, 0xa8a29e);
        addBox(pivot, disposables, sign * 11.0, -0.2, -0.6, 1.0, 6.0, 0.7, 0x78716c);
        addBox(pivot, disposables, sign * 5.8, 3.2, -0.55, 1.6, 1.6, 1.0, 0x27272a);
        break;
      }
      case 'sakura_petals': {
        addBox(pivot, disposables, sign * 3.0, 0.5, -0.4, 5.4, 0.95, 0.65, 0x5c4033);
        addBox(pivot, disposables, sign * 7.6, 2.7, -0.5, 5.8, 0.95, 0.65, 0x5c4033);
        addBox(pivot, disposables, sign * 4.5, 1.1, -0.45, 5.1, 4.8, 0.6, 0xf472b6);
        addBox(pivot, disposables, sign * 9.2, 2.7, -0.55, 6.4, 4.8, 0.65, 0xfbcfe8);
        addBox(pivot, disposables, sign * 6.2, -2.5, -0.55, 5.4, 3.8, 0.6, 0xf472b6);
        addBox(pivot, disposables, sign * 10.5, 3.2, -0.5, 1.9, 1.9, 0.8, 0xfce7f3, true);
        break;
      }
      case 'steampunk_clockwork': {
        addBox(pivot, disposables, sign * 3.2, 0.3, -0.35, 5.7, 1.3, 0.9, 0xd97706);
        addBox(pivot, disposables, sign * 8.9, 3.1, -0.55, 7.6, 1.4, 0.8, 0xb45309);
        addBox(pivot, disposables, sign * 7.6, 0.8, -0.6, 7.6, 2.2, 0.55, 0xfbbf24);
        addBox(pivot, disposables, sign * 6.4, -1.8, -0.65, 6.4, 2.1, 0.55, 0xd97706);
        addBox(pivot, disposables, sign * 4.6, -4.1, -0.7, 4.8, 1.9, 0.5, 0x92400e);

        const gear = new THREE.Group();
        gear.position.set(sign * 3.8, 0.0, -1.0);
        addBox(gear, disposables, 0, 0, 0, 2.6, 2.6, 0.5, 0xf59e0b);
        addBox(gear, disposables, 0, 0, 0, 3.8, 0.8, 0.4, 0xfcd34d);
        addBox(gear, disposables, 0, 0, 0, 0.8, 3.8, 0.4, 0xfcd34d);
        addBox(gear, disposables, 0, 0, -0.08, 1.0, 1.0, 0.6, 0x38bdf8, true);
        pivot.add(gear);
        spinGears.push({ obj: gear, dir: sign });
        break;
      }
      default: {
        // angel_light
        addBox(pivot, disposables, sign * 2.9, 0.3, -0.3, 5.1, 1.3, 0.9, 0xf8fafc);
        addBox(pivot, disposables, sign * 8.6, 3.0, -0.5, 8.3, 2.2, 0.75, 0xffffff);
        addBox(pivot, disposables, sign * 7.2, 0.3, -0.55, 8.0, 2.5, 0.7, 0xe0f2fe);
        addBox(pivot, disposables, sign * 5.6, -2.5, -0.6, 6.7, 2.5, 0.65, 0xbae6fd);
        addBox(pivot, disposables, sign * 3.8, -5.0, -0.65, 4.5, 2.1, 0.6, 0x7dd3fc, true);
        addBox(pivot, disposables, sign * 3.3, 1.0, -0.25, 4.8, 0.8, 1.0, 0xfde047, true);
        break;
      }
    }
  }

  return {
    group,
    disposables,
    animate(t, pose) {
      const speed = pose === 'run' ? 6.2 : pose === 'walk' ? 3.8 : 2.1;
      const amp = pose === 'run' ? 0.34 : pose === 'walk' ? 0.24 : 0.14;
      const base = pose === 'run' ? 0.48 : 0.36;
      const flap = Math.sin(t * speed) * amp;
      leftWing.rotation.y = -(base + flap);
      rightWing.rotation.y = base + flap;

      for (const g of spinGears) {
        g.obj.rotation.z = g.dir * t * 2.8;
      }
      for (const fs of floatSegments) {
        fs.obj.position.y = fs.baseY + Math.sin(t * 3.4 + fs.phase) * 0.55;
      }
    },
  };
}

// =============================================================================
// 2. 3D ARTICULATED HEADWEAR RIG (12 DESIGNS) — attached to headGroup (y in 0..8, +Z front)
// =============================================================================

export function buildHeadwearRig(headwearId: string): AnimatedCosmeticRig {
  const group = new THREE.Group();
  const disposables: (THREE.BufferGeometry | THREE.Material)[] = [];
  const animHooks: ((t: number) => void)[] = [];

  switch (headwearId) {
    case 'angel_halo': {
      const halo = new THREE.Group();
      halo.position.set(0, 10.2, 0);
      addBox(halo, disposables, 0, 0, 3.4, 7.6, 1.0, 1.0, 0xfacc15, true);
      addBox(halo, disposables, 0, 0, -3.4, 7.6, 1.0, 1.0, 0xfacc15, true);
      addBox(halo, disposables, -3.4, 0, 0, 1.0, 1.0, 5.8, 0xfef08a, true);
      addBox(halo, disposables, 3.4, 0, 0, 1.0, 1.0, 5.8, 0xfef08a, true);
      group.add(halo);
      animHooks.push((t) => {
        halo.position.y = 10.2 + Math.sin(t * 3.0) * 0.35;
        halo.rotation.y = t * 0.9;
      });
      break;
    }
    case 'demon_horns': {
      for (const s of [-1, 1]) {
        addBox(group, disposables, s * 2.3, 8.6, 1.5, 1.5, 1.5, 1.5, 0x18181b);
        addBox(group, disposables, s * 3.4, 9.8, 2.1, 1.2, 1.6, 1.3, 0x991b1b);
        addBox(group, disposables, s * 4.0, 11.1, 3.0, 0.85, 1.7, 1.1, 0xef4444, true);
      }
      break;
    }
    case 'ninja_bandana': {
      addBox(group, disposables, 0, 6.2, 4.15, 8.6, 1.45, 0.5, 0x0f172a);
      addBox(group, disposables, 0, 6.2, -4.15, 8.6, 1.45, 0.5, 0x0f172a);
      addBox(group, disposables, -4.15, 6.2, 0, 0.5, 1.45, 8.6, 0x0f172a);
      addBox(group, disposables, 4.15, 6.2, 0, 0.5, 1.45, 8.6, 0x0f172a);
      addBox(group, disposables, 0, 6.2, 4.42, 3.5, 1.6, 0.35, 0x94a3b8);
      addBox(group, disposables, 0, 6.2, 4.55, 2.2, 0.65, 0.25, 0x38bdf8, true);
      addBox(group, disposables, 0, 6.2, -4.5, 1.6, 1.1, 0.9, 0x0ea5e9);
      const tail1 = addBox(group, disposables, -0.8, 4.0, -4.8, 1.1, 3.5, 0.6, 0x0f172a);
      const tail2 = addBox(group, disposables, 0.8, 4.3, -4.9, 1.1, 2.9, 0.6, 0x1e293b);
      animHooks.push((t) => {
        const sway = Math.sin(t * 5.2) * 0.7;
        tail1.position.x = -0.8 + sway;
        tail2.position.x = 0.8 - sway * 0.8;
      });
      break;
    }
    case 'cat_ears': {
      const rightEar = new THREE.Group();
      rightEar.position.set(2.55, 8.0, 0.3);
      for (const s of [-1, 1]) {
        const ear = s === -1 ? new THREE.Group() : rightEar;
        if (s === -1) ear.position.set(-2.55, 8.0, 0.3);
        ear.rotation.z = -s * 0.18;
        addBox(ear, disposables, 0, 0.9, 0, 2.1, 1.9, 1.3, 0x1e293b);
        addBox(ear, disposables, 0, 2.2, 0, 1.35, 1.0, 1.0, 0x1e293b);
        addBox(ear, disposables, 0, 1.2, 0.6, 1.1, 1.7, 0.35, 0xf472b6);
        group.add(ear);
      }
      animHooks.push((t) => {
        rightEar.rotation.z = -(0.18 + Math.sin(t * 3.8) * 0.06);
      });
      break;
    }
    case 'royal_crown': {
      addBox(group, disposables, 0, 8.6, 4.05, 8.6, 1.6, 0.65, 0xfacc15);
      addBox(group, disposables, 0, 8.6, -4.05, 8.6, 1.6, 0.65, 0xfacc15);
      addBox(group, disposables, -4.05, 8.6, 0, 0.65, 1.6, 8.6, 0xeab308);
      addBox(group, disposables, 4.05, 8.6, 0, 0.65, 1.6, 8.6, 0xeab308);
      addBox(group, disposables, 0, 8.4, 0, 7.0, 1.1, 7.0, 0x991b1b);
      for (const sx of [-1, 0, 1]) {
        addBox(group, disposables, sx * 3.0, 10.2, 4.0, 1.2, 1.7, 0.7, 0xfef08a, true);
        addBox(group, disposables, sx * 3.0, 10.2, -4.0, 1.2, 1.7, 0.7, 0xfacc15);
      }
      addBox(group, disposables, 0, 8.6, 4.45, 1.1, 1.1, 0.45, 0xef4444, true);
      addBox(group, disposables, -2.55, 8.6, 4.45, 0.75, 0.75, 0.4, 0x38bdf8, true);
      addBox(group, disposables, 2.55, 8.6, 4.45, 0.75, 0.75, 0.4, 0x38bdf8, true);
      break;
    }
    case 'gaming_headset': {
      addBox(group, disposables, 0, 8.35, 0, 8.8, 0.85, 1.75, 0x1e293b);
      addBox(group, disposables, 0, 8.7, 0, 4.5, 0.45, 1.9, 0x334155);
      for (const s of [-1, 1]) {
        addBox(group, disposables, s * 4.25, 6.2, 0, 0.65, 4.2, 1.1, 0x334155);
        addBox(group, disposables, s * 4.55, 3.7, 0, 1.1, 3.2, 3.2, 0x0f172a);
        addBox(
          group,
          disposables,
          s * 5.15,
          3.7,
          0,
          0.35,
          1.9,
          1.9,
          s < 0 ? 0x22d3ee : 0xa855f7,
          true,
        );
      }
      addBox(group, disposables, -4.4, 2.5, 2.2, 0.8, 0.65, 3.2, 0x475569);
      addBox(group, disposables, -3.3, 2.35, 4.2, 2.1, 0.75, 0.95, 0x1e293b);
      addBox(group, disposables, -2.15, 2.35, 4.3, 0.8, 0.65, 0.8, 0x22d3ee, true);
      break;
    }
    case 'wizard_hat': {
      addBox(group, disposables, 0, 7.5, 0, 14.0, 0.75, 14.0, 0x4c1d95);
      addBox(group, disposables, 0, 8.3, 0, 8.6, 1.0, 8.6, 0x6d28d9);
      addBox(group, disposables, 0, 8.3, 4.15, 8.8, 0.75, 0.5, 0xfacc15, true);
      addBox(group, disposables, 0, 9.8, 0, 6.7, 2.1, 6.4, 0x5b21b6);
      addBox(group, disposables, 0, 12.0, -0.5, 4.5, 2.2, 4.2, 0x6d28d9);
      addBox(group, disposables, 0.1, 14.1, -1.4, 2.4, 1.9, 2.7, 0x7c3aed);
      addBox(group, disposables, -1.75, 10.1, 3.3, 0.75, 0.75, 0.35, 0xfde047, true);
      addBox(group, disposables, 1.3, 12.0, 1.7, 0.65, 0.65, 0.35, 0x38bdf8, true);
      break;
    }
    case 'samurai_kabuto': {
      addBox(group, disposables, 0, 7.3, -0.15, 9.0, 2.7, 8.9, 0x18181b);
      addBox(group, disposables, 0, 8.75, -0.15, 8.3, 0.85, 8.3, 0x991b1b);
      addBox(group, disposables, -4.4, 4.3, -2.1, 1.1, 3.5, 5.4, 0x7f1d1d);
      addBox(group, disposables, 4.4, 4.3, -2.1, 1.1, 3.5, 5.4, 0x7f1d1d);
      addBox(group, disposables, 0, 4.2, -4.4, 9.0, 3.7, 1.1, 0x991b1b);
      addBox(group, disposables, 0, 7.2, 4.6, 1.6, 1.3, 0.5, 0xfacc15, true);
      addBox(group, disposables, -3.05, 9.1, 4.5, 1.6, 3.5, 0.65, 0xfacc15, true);
      addBox(group, disposables, 3.05, 9.1, 4.5, 1.6, 3.5, 0.65, 0xfacc15, true);
      addBox(group, disposables, 0, 7.6, 4.5, 5.8, 1.1, 0.5, 0xfef08a, true);
      break;
    }
    case 'cyber_visor': {
      addBox(group, disposables, -4.15, 4.1, 1.0, 0.5, 1.45, 7.0, 0x0f172a);
      addBox(group, disposables, 4.15, 4.1, 1.0, 0.5, 1.45, 7.0, 0x0f172a);
      addBox(group, disposables, -4.35, 4.1, -0.8, 0.5, 1.1, 1.45, 0x22d3ee, true);
      addBox(group, disposables, 4.35, 4.1, -0.8, 0.5, 1.1, 1.45, 0xa855f7, true);
      addBox(group, disposables, 0, 4.1, 4.3, 8.5, 1.9, 0.6, 0x06b6d4, true, 0.8);
      addBox(group, disposables, -2.0, 4.1, 4.62, 2.4, 0.5, 0.2, 0xe0f2fe, true);
      break;
    }
    case 'straw_hat': {
      addBox(group, disposables, 0, 7.3, 0, 14.4, 0.65, 14.4, 0xfacc15);
      addBox(group, disposables, 0, 8.0, 0, 9.1, 0.8, 9.1, 0xdc2626);
      addBox(group, disposables, 0, 9.25, 0, 8.6, 1.7, 8.6, 0xfde047);
      addBox(group, disposables, 0, 10.35, 0, 7.0, 0.5, 7.0, 0xeab308);
      break;
    }
    case 'bunny_ears': {
      const rightEar = new THREE.Group();
      for (const s of [-1, 1]) {
        const ear = s === -1 ? new THREE.Group() : rightEar;
        ear.position.set(s * 2.25, 8.0, 0.3);
        ear.rotation.z = -s * 0.14;
        addBox(ear, disposables, 0, 2.6, 0, 1.75, 5.6, 1.1, 0xf8fafc);
        addBox(ear, disposables, 0, 2.6, 0.52, 0.95, 4.2, 0.25, 0xf472b6);
        addBox(ear, disposables, 0, 5.8, 0.7, 1.6, 1.3, 1.1, 0xffffff);
        group.add(ear);
      }
      animHooks.push((t) => {
        rightEar.rotation.x = Math.sin(t * 4.5) * 0.12;
      });
      break;
    }
    case 'astral_orbit': {
      const orbit = new THREE.Group();
      orbit.position.set(0, 10.1, 0);
      for (let i = 0; i < 4; i++) {
        const ang = (i * Math.PI) / 2;
        const px = Math.cos(ang) * 5.1;
        const pz = Math.sin(ang) * 5.1;
        const col = i % 2 === 0 ? 0xfde047 : 0x38bdf8;
        addBox(orbit, disposables, px, 0, pz, 1.1, 1.1, 1.1, col, true);
        addBox(orbit, disposables, px, 0, pz, 1.75, 0.48, 0.48, col, true);
        addBox(orbit, disposables, px, 0, pz, 0.48, 1.75, 0.48, col, true);
      }
      addBox(orbit, disposables, 0, 1.6, 0, 1.45, 1.45, 1.45, 0xa855f7, true);
      group.add(orbit);
      animHooks.push((t) => {
        orbit.rotation.y = t * 1.6;
      });
      break;
    }
  }

  return {
    group,
    disposables,
    animate(t) {
      for (const h of animHooks) h(t);
    },
  };
}

// =============================================================================
// 3. 3D ARTICULATED PET RIG (8 DESIGNS: 4 AERIAL + 4 GROUND)
// Minecraft pixel scale = 16 units per block
// =============================================================================

export function buildPetRig(petId: string): AnimatedCosmeticRig {
  const S = 16;
  const aerial = isAerialPet(petId);
  const group = new THREE.Group();
  const baseY = aerial ? 8.0 : -16.0;
  group.position.set(-11.2, baseY, 1.8);
  group.rotation.y = 0.25;

  const disposables: (THREE.BufferGeometry | THREE.Material)[] = [];
  const animHooks: ((t: number, pose: AnimationPose) => void)[] = [];

  switch (petId) {
    case 'pet_star_wisp': {
      const core = new THREE.Group();
      addBox(core, disposables, 0, 0, 0, 0.2 * S, 0.2 * S, 0.2 * S, 0xfde047, true);
      addBox(core, disposables, 0, 0, 0, 0.28 * S, 0.09 * S, 0.09 * S, 0x38bdf8, true);
      addBox(core, disposables, 0, 0, 0, 0.09 * S, 0.28 * S, 0.09 * S, 0x38bdf8, true);
      addBox(core, disposables, -0.05 * S, 0.02 * S, 0.105 * S, 0.03 * S, 0.04 * S, 0.02 * S, 0x0f172a);
      addBox(core, disposables, 0.05 * S, 0.02 * S, 0.105 * S, 0.03 * S, 0.04 * S, 0.02 * S, 0x0f172a);
      const ring = new THREE.Group();
      ring.rotation.x = 0.45;
      addBox(ring, disposables, 0.24 * S, 0, 0, 0.055 * S, 0.055 * S, 0.055 * S, 0xa855f7, true);
      addBox(ring, disposables, -0.24 * S, 0, 0, 0.055 * S, 0.055 * S, 0.055 * S, 0x22d3ee, true);
      group.add(core, ring);
      animHooks.push((t) => {
        core.rotation.y = t * 1.4;
        ring.rotation.y = t * 3.0;
        group.position.y = baseY + Math.sin(t * 3.2) * 0.9;
      });
      break;
    }
    case 'pet_mini_dragon': {
      addBox(group, disposables, 0, 0, 0, 0.18 * S, 0.14 * S, 0.28 * S, 0x18181b);
      addBox(group, disposables, 0, 0.09 * S, 0, 0.04 * S, 0.04 * S, 0.22 * S, 0x64748b);
      addBox(group, disposables, 0, 0.08 * S, 0.18 * S, 0.16 * S, 0.14 * S, 0.16 * S, 0x1e1b2e);
      addBox(group, disposables, 0, 0.04 * S, 0.28 * S, 0.1 * S, 0.07 * S, 0.09 * S, 0x27272a);
      addBox(group, disposables, -0.05 * S, 0.18 * S, 0.16 * S, 0.035 * S, 0.07 * S, 0.035 * S, 0x94a3b8);
      addBox(group, disposables, 0.05 * S, 0.18 * S, 0.16 * S, 0.035 * S, 0.07 * S, 0.035 * S, 0x94a3b8);
      addBox(group, disposables, -0.055 * S, 0.09 * S, 0.262 * S, 0.04 * S, 0.025 * S, 0.015 * S, 0xc084fc, true);
      addBox(group, disposables, 0.055 * S, 0.09 * S, 0.262 * S, 0.04 * S, 0.025 * S, 0.015 * S, 0xc084fc, true);
      addBox(group, disposables, 0, 0.01 * S, -0.22 * S, 0.06 * S, 0.06 * S, 0.18 * S, 0x18181b);
      addBox(group, disposables, 0, 0.03 * S, -0.33 * S, 0.04 * S, 0.04 * S, 0.06 * S, 0xa855f7, true);
      const lWing = new THREE.Group();
      const rWing = new THREE.Group();
      for (const s of [-1, 1]) {
        const w = s === -1 ? lWing : rWing;
        w.position.set(s * 0.09 * S, 0.06 * S, 0.02 * S);
        addBox(w, disposables, s * 0.13 * S, 0.015 * S, 0, 0.26 * S, 0.03 * S, 0.09 * S, 0x475569);
        addBox(w, disposables, s * 0.13 * S, -0.005 * S, -0.08 * S, 0.23 * S, 0.025 * S, 0.12 * S, 0x3b0764);
        group.add(w);
      }
      animHooks.push((t) => {
        const f = Math.sin(t * 9.0) * 0.55;
        lWing.rotation.z = -f;
        rWing.rotation.z = f;
        group.position.y = baseY + Math.sin(t * 2.8) * 0.7;
      });
      break;
    }
    case 'pet_cyber_drone': {
      addBox(group, disposables, 0, 0, 0, 0.24 * S, 0.14 * S, 0.24 * S, 0x1e293b);
      addBox(group, disposables, 0, 0.08 * S, 0, 0.16 * S, 0.04 * S, 0.16 * S, 0x334155);
      addBox(group, disposables, 0, 0, 0.125 * S, 0.16 * S, 0.06 * S, 0.02 * S, 0x22d3ee, true);
      const rotors: THREE.Group[] = [];
      for (const sx of [-1, 1]) {
        for (const sz of [-1, 1]) {
          addBox(group, disposables, sx * 0.15 * S, 0.03 * S, sz * 0.15 * S, 0.12 * S, 0.03 * S, 0.03 * S, 0x475569);
          const rot = new THREE.Group();
          rot.position.set(sx * 0.2 * S, 0.06 * S, sz * 0.2 * S);
          addBox(rot, disposables, 0, 0, 0, 0.15 * S, 0.015 * S, 0.025 * S, 0x38bdf8, true);
          group.add(rot);
          rotors.push(rot);
        }
      }
      animHooks.push((t) => {
        for (const r of rotors) r.rotation.y = t * 16.0;
        group.position.y = baseY + Math.sin(t * 3.8) * 0.65;
      });
      break;
    }
    case 'pet_phoenix_chick': {
      addBox(group, disposables, 0, 0, 0, 0.2 * S, 0.18 * S, 0.22 * S, 0xea580c);
      addBox(group, disposables, 0, 0.06 * S, 0.04 * S, 0.16 * S, 0.14 * S, 0.18 * S, 0xfacc15, true);
      addBox(group, disposables, 0, 0.14 * S, 0.04 * S, 0.05 * S, 0.1 * S, 0.1 * S, 0xef4444, true);
      addBox(group, disposables, 0, 0.03 * S, 0.14 * S, 0.07 * S, 0.05 * S, 0.07 * S, 0xfde047, true);
      addBox(group, disposables, -0.055 * S, 0.07 * S, 0.132 * S, 0.03 * S, 0.03 * S, 0.015 * S, 0x18181b);
      addBox(group, disposables, 0.055 * S, 0.07 * S, 0.132 * S, 0.03 * S, 0.03 * S, 0.015 * S, 0x18181b);
      addBox(group, disposables, 0, 0.05 * S, -0.16 * S, 0.09 * S, 0.07 * S, 0.12 * S, 0xf97316, true);
      const lWing = new THREE.Group();
      const rWing = new THREE.Group();
      for (const s of [-1, 1]) {
        const w = s === -1 ? lWing : rWing;
        w.position.set(s * 0.1 * S, 0.04 * S, 0);
        addBox(w, disposables, s * 0.09 * S, 0, 0, 0.18 * S, 0.04 * S, 0.1 * S, 0xfde047, true);
        group.add(w);
      }
      animHooks.push((t) => {
        const f = Math.sin(t * 8.5) * 0.5;
        lWing.rotation.z = -f;
        rWing.rotation.z = f;
        group.position.y = baseY + Math.sin(t * 3.4) * 0.65;
      });
      break;
    }
    case 'pet_mini_golem': {
      addBox(group, disposables, 0, 0.3 * S, 0, 0.3 * S, 0.28 * S, 0.2 * S, 0xcbd5e1);
      addBox(group, disposables, -0.08 * S, 0.31 * S, 0.095 * S, 0.11 * S, 0.14 * S, 0.025 * S, 0x22c55e);
      addBox(group, disposables, 0, 0.53 * S, 0.01 * S, 0.2 * S, 0.18 * S, 0.2 * S, 0xe2e8f0);
      addBox(group, disposables, 0, 0.48 * S, 0.125 * S, 0.05 * S, 0.09 * S, 0.04 * S, 0x94a3b8);
      addBox(group, disposables, -0.045 * S, 0.55 * S, 0.115 * S, 0.035 * S, 0.03 * S, 0.015 * S, 0xef4444, true);
      addBox(group, disposables, 0.045 * S, 0.55 * S, 0.115 * S, 0.035 * S, 0.03 * S, 0.015 * S, 0xef4444, true);

      const arms: { obj: THREE.Group; side: number }[] = [];
      for (const s of [-1, 1]) {
        const arm = new THREE.Group();
        arm.position.set(s * 0.19 * S, 0.4 * S, 0);
        addBox(arm, disposables, 0, -0.12 * S, 0, 0.08 * S, 0.28 * S, 0.09 * S, 0xcbd5e1);
        if (s < 0) {
          addBox(arm, disposables, 0, -0.18 * S, 0.06 * S, 0.03 * S, 0.12 * S, 0.03 * S, 0x16a34a);
          addBox(arm, disposables, 0, -0.1 * S, 0.06 * S, 0.075 * S, 0.065 * S, 0.075 * S, 0xef4444, true);
        }
        group.add(arm);
        arms.push({ obj: arm, side: s });
      }
      const legs: { obj: THREE.Group; side: number }[] = [];
      for (const s of [-1, 1]) {
        const leg = new THREE.Group();
        leg.position.set(s * 0.075 * S, 0.16 * S, 0);
        addBox(leg, disposables, 0, -0.08 * S, 0, 0.09 * S, 0.16 * S, 0.09 * S, 0x94a3b8);
        group.add(leg);
        legs.push({ obj: leg, side: s });
      }
      animHooks.push((t, pose) => {
        const spd = pose === 'run' ? 8.5 : pose === 'walk' ? 4.5 : 0;
        const sw = pose === 'run' ? 0.65 : pose === 'walk' ? 0.4 : 0;
        const val = spd > 0 ? Math.sin(t * spd) * sw : 0;
        for (const l of legs) l.obj.rotation.x = l.side * val;
        for (const a of arms) a.obj.rotation.x = a.side < 0 ? -0.35 + val * 0.4 : a.side * val * 0.6;
      });
      break;
    }
    default: {
      const bodyCol =
        petId === 'pet_arctic_fox' ? 0xf8fafc : petId === 'pet_calico_cat' ? 0xfef3c7 : 0xe2e8f0;
      const accentCol =
        petId === 'pet_arctic_fox' ? 0xbae6fd : petId === 'pet_calico_cat' ? 0xf97316 : 0xcbd5e1;
      const eyeCol =
        petId === 'pet_arctic_fox' ? 0x0284c7 : petId === 'pet_calico_cat' ? 0x18181b : 0x0f172a;

      addBox(group, disposables, 0, 0.225 * S, -0.01 * S, 0.22 * S, 0.17 * S, 0.32 * S, bodyCol);
      if (petId === 'pet_mini_wolf') {
        addBox(group, disposables, 0, 0.235 * S, 0.135 * S, 0.23 * S, 0.17 * S, 0.05 * S, 0xdc2626);
      } else if (petId === 'pet_calico_cat') {
        addBox(group, disposables, -0.045 * S, 0.255 * S, -0.04 * S, 0.135 * S, 0.115 * S, 0.16 * S, 0xf97316);
        addBox(group, disposables, 0.06 * S, 0.24 * S, -0.1 * S, 0.105 * S, 0.12 * S, 0.12 * S, 0x292524);
      } else {
        addBox(group, disposables, 0, 0.24 * S, 0.115 * S, 0.235 * S, 0.16 * S, 0.09 * S, accentCol);
      }
      addBox(group, disposables, 0, 0.345 * S, 0.23 * S, 0.21 * S, 0.17 * S, 0.18 * S, bodyCol);
      addBox(group, disposables, 0, 0.305 * S, 0.355 * S, 0.11 * S, 0.065 * S, 0.07 * S, accentCol);
      addBox(group, disposables, -0.072 * S, 0.465 * S, 0.2 * S, 0.055 * S, 0.07 * S, 0.06 * S, accentCol);
      addBox(group, disposables, 0.072 * S, 0.465 * S, 0.2 * S, 0.055 * S, 0.07 * S, 0.06 * S, accentCol);
      addBox(group, disposables, -0.055 * S, 0.365 * S, 0.322 * S, 0.032 * S, 0.032 * S, 0.015 * S, eyeCol);
      addBox(group, disposables, 0.055 * S, 0.365 * S, 0.322 * S, 0.032 * S, 0.032 * S, 0.015 * S, eyeCol);

      const tail = new THREE.Group();
      tail.position.set(0, 0.26 * S, -0.17 * S);
      tail.rotation.x = 0.45;
      addBox(tail, disposables, 0, 0, -0.11 * S, 0.08 * S, 0.08 * S, 0.22 * S, accentCol);
      group.add(tail);

      const legDefs: [number, number, number][] = [
        [-0.065 * S, 0.1 * S, 1],
        [0.065 * S, 0.1 * S, -1],
        [-0.065 * S, -0.12 * S, -1],
        [0.065 * S, -0.12 * S, 1],
      ];
      const legs = legDefs.map(([lx, lz, phase]) => {
        const leg = new THREE.Group();
        leg.position.set(lx, 0.14 * S, lz);
        addBox(leg, disposables, 0, -0.07 * S, 0, 0.07 * S, 0.14 * S, 0.07 * S, accentCol);
        group.add(leg);
        return { leg, phase };
      });
      animHooks.push((t, pose) => {
        const spd = pose === 'run' ? 8.5 : pose === 'walk' ? 4.5 : 0;
        const sw = pose === 'run' ? 0.65 : pose === 'walk' ? 0.4 : 0;
        const val = spd > 0 ? Math.sin(t * spd) * sw : 0;
        for (const l of legs) l.leg.rotation.x = l.phase * val;
        tail.rotation.y = Math.sin(t * 6.5) * 0.35;
      });
      break;
    }
  }

  return {
    group,
    disposables,
    animate(t, pose) {
      for (const h of animHooks) h(t, pose);
    },
  };
}

// =============================================================================
// 4. 3D HYBRID AURA RIG (12 DESIGNS) — attached to root at feet y=-16 (S=16)
// =============================================================================

export function buildAuraRig(auraId: string, intensity = 'Normal'): AnimatedCosmeticRig {
  const group = new THREE.Group();
  group.position.set(0, -16, 0);
  const disposables: (THREE.BufferGeometry | THREE.Material)[] = [];
  const animHooks: ((t: number, pose: AnimationPose) => void)[] = [];
  const S = 16;

  const extraCount = intensity === 'High' ? 2 : intensity === 'Low' ? -2 : 0;

  const makeStarNode = (hex: number, size: number) => {
    const g = new THREE.Group();
    addBox(g, disposables, 0, 0, 0, size * 2.1, size * 0.6, size * 0.6, hex, true);
    addBox(g, disposables, 0, 0, 0, size * 0.6, size * 2.1, size * 0.6, hex, true);
    addBox(g, disposables, 0, 0, 0, size * 0.6, size * 0.6, size * 2.1, hex, true);
    return g;
  };

  const makeHeartNode = (hex: number, s: number) => {
    const g = new THREE.Group();
    addBox(g, disposables, -s * 0.55, s * 0.45, 0, s, s * 0.9, s * 0.6, hex, true);
    addBox(g, disposables, s * 0.55, s * 0.45, 0, s, s * 0.9, s * 0.6, hex, true);
    addBox(g, disposables, 0, -s * 0.1, 0, s * 1.55, s * 0.85, s * 0.6, hex, true);
    addBox(g, disposables, 0, -s * 0.72, 0, s * 0.8, s * 0.6, s * 0.6, hex, true);
    return g;
  };

  const makeSegmentedRing = (
    centerY: number,
    radius: number,
    segments: number,
    segLen: number,
    segThick: number,
    tiltX: number,
    tiltZ: number,
    hex: number,
    opacity = 1,
  ) => {
    const ring = new THREE.Group();
    ring.position.set(0, centerY * S, 0);
    ring.rotation.set(tiltX, 0, tiltZ);
    for (let i = 0; i < segments; i++) {
      const a = (i * Math.PI * 2) / segments;
      const seg = addBox(
        ring,
        disposables,
        Math.cos(a) * radius * S,
        0,
        Math.sin(a) * radius * S,
        segThick * S,
        segThick * S,
        segLen * S,
        hex,
        true,
        opacity,
      );
      seg.rotation.y = -a;
    }
    group.add(ring);
    return ring;
  };

  switch (auraId) {
    case 'stardust': {
      const count = Math.max(4, 7 + extraCount);
      const nodes = Array.from({ length: count }, (_, i) => {
        const node = makeStarNode(i % 2 === 0 ? 0xfde047 : 0xffffff, 0.055 * S);
        group.add(node);
        return node;
      });
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.5 : 1.0;
        const rMult = pose === 'run' ? 1.15 : 1.0;
        nodes.forEach((n, i) => {
          const a = t * 1.4 * sp + (i * Math.PI * 2) / count;
          const r = (0.7 + (i % 2) * 0.14) * rMult * S;
          n.position.set(
            Math.cos(a) * r,
            (0.45 + (i / count) * 1.15 + Math.sin(t * 2.4 + i) * 0.12) * S,
            Math.sin(a) * r,
          );
          n.rotation.set(t + i, t * 2.2 + i, 0);
        });
      });
      break;
    }
    case 'hearts': {
      const count = Math.max(4, 6 + extraCount);
      const nodes = Array.from({ length: count }, (_, i) => {
        const node = makeHeartNode(i % 2 === 0 ? 0xfb7185 : 0xf43f5e, 0.05 * S);
        group.add(node);
        return node;
      });
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.45 : 1.0;
        const rMult = pose === 'run' ? 1.12 : 1.0;
        nodes.forEach((n, i) => {
          const a = t * 1.15 * sp + (i * Math.PI * 2) / count;
          const r = 0.68 * rMult * S;
          const beat = 1 + Math.abs(Math.sin(t * 3.8 + i)) * 0.25;
          n.position.set(
            Math.cos(a) * r,
            (0.95 + Math.sin(t * 2.0 + i * 1.2) * 0.26) * S,
            Math.sin(a) * r,
          );
          n.rotation.y = -a + Math.PI * 0.5;
          n.scale.setScalar(beat);
        });
      });
      break;
    }
    case 'flame': {
      const steps = Math.max(6, 10 + extraCount);
      const embers: { mesh: THREE.Mesh; strand: number; idx: number }[] = [];
      for (let strand = 0; strand < 2; strand++) {
        for (let i = 0; i < steps; i++) {
          const phase = i / steps;
          const col = phase < 0.35 ? 0xfacc15 : phase < 0.7 ? 0xf97316 : 0xdc2626;
          const m = addBox(group, disposables, 0, 0, 0, 0.055 * S, 0.08 * S, 0.055 * S, col, true);
          embers.push({ mesh: m, strand, idx: i });
        }
      }
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.45 : 1.0;
        const rMult = pose === 'run' ? 1.15 : 1.0;
        for (const e of embers) {
          const phase = ((t * 0.55 * sp + e.idx / steps) % 1 + 1) % 1;
          const a = t * 3.0 * sp + phase * Math.PI * 2 + e.strand * Math.PI;
          const r = (0.74 - phase * 0.18) * rMult * S;
          e.mesh.position.set(Math.cos(a) * r, (0.12 + phase * 1.68) * S, Math.sin(a) * r);
          e.mesh.rotation.set(t + e.idx, t * 2.0, 0);
          e.mesh.scale.setScalar(1.15 - phase * 0.45);
        }
      });
      break;
    }
    case 'snow': {
      const count = Math.max(6, 9 + extraCount);
      const flakes = Array.from({ length: count }, (_, i) => {
        const g = new THREE.Group();
        const col = i % 2 === 0 ? 0xe0f2fe : 0x7dd3fc;
        addBox(g, disposables, 0, 0, 0, 0.115 * S, 0.022 * S, 0.022 * S, col, true, 0.85);
        addBox(g, disposables, 0, 0, 0, 0.022 * S, 0.115 * S, 0.022 * S, col, true, 0.85);
        group.add(g);
        return g;
      });
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.4 : 1.0;
        const rMult = pose === 'run' ? 1.12 : 1.0;
        flakes.forEach((f, i) => {
          const a = -t * 1.1 * sp + (i * Math.PI * 2) / count;
          const fall = 1 - ((t * 0.28 + i * 0.17) % 1);
          const r = (0.64 + (i % 3) * 0.12) * rMult * S;
          f.position.set(Math.cos(a) * r, (0.15 + fall * 1.65) * S, Math.sin(a) * r);
          f.rotation.set(0, t * 1.6 + i, t * 2.4 + i);
        });
      });
      break;
    }
    case 'portal': {
      const ring = makeSegmentedRing(0.85, 0.82, 12, 0.14, 0.06, 0.36, 0.18, 0x3b0764);
      const wispsCount = Math.max(4, 6 + extraCount);
      const wisps = Array.from({ length: wispsCount }, (_, i) =>
        addBox(
          group,
          disposables,
          0,
          0,
          0,
          0.075 * S,
          0.075 * S,
          0.075 * S,
          i % 2 === 0 ? 0xa855f7 : 0xc084fc,
          true,
        ),
      );
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.5 : 1.0;
        const rMult = pose === 'run' ? 1.14 : 1.0;
        ring.rotation.y = t * 1.8 * sp;
        ring.scale.setScalar(rMult);
        wisps.forEach((w, i) => {
          const a = -t * 2.2 * sp + (i * Math.PI * 2) / wispsCount;
          const r = 0.76 * rMult * S;
          w.position.set(
            Math.cos(a) * r,
            (0.65 + Math.sin(t * 2.8 + i) * 0.35) * S,
            Math.sin(a) * r,
          );
          w.rotation.set(t * 2.5, t * 3.0 + i, 0);
        });
      });
      break;
    }
    case 'chroma': {
      const count = Math.max(5, 8 + extraCount);
      const runes = Array.from({ length: count }, (_, i) => {
        const g = new THREE.Group();
        addBox(g, disposables, 0, 0, 0, 0.075 * S, 0.14 * S, 0.03 * S, 0x1e1b4b, true);
        const col = new THREE.Color().setHSL(i / count, 0.85, 0.6).getHex();
        const glyph1 = addBox(g, disposables, 0, 0.035 * S, 0.008 * S, 0.045 * S, 0.025 * S, 0.032 * S, col, true);
        const glyph2 = addBox(g, disposables, -0.014 * S, -0.025 * S, 0.008 * S, 0.025 * S, 0.045 * S, 0.032 * S, col, true);
        group.add(g);
        return { g, glyph1, glyph2 };
      });
      const colorTmp = new THREE.Color();
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.45 : 1.0;
        const rMult = pose === 'run' ? 1.12 : 1.0;
        runes.forEach((rObj, i) => {
          const a = t * 1.55 * sp + (i * Math.PI * 2) / count;
          const r = 0.76 * rMult * S;
          rObj.g.position.set(
            Math.cos(a) * r,
            (1.0 + Math.sin(t * 2.1 + i * 0.85) * 0.42) * S,
            Math.sin(a) * r,
          );
          rObj.g.rotation.y = -a;
          colorTmp.setHSL(((t * 0.32 + i / count) % 1 + 1) % 1, 0.85, 0.58);
          const m1 = rObj.glyph1.material as THREE.MeshLambertMaterial;
          const m2 = rObj.glyph2.material as THREE.MeshLambertMaterial;
          m1.color.copy(colorTmp);
          m1.emissive.copy(colorTmp);
          m2.color.copy(colorTmp);
          m2.emissive.copy(colorTmp);
        });
      });
      break;
    }
    case 'sakura_swirl': {
      const count = Math.max(6, 10 + extraCount);
      const petals = Array.from({ length: count }, (_, i) =>
        addBox(
          group,
          disposables,
          0,
          0,
          0,
          0.085 * S,
          0.02 * S,
          0.055 * S,
          i % 3 === 0 ? 0xfce7f3 : 0xf9a8d4,
          true,
        ),
      );
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.4 : 1.0;
        const rMult = pose === 'run' ? 1.12 : 1.0;
        petals.forEach((p, i) => {
          const a = t * 1.35 * sp + (i * Math.PI * 2) / count;
          const phase = ((t * 0.32 + i * 0.13) % 1 + 1) % 1;
          const r = (0.62 + Math.sin(phase * Math.PI) * 0.28) * rMult * S;
          p.position.set(Math.cos(a) * r, (0.18 + (1 - phase) * 1.62) * S, Math.sin(a) * r);
          p.rotation.set(t * 1.8 + i, t * 2.6 + i, 0);
        });
      });
      break;
    }
    case 'emerald_wisps': {
      const wispCount = intensity === 'High' ? 4 : 3;
      const wisps = Array.from({ length: wispCount }, () => {
        const g = new THREE.Group();
        addBox(g, disposables, 0, 0, 0, 0.11 * S, 0.14 * S, 0.11 * S, 0x10b981, true);
        addBox(g, disposables, 0, 0, 0, 0.15 * S, 0.18 * S, 0.15 * S, 0x34d399, true, 0.45);
        group.add(g);
        return g;
      });
      const sparks = Array.from({ length: 4 }, () =>
        addBox(group, disposables, 0, 0, 0, 0.045 * S, 0.045 * S, 0.045 * S, 0xa7f3d0, true),
      );
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.45 : 1.0;
        const rMult = pose === 'run' ? 1.12 : 1.0;
        wisps.forEach((w, i) => {
          const a = t * 1.3 * sp + (i * Math.PI * 2) / wispCount;
          const r = 0.78 * rMult * S;
          w.position.set(
            Math.cos(a) * r,
            (0.85 + Math.sin(t * 2.2 + i * 2.1) * 0.38) * S,
            Math.sin(a) * r,
          );
          w.rotation.y = t + i;
        });
        sparks.forEach((s, i) => {
          const a = -t * 1.9 * sp + (i * Math.PI * 2) / sparks.length;
          const r = 0.65 * rMult * S;
          s.position.set(Math.cos(a) * r, (0.25 + (i % 3) * 0.35) * S, Math.sin(a) * r);
          s.rotation.set(t * 2, t * 2, 0);
        });
      });
      break;
    }
    case 'cyber_matrix': {
      const groundRing = makeSegmentedRing(0.08, 0.82, 10, 0.14, 0.025, 0, 0, 0x0ea5e9);
      const count = Math.max(4, 6 + extraCount);
      const cubes = Array.from({ length: count }, (_, i) =>
        addBox(
          group,
          disposables,
          0,
          0,
          0,
          0.08 * S,
          0.08 * S,
          0.08 * S,
          i % 2 === 0 ? 0x22d3ee : 0x10b981,
          true,
        ),
      );
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.5 : 1.0;
        const rMult = pose === 'run' ? 1.14 : 1.0;
        groundRing.rotation.y = t * 1.4 * sp;
        groundRing.scale.setScalar(rMult);
        cubes.forEach((c, i) => {
          const a = -t * 1.7 * sp + (i * Math.PI * 2) / count;
          const r = 0.78 * rMult * S;
          c.position.set(
            Math.cos(a) * r,
            (0.38 + (i % 3) * 0.45 + Math.sin(t * 2.5 + i) * 0.1) * S,
            Math.sin(a) * r,
          );
          c.rotation.set(t + i, t * 2.0 + i, 0);
        });
      });
      break;
    }
    case 'lightning_storm': {
      const clouds = Array.from({ length: 4 }, (_, i) => {
        const holder = new THREE.Group();
        addBox(holder, disposables, 0, 0, 0, 0.22 * S, 0.09 * S, 0.14 * S, 0x334155);
        const bolt = new THREE.Group();
        bolt.position.set(0, -0.18 * S, 0);
        bolt.rotation.z = 0.22;
        addBox(bolt, disposables, 0, 0.06 * S, 0, 0.032 * S, 0.14 * S, 0.032 * S, 0x38bdf8, true);
        addBox(bolt, disposables, 0.03 * S, -0.06 * S, 0, 0.028 * S, 0.14 * S, 0.028 * S, 0xe0f2fe, true);
        holder.add(bolt);
        group.add(holder);
        return { holder, bolt, idx: i };
      });
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.45 : 1.0;
        const rMult = pose === 'run' ? 1.14 : 1.0;
        for (const cl of clouds) {
          const a = t * 1.1 * sp + (cl.idx * Math.PI * 2) / 4;
          const r = 0.72 * rMult * S;
          cl.holder.position.set(
            Math.cos(a) * r,
            (1.48 + Math.sin(t * 2.0 + cl.idx) * 0.08) * S,
            Math.sin(a) * r,
          );
          cl.holder.rotation.y = -a;
          cl.bolt.visible = (Math.floor(t * 8) + cl.idx) % 3 === 0;
        }
      });
      break;
    }
    case 'solar_eclipse': {
      const r1 = makeSegmentedRing(0.92, 0.88, 14, 0.14, 0.045, 0.48, 0.22, 0xfbbf24);
      const r2 = makeSegmentedRing(0.92, 0.8, 12, 0.13, 0.045, -0.52, 0.3, 0x18181b);
      const r3 = makeSegmentedRing(0.1, 0.72, 8, 0.12, 0.025, 0, 0, 0xf97316);
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.5 : 1.0;
        const rMult = pose === 'run' ? 1.14 : 1.0;
        r1.rotation.y = t * 1.6 * sp;
        r2.rotation.y = -t * 2.0 * sp;
        r3.rotation.y = t * 1.2 * sp;
        r1.scale.setScalar(rMult);
        r2.scale.setScalar(rMult);
        r3.scale.setScalar(rMult);
      });
      break;
    }
    case 'celestial_nova':
    default: {
      const outer = makeSegmentedRing(0.95, 0.94, 14, 0.13, 0.035, 0.42, -0.25, 0x818cf8);
      const inner = makeSegmentedRing(0.95, 0.74, 10, 0.12, 0.03, -0.45, 0.28, 0x38bdf8, 0.75);
      const planetCount = intensity === 'Low' ? 3 : 4;
      const palette = [0xfde047, 0xa855f7, 0x38bdf8];
      const planets = Array.from({ length: planetCount }, (_, i) => {
        const node = makeStarNode(palette[i % 3], 0.075 * S);
        group.add(node);
        return node;
      });
      animHooks.push((t, pose) => {
        const sp = pose === 'run' ? 1.5 : 1.0;
        const rMult = pose === 'run' ? 1.15 : 1.0;
        outer.rotation.y = t * 1.3 * sp;
        inner.rotation.y = -t * 1.9 * sp;
        outer.scale.setScalar(rMult);
        inner.scale.setScalar(rMult);
        planets.forEach((p, i) => {
          const a = t * 1.5 * sp + (i * Math.PI * 2) / planetCount;
          const r = (0.76 + (i % 2) * 0.2) * rMult * S;
          p.position.set(Math.cos(a) * r, (0.95 + Math.sin(a) * 0.35) * S, Math.sin(a) * r);
          p.rotation.set(t + i, t * 2.4 + i, 0);
        });
      });
      break;
    }
  }

  return {
    group,
    disposables,
    animate(t, pose) {
      for (const h of animHooks) h(t, pose);
    },
  };
}
