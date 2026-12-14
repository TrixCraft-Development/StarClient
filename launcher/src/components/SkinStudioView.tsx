import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Brush,
  Check,
  Coins,
  CreditCard,
  Crown,
  Download,
  Eraser,
  ExternalLink,
  Eye,
  FlipHorizontal,
  Gift,
  Lock,
  PaintBucket,
  Pipette,
  Plus,
  RefreshCw,
  RotateCcw,
  RotateCw,
  Save,
  Search,
  ShieldCheck,
  Shirt,
  ShoppingBag,
  Sliders,
  Sparkles,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  AccountPublic,
  MojangCape,
  Profile,
  StarAccountCosmetics,
  StarCoinsBundlePurchaseResponse,
  StarCosmeticPreset,
  StarWalletInfo,
  WardrobeSkin,
} from '../types/launcher';
import {
  cropCapeFrontDataUrl,
  getNonCapeArtwork,
  getRankColorTheme,
  getRarityTheme,
  resolveCapeTextureUrl,
  STAR_COIN_BUNDLES,
  STAR_FEATURED_BUNDLES,
  type StarCoinBundleProduct,
} from '../utils/cosmeticArt';
import { type AnimationPose, Skin3DCanvas } from './Skin3DCanvas';

interface SkinStudioViewProps {
  activeProfile: Profile | null;
  activeAccount: AccountPublic | null;
  onError: (msg: string) => void;
}

type PaintTool = 'brush' | 'eraser' | 'eyedropper' | 'fill';

function createDefaultSteveCanvas(): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = 64;
  c.height = 64;
  const ctx = c.getContext('2d')!;
  ctx.clearRect(0, 0, 64, 64);
  // Head (skin tone)
  ctx.fillStyle = '#e0ac8b';
  ctx.fillRect(0, 8, 32, 8);
  ctx.fillRect(8, 0, 16, 8);
  // Hair
  ctx.fillStyle = '#3b2417';
  ctx.fillRect(8, 0, 16, 8);
  ctx.fillRect(0, 8, 8, 4);
  ctx.fillRect(16, 8, 16, 4);
  // Eyes
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(9, 12, 2, 1);
  ctx.fillRect(13, 12, 2, 1);
  ctx.fillStyle = '#2563eb';
  ctx.fillRect(10, 12, 1, 1);
  ctx.fillRect(13, 12, 1, 1);
  // Shirt (Star Client cyan)
  ctx.fillStyle = '#0ea5e9';
  ctx.fillRect(16, 20, 24, 12);
  ctx.fillRect(20, 16, 16, 4);
  // Arms
  ctx.fillStyle = '#0284c7';
  ctx.fillRect(40, 20, 16, 4);
  ctx.fillRect(32, 52, 16, 4);
  ctx.fillStyle = '#e0ac8b';
  ctx.fillRect(40, 24, 16, 8);
  ctx.fillRect(32, 56, 16, 8);
  // Legs
  ctx.fillStyle = '#1e293b';
  ctx.fillRect(0, 20, 16, 12);
  ctx.fillRect(16, 52, 16, 12);
  return c;
}

function hexToRgba(hex: string): [number, number, number, number] {
  const clean = hex.replace('#', '');
  const r = parseInt(clean.slice(0, 2), 16) || 0;
  const g = parseInt(clean.slice(2, 4), 16) || 0;
  const b = parseInt(clean.slice(4, 6), 16) || 0;
  return [r, g, b, 255];
}

function rgbaToHex(r: number, g: number, b: number): string {
  return (
    '#' +
    [r, g, b].map((v) => Math.max(0, Math.min(255, v)).toString(16).padStart(2, '0')).join('')
  );
}

function CapeFrontThumbnail({ preset }: { preset: StarCosmeticPreset }) {
  const sourceUrl = useMemo(() => resolveCapeTextureUrl(preset), [preset]);
  const [croppedUrl, setCroppedUrl] = useState<string | null>(sourceUrl);

  useEffect(() => {
    let cancelled = false;
    if (!sourceUrl) {
      setCroppedUrl(null);
      return;
    }
    cropCapeFrontDataUrl(sourceUrl).then((res) => {
      if (!cancelled) setCroppedUrl(res);
    });
    return () => {
      cancelled = true;
    };
  }, [sourceUrl]);

  if (!croppedUrl) {
    return (
      <div className="h-32 sm:h-36 aspect-[10/16] rounded-lg border border-slate-700/70 bg-slate-900/80 flex flex-col items-center justify-center text-slate-500 gap-1">
        <Shirt className="w-7 h-7" />
        <span className="text-[10px] font-semibold">CAPE</span>
      </div>
    );
  }

  return (
    <div className="relative h-32 sm:h-36 aspect-[10/16] rounded-lg overflow-hidden border border-white/15 bg-slate-950/90 shadow-[0_10px_24px_rgba(2,6,23,0.8)] group-hover:scale-[1.04] transition-transform duration-200">
      <img
        src={croppedUrl}
        alt={preset.name}
        className="w-full h-full object-cover pixelated"
      />
      {preset.animated && (
        <span className="absolute top-1.5 right-1.5 px-1.5 py-0.5 rounded bg-fuchsia-500/85 text-[9px] font-bold uppercase tracking-wider text-white shadow">
          Animated
        </span>
      )}
    </div>
  );
}

function CosmeticVisualPreview({ preset }: { preset: StarCosmeticPreset }) {
  const theme = getRarityTheme(preset.rarity);

  if (preset.category === 'CAPE') {
    return (
      <div
        className={`w-full py-3 rounded-xl bg-gradient-to-b ${theme.glow} border border-slate-800/70 flex items-center justify-center relative overflow-hidden`}
      >
        <CapeFrontThumbnail preset={preset} />
      </div>
    );
  }

  const art = getNonCapeArtwork(preset);
  return (
    <div
      className={`w-full h-36 sm:h-40 rounded-xl bg-gradient-to-b ${theme.glow} border border-slate-800/70 flex flex-col items-center justify-center gap-2 relative overflow-hidden`}
    >
      <div
        className="w-20 h-20 rounded-2xl flex items-center justify-center text-4xl shadow-lg border border-white/15 group-hover:scale-105 transition-transform duration-200"
        style={{
          background: `radial-gradient(circle at 35% 30%, ${art.primary}55, ${art.secondary}cc)`,
          boxShadow: `0 0 28px ${art.primary}33`,
        }}
      >
        <span className="drop-shadow-md select-none">{art.glyph}</span>
      </div>
      <span className="px-2 py-0.5 rounded-md bg-slate-950/75 border border-slate-700/70 text-[10px] font-bold tracking-wider text-slate-300">
        {art.tag}
      </span>
    </div>
  );
}

type CosmeticCategoryFilter = 'ALL' | 'CAPE' | 'WINGS' | 'HEADWEAR' | 'PET' | 'AURA' | 'BADGE';

export function SkinStudioView({
  activeProfile,
  activeAccount,
  onError,
}: SkinStudioViewProps) {
  const [rightTab, setRightTab] = useState<'wardrobe' | 'painter' | 'cosmetics'>('painter');
  const [cosmeticSubView, setCosmeticSubView] = useState<'locker' | 'shop' | 'coins'>('locker');
  const [cosmeticCategory, setCosmeticCategory] = useState<CosmeticCategoryFilter>('ALL');
  const [shopFilter, setShopFilter] = useState<'all' | 'unowned' | 'owned'>('all');
  const [cosmeticSearch, setCosmeticSearch] = useState('');
  const [showPhysicsControls, setShowPhysicsControls] = useState(false);

  const skinCanvas = useMemo(() => createDefaultSteveCanvas(), []);
  const [texVersion, setTexVersion] = useState(0);

  const [variant, setVariant] = useState<'classic' | 'slim'>('classic');
  const [showOverlay, setShowOverlay] = useState(true);
  const [pose, setPose] = useState<AnimationPose>('walk');
  const [paintOn3D, setPaintOn3D] = useState(true);

  // Painter state
  const [tool, setTool] = useState<PaintTool>('brush');
  const [color, setColor] = useState('#38bdf8');
  const [mirrorX, setMirrorX] = useState(false);
  const [skinName, setSkinName] = useState('My Star Skin');
  const [editingSkinId, setEditingSkinId] = useState<string | null>(null);
  const undoStack = useRef<ImageData[]>([]);
  const redoStack = useRef<ImageData[]>([]);
  const uvCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const uvDragging = useRef(false);

  // Wardrobe / Mojang / Star Client Cosmetics + Economy
  const [wardrobe, setWardrobe] = useState<WardrobeSkin[]>([]);
  const [lookupName, setLookupName] = useState('');
  const [fetchingPlayer, setFetchingPlayer] = useState(false);
  const [uploadingMojang, setUploadingMojang] = useState(false);
  const [mojangCapes, setMojangCapes] = useState<MojangCape[]>([]);
  const [starPresets, setStarPresets] = useState<StarCosmeticPreset[]>([]);
  const [wallet, setWallet] = useState<StarWalletInfo | null>(null);
  const [previewItem, setPreviewItem] = useState<StarCosmeticPreset | null>(null);
  const [buyingId, setBuyingId] = useState<string | null>(null);
  const [claimingDaily, setClaimingDaily] = useState(false);
  const [syncingCosmetics, setSyncingCosmetics] = useState(false);
  const [checkoutBundle, setCheckoutBundle] = useState<StarCoinBundleProduct | null>(null);
  const [purchasingBundle, setPurchasingBundle] = useState(false);
  const [bundleReceipt, setBundleReceipt] = useState<StarCoinsBundlePurchaseResponse | null>(null);
  const [cosmetics, setCosmetics] = useState<StarAccountCosmetics>({
    equippedCape: null,
    equippedWings: null,
    equippedHeadwear: null,
    equippedPet: null,
    equippedAura: null,
    equippedBadge: null,
    auraMode: 'Always',
    auraIntensity: 'Normal',
    hideAuraInFirstPerson: false,
    capeWaveSpeed: 1.0,
    capeWaveAmplitude: 1.0,
    capeWindSway: true,
    autoHideHelmetHeadwear: false,
    autoHideElytraWings: true,
  });
  const [statusMsg, setStatusMsg] = useState('');

  const loadDataUrlOntoCanvas = useCallback(
    (dataUrl: string) => {
      const img = new Image();
      img.onload = () => {
        const ctx = skinCanvas.getContext('2d')!;
        undoStack.current.push(ctx.getImageData(0, 0, 64, 64));
        redoStack.current = [];
        ctx.clearRect(0, 0, 64, 64);
        ctx.drawImage(img, 0, 0, 64, 64);
        setTexVersion((v) => v + 1);
      };
      img.src = dataUrl;
    },
    [skinCanvas],
  );

  // Redraw 2D zoomed UV canvas cleanly
  useEffect(() => {
    const uv = uvCanvasRef.current;
    if (!uv) return;
    const ctx = uv.getContext('2d')!;
    ctx.imageSmoothingEnabled = false;
    ctx.clearRect(0, 0, 256, 256);
    // Subtle checkerboard
    for (let y = 0; y < 32; y++) {
      for (let x = 0; x < 32; x++) {
        ctx.fillStyle = (x + y) % 2 === 0 ? '#0f172a' : '#1e293b';
        ctx.fillRect(x * 8, y * 8, 8, 8);
      }
    }
    ctx.drawImage(skinCanvas, 0, 0, 256, 256);
  }, [skinCanvas, texVersion, rightTab]);

  useEffect(() => {
    launcherApi.listWardrobeSkins().then(setWardrobe).catch(() => {});
  }, []);

  useEffect(() => {
    if (!activeAccount || activeAccount.accountType !== 'microsoft') {
      setMojangCapes([]);
      return;
    }
    launcherApi
      .getMojangCapes(activeAccount.uuid)
      .then(setMojangCapes)
      .catch(() => setMojangCapes([]));

    // Auto-load current Mojang skin into studio on account open
    launcherApi
      .fetchPlayerSkin(activeAccount.username)
      .then((res) => {
        setSkinName(res.username);
        setVariant(res.variant === 'slim' ? 'slim' : 'classic');
        loadDataUrlOntoCanvas(res.skinDataUrl);
      })
      .catch(() => {});
  }, [activeAccount?.uuid]);

  const refreshCosmetics = useCallback(
    async (showSpinner = false) => {
      if (!activeProfile || !activeAccount) return;
      if (showSpinner) setSyncingCosmetics(true);
      try {
        const bundle = await launcherApi.getStarclientCosmetics(
          activeProfile.id,
          activeAccount.uuid,
        );
        setCosmetics({
          equippedCape: bundle.accountCosmetics?.equippedCape ?? null,
          equippedWings: bundle.accountCosmetics?.equippedWings ?? null,
          equippedHeadwear: bundle.accountCosmetics?.equippedHeadwear ?? null,
          equippedPet: bundle.accountCosmetics?.equippedPet ?? null,
          equippedAura: bundle.accountCosmetics?.equippedAura ?? null,
          equippedBadge: bundle.accountCosmetics?.equippedBadge ?? null,
          auraMode: bundle.accountCosmetics?.auraMode ?? 'Always',
          auraIntensity: bundle.accountCosmetics?.auraIntensity ?? 'Normal',
          hideAuraInFirstPerson: bundle.accountCosmetics?.hideAuraInFirstPerson ?? false,
          capeWaveSpeed: bundle.accountCosmetics?.capeWaveSpeed ?? 1.0,
          capeWaveAmplitude: bundle.accountCosmetics?.capeWaveAmplitude ?? 1.0,
          capeWindSway: bundle.accountCosmetics?.capeWindSway ?? true,
          autoHideHelmetHeadwear: bundle.accountCosmetics?.autoHideHelmetHeadwear ?? false,
          autoHideElytraWings: bundle.accountCosmetics?.autoHideElytraWings ?? true,
        });
        setWallet(bundle.wallet ?? null);
        setStarPresets(
          (bundle.presets ?? []).map((p) => ({
            ...p,
            price: typeof p.price === 'number' ? p.price : 0,
            owned: Boolean(p.owned),
            animated: Boolean(p.animated),
          })),
        );
      } catch (e) {
        onError(String(e));
      } finally {
        if (showSpinner) setSyncingCosmetics(false);
      }
    },
    [activeProfile?.id, activeAccount?.uuid, onError],
  );

  useEffect(() => {
    setPreviewItem(null);
    refreshCosmetics(false);
  }, [refreshCosmetics]);

  useEffect(() => {
    const onFocus = () => {
      refreshCosmetics(false);
    };
    window.addEventListener('focus', onFocus);
    const unlistenPromise = launcherApi.onGameExit(() => {
      refreshCosmetics(false);
    });
    return () => {
      window.removeEventListener('focus', onFocus);
      unlistenPromise.then((fn) => fn());
    };
  }, [refreshCosmetics]);

  const snapshotForUndo = useCallback(() => {
    const ctx = skinCanvas.getContext('2d')!;
    undoStack.current.push(ctx.getImageData(0, 0, 64, 64));
    if (undoStack.current.length > 40) undoStack.current.shift();
    redoStack.current = [];
  }, [skinCanvas]);

  const applyPixelAction = useCallback(
    (px: number, py: number, phase: 'down' | 'move') => {
      if (px < 0 || px >= 64 || py < 0 || py >= 64) return;
      const ctx = skinCanvas.getContext('2d')!;

      if (tool === 'eyedropper') {
        const d = ctx.getImageData(px, py, 1, 1).data;
        if (d[3] > 0) {
          setColor(rgbaToHex(d[0], d[1], d[2]));
          setTool('brush');
        }
        return;
      }

      if (phase === 'down') {
        snapshotForUndo();
      }

      if (tool === 'fill') {
        if (phase !== 'down') return;
        const img = ctx.getImageData(0, 0, 64, 64);
        const data = img.data;
        const startOff = (py * 64 + px) * 4;
        const tr = data[startOff];
        const tg = data[startOff + 1];
        const tb = data[startOff + 2];
        const ta = data[startOff + 3];
        const [nr, ng, nb, na] = hexToRgba(color);
        if (tr === nr && tg === ng && tb === nb && ta === na) return;

        const stack: [number, number][] = [[px, py]];
        const seen = new Uint8Array(64 * 64);
        while (stack.length > 0) {
          const [cx, cy] = stack.pop()!;
          const idx = cy * 64 + cx;
          if (seen[idx]) continue;
          seen[idx] = 1;
          const off = idx * 4;
          if (
            data[off] !== tr ||
            data[off + 1] !== tg ||
            data[off + 2] !== tb ||
            data[off + 3] !== ta
          ) {
            continue;
          }
          data[off] = nr;
          data[off + 1] = ng;
          data[off + 2] = nb;
          data[off + 3] = na;
          if (cx > 0) stack.push([cx - 1, cy]);
          if (cx < 63) stack.push([cx + 1, cy]);
          if (cy > 0) stack.push([cx, cy - 1]);
          if (cy < 63) stack.push([cx, cy + 1]);
        }
        ctx.putImageData(img, 0, 0);
        setTexVersion((v) => v + 1);
        return;
      }

      const paintAt = (x: number, y: number) => {
        if (tool === 'eraser') {
          ctx.clearRect(x, y, 1, 1);
        } else {
          ctx.fillStyle = color;
          ctx.fillRect(x, y, 1, 1);
        }
      };

      paintAt(px, py);
      if (mirrorX) {
        const mx = 63 - px;
        if (mx !== px) paintAt(mx, py);
      }
      setTexVersion((v) => v + 1);
    },
    [color, mirrorX, skinCanvas, snapshotForUndo, tool],
  );

  const handleUndo = () => {
    const prev = undoStack.current.pop();
    if (!prev) return;
    const ctx = skinCanvas.getContext('2d')!;
    redoStack.current.push(ctx.getImageData(0, 0, 64, 64));
    ctx.putImageData(prev, 0, 0);
    setTexVersion((v) => v + 1);
  };

  const handleRedo = () => {
    const next = redoStack.current.pop();
    if (!next) return;
    const ctx = skinCanvas.getContext('2d')!;
    undoStack.current.push(ctx.getImageData(0, 0, 64, 64));
    ctx.putImageData(next, 0, 0);
    setTexVersion((v) => v + 1);
  };

  // Resolve active cape preview URL (locked shop preview > equipped Star Client cape > Mojang cape)
  const previewCapeUrl = useMemo(() => {
    if (previewItem?.category === 'CAPE') {
      const tex = resolveCapeTextureUrl(previewItem);
      if (tex) return tex;
    }
    if (cosmetics.equippedCape) {
      const found = starPresets.find(
        (p) => p.category === 'CAPE' && p.id === cosmetics.equippedCape,
      );
      if (found) {
        const tex = resolveCapeTextureUrl(found);
        if (tex) return tex;
      }
    }
    const activeMojang = mojangCapes.find((c) => c.state === 'ACTIVE');
    return activeMojang?.dataUrl ?? null;
  }, [previewItem, cosmetics.equippedCape, starPresets, mojangCapes]);

  const previewWingsId =
    previewItem?.category === 'WINGS' ? previewItem.id : cosmetics.equippedWings;
  const previewHeadwearId =
    previewItem?.category === 'HEADWEAR' ? previewItem.id : cosmetics.equippedHeadwear;
  const previewPetId =
    previewItem?.category === 'PET' ? previewItem.id : (cosmetics.equippedPet ?? null);
  const previewAuraId =
    previewItem?.category === 'AURA' ? previewItem.id : (cosmetics.equippedAura ?? null);

  const handleSaveWardrobe = async () => {
    try {
      const saved = await launcherApi.saveWardrobeSkin(
        skinName,
        variant,
        skinCanvas.toDataURL('image/png'),
        editingSkinId,
      );
      setEditingSkinId(saved.id);
      setWardrobe(await launcherApi.listWardrobeSkins());
      setStatusMsg(`Saved "${saved.name}" to Wardrobe`);
    } catch (e) {
      onError(String(e));
    }
  };

  const handleUploadToMojang = async () => {
    if (!activeAccount || activeAccount.accountType !== 'microsoft') {
      onError('Select a Microsoft account to upload skins to Mojang.');
      return;
    }
    setUploadingMojang(true);
    try {
      await launcherApi.uploadSkinToMojang(
        activeAccount.uuid,
        variant,
        skinCanvas.toDataURL('image/png'),
      );
      setStatusMsg(`Uploaded active skin directly to ${activeAccount.username}'s Mojang profile!`);
    } catch (e) {
      onError(String(e));
    } finally {
      setUploadingMojang(false);
    }
  };

  const saveStarCosmetics = async (next: StarAccountCosmetics, customMessage?: string) => {
    setCosmetics(next);
    if (!activeProfile || !activeAccount) return;
    try {
      await launcherApi.saveStarclientCosmetics(activeProfile.id, activeAccount.uuid, next);
      setStatusMsg(customMessage ?? 'Synced Star Client cosmetics to client_config.json');
    } catch (e) {
      onError(String(e));
    }
  };

  const getEquippedForCategory = (cat: string) => {
    if (cat === 'CAPE') return cosmetics.equippedCape;
    if (cat === 'WINGS') return cosmetics.equippedWings;
    if (cat === 'HEADWEAR') return cosmetics.equippedHeadwear;
    if (cat === 'PET') return cosmetics.equippedPet ?? null;
    if (cat === 'AURA') return cosmetics.equippedAura;
    if (cat === 'BADGE') return cosmetics.equippedBadge;
    return null;
  };

  const equipPreset = async (item: StarCosmeticPreset | null, categoryOverride?: string) => {
    const cat = item?.category ?? categoryOverride;
    if (!cat) return;
    const currentId = getEquippedForCategory(cat);
    const nextId = item && currentId !== item.id ? item.id : null;
    const next = { ...cosmetics };
    if (cat === 'CAPE') next.equippedCape = nextId;
    if (cat === 'WINGS') next.equippedWings = nextId;
    if (cat === 'HEADWEAR') next.equippedHeadwear = nextId;
    if (cat === 'PET') next.equippedPet = nextId;
    if (cat === 'AURA') next.equippedAura = nextId;
    if (cat === 'BADGE') next.equippedBadge = nextId;
    if (previewItem && item && previewItem.id === item.id) {
      setPreviewItem(null);
    }
    await saveStarCosmetics(
      next,
      nextId && item
        ? `Equipped ${item.name} — synced to Star Client`
        : `Unequipped ${cat.toLowerCase()} slot`,
    );
  };

  const handleBuyCosmetic = async (item: StarCosmeticPreset) => {
    if (!activeProfile || !activeAccount) return;
    setBuyingId(item.id);
    try {
      const updated = await launcherApi.buyStarclientCosmetic(
        activeProfile.id,
        activeAccount.uuid,
        item.id,
      );
      setWallet(updated.wallet ?? null);
      setStarPresets(
        (updated.presets ?? []).map((p) => ({
          ...p,
          price: typeof p.price === 'number' ? p.price : 0,
          owned: Boolean(p.owned),
          animated: Boolean(p.animated),
        })),
      );
      setPreviewItem(null);

      // Auto-equip newly bought item
      const next = { ...updated.accountCosmetics };
      if (item.category === 'CAPE') next.equippedCape = item.id;
      if (item.category === 'WINGS') next.equippedWings = item.id;
      if (item.category === 'HEADWEAR') next.equippedHeadwear = item.id;
      if (item.category === 'PET') next.equippedPet = item.id;
      if (item.category === 'AURA') next.equippedAura = item.id;
      if (item.category === 'BADGE') next.equippedBadge = item.id;
      const itemPrice = typeof item.price === 'number' ? item.price : 0;
      await saveStarCosmetics(
        next,
        `Purchased & equipped "${item.name}" for ${itemPrice.toLocaleString()} Star Coins!`,
      );
    } catch (e) {
      onError(String(e));
    } finally {
      setBuyingId(null);
    }
  };

  const handleClaimDaily = async () => {
    if (!activeProfile || !activeAccount) return;
    setClaimingDaily(true);
    try {
      const res = await launcherApi.claimDailyStarCoins(activeProfile.id, activeAccount.uuid);
      setWallet(res.bundle?.wallet ?? null);
      setStarPresets(
        (res.bundle?.presets ?? []).map((p) => ({
          ...p,
          price: typeof p.price === 'number' ? p.price : 0,
          owned: Boolean(p.owned),
          animated: Boolean(p.animated),
        })),
      );
      if (res.claimed) {
        const awarded = typeof res.coinsAwarded === 'number' ? res.coinsAwarded : 0;
        setStatusMsg(
          `Claimed +${awarded.toLocaleString()} Daily Star Coins (Day ${res.newStreak} Streak)!`,
        );
      } else {
        setStatusMsg('Daily Star Coins already claimed today.');
      }
    } catch (e) {
      onError(String(e));
    } finally {
      setClaimingDaily(false);
    }
  };

  const handlePurchaseBundle = async () => {
    if (!activeProfile || !activeAccount || !checkoutBundle) return;
    setPurchasingBundle(true);
    try {
      const res = await launcherApi.purchaseStarCoinsBundle(
        activeProfile.id,
        activeAccount.uuid,
        checkoutBundle.sku,
      );
      setWallet(res.bundle?.wallet ?? null);
      setStarPresets(
        (res.bundle?.presets ?? []).map((p) => ({
          ...p,
          price: typeof p.price === 'number' ? p.price : 0,
          owned: Boolean(p.owned),
          animated: Boolean(p.animated),
        })),
      );
      setBundleReceipt(res);
      setCheckoutBundle(null);
      setStatusMsg(
        `Purchased ${res.productName}: +${res.coinsAdded.toLocaleString()} Star Coins credited (Order ${res.orderNumber})!`,
      );
    } catch (e) {
      onError(String(e));
    } finally {
      setPurchasingBundle(false);
    }
  };

  const handleOpenWebStore = async () => {
    if (!activeProfile) return;
    try {
      const url = await launcherApi.getStarclientStoreUrl(activeProfile.id);
      await launcherApi.openExternalUrl(url);
    } catch (e) {
      onError(String(e));
    }
  };

  const rankTheme = useMemo(
    () => getRankColorTheme(wallet?.accountRank ?? 'USER'),
    [wallet?.accountRank],
  );

  const ownedPresetsCount = useMemo(
    () => starPresets.filter((p) => p.owned).length,
    [starPresets],
  );

  const filteredCosmetics = useMemo(() => {
    const query = cosmeticSearch.trim().toLowerCase();
    return starPresets.filter((p) => {
      if (cosmeticCategory !== 'ALL' && p.category !== cosmeticCategory) return false;
      if (cosmeticSubView === 'locker') {
        if (!p.owned) return false;
      } else {
        if (shopFilter === 'unowned' && p.owned) return false;
        if (shopFilter === 'owned' && !p.owned) return false;
      }
      if (query) {
        const hay = `${p.name} ${p.rarity} ${p.category} ${p.description}`.toLowerCase();
        if (!hay.includes(query)) return false;
      }
      return true;
    });
  }, [starPresets, cosmeticCategory, cosmeticSubView, shopFilter, cosmeticSearch]);

  return (
    <div className="p-5 xl:p-7 flex flex-col gap-4 w-full flex-1 min-h-0 lg:overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-4 shrink-0">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">
            3D Skin & Cosmetic Studio
          </h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Paint skins in 3D or 2D, customize your Cosmetic Locker, and unlock capes, wings & auras in the Shop.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {wallet && wallet.accountRank && wallet.accountRank !== 'USER' && (
            <div
              className="px-3 py-2 rounded-xl text-xs font-bold flex items-center gap-1.5 border"
              style={{
                backgroundColor: rankTheme.bg,
                borderColor: rankTheme.border,
                color: rankTheme.text,
                boxShadow: `0 0 16px ${rankTheme.glow}`,
              }}
            >
              <ShieldCheck className="w-4 h-4 shrink-0" style={{ color: rankTheme.text }} />
              <span>{wallet.accountRank}</span>
              <span className="opacity-85 font-semibold">
                {wallet.hasStaffFreeUnlock
                  ? '• All Unlocked'
                  : wallet.hasPremiumDiscount
                  ? '• 25% Off'
                  : ''}
              </span>
            </div>
          )}
          {wallet && (
            <button
              onClick={() => {
                setRightTab('cosmetics');
                setCosmeticSubView('coins');
              }}
              title="Buy Star Coins & Bundles"
              className={`px-3.5 py-2 rounded-xl text-xs font-bold flex items-center gap-1.5 cursor-pointer transition border ${
                rightTab === 'cosmetics' && cosmeticSubView === 'coins'
                  ? 'bg-amber-400 text-slate-950 border-amber-300 shadow-[0_0_20px_rgba(251,191,36,0.35)]'
                  : 'bg-amber-500/15 border-amber-400/40 text-amber-300 hover:bg-amber-500/25 hover:border-amber-300'
              }`}
            >
              <Coins
                className={`w-4 h-4 ${
                  rightTab === 'cosmetics' && cosmeticSubView === 'coins'
                    ? 'text-slate-950'
                    : 'text-amber-400'
                }`}
              />
              <span>{(wallet.starCoins ?? 0).toLocaleString()}</span>
              <span className="opacity-80 font-medium">Star Coins</span>
              <span
                className={`ml-0.5 w-4 h-4 rounded-md flex items-center justify-center ${
                  rightTab === 'cosmetics' && cosmeticSubView === 'coins'
                    ? 'bg-slate-950/15 text-slate-950'
                    : 'bg-amber-400/20 text-amber-200'
                }`}
              >
                <Plus className="w-3 h-3" />
              </span>
            </button>
          )}
          <button
            onClick={() => {
              setRightTab('cosmetics');
              setCosmeticSubView('shop');
            }}
            className={`px-3.5 py-2 rounded-xl text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition ${
              rightTab === 'cosmetics' && cosmeticSubView === 'shop'
                ? 'bg-amber-400 text-slate-950 shadow-[0_0_20px_rgba(251,191,36,0.3)]'
                : 'bg-amber-500/15 border border-amber-400/40 text-amber-200 hover:bg-amber-500/25'
            }`}
          >
            <ShoppingBag className="w-3.5 h-3.5" />
            Cosmetic Shop
          </button>
          <button
            onClick={handleSaveWardrobe}
            className="px-3.5 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 hover:border-sky-400/40 flex items-center gap-1.5 cursor-pointer"
          >
            <Save className="w-3.5 h-3.5 text-sky-400" />
            Save to Wardrobe
          </button>
          <button
            disabled={uploadingMojang || activeAccount?.accountType !== 'microsoft'}
            onClick={handleUploadToMojang}
            className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 font-semibold text-xs flex items-center gap-1.5 cursor-pointer"
          >
            <Upload className="w-3.5 h-3.5" />
            {uploadingMojang ? 'Uploading...' : 'Apply to Mojang'}
          </button>
        </div>
      </div>

      {statusMsg && (
        <div className="px-4 py-2 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-300 flex items-center justify-between gap-2 shrink-0">
          <span>{statusMsg}</span>
          <button
            onClick={() => setStatusMsg('')}
            className="text-emerald-300/70 hover:text-white cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 flex-1 min-h-0">
        {/* Left 3D Preview Stage */}
        <div className="lg:col-span-4 xl:col-span-4 2xl:col-span-3 glass-card rounded-2xl p-4 flex flex-col gap-3 min-h-[420px] lg:min-h-0 lg:h-full">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs shrink-0">
            <div className="flex gap-1">
              {(['classic', 'slim'] as const).map((m) => (
                <button
                  key={m}
                  onClick={() => setVariant(m)}
                  className={`px-2.5 py-1 rounded-lg font-semibold capitalize cursor-pointer ${
                    variant === m
                      ? 'bg-sky-500/20 text-sky-300 border border-sky-400/40'
                      : 'surface-subtle text-slate-400'
                  }`}
                >
                  {m}
                </button>
              ))}
            </div>

            <div className="flex gap-1">
              {(['walk', 'run', 'idle', 'static'] as const).map((p) => (
                <button
                  key={p}
                  onClick={() => setPose(p)}
                  className={`px-2 py-1 rounded-lg capitalize cursor-pointer ${
                    pose === p ? 'bg-sky-500/20 text-sky-300' : 'surface-subtle text-slate-400'
                  }`}
                >
                  {p}
                </button>
              ))}
            </div>
          </div>

          <div className="flex-1 min-h-[360px] lg:min-h-0 rounded-xl bg-[#050812] border border-slate-800/80 relative overflow-hidden">
            <Skin3DCanvas
              skinCanvas={skinCanvas}
              textureVersion={texVersion}
              variant={variant}
              showOverlay={showOverlay}
              pose={pose}
              capeDataUrl={previewCapeUrl}
              capeWaveSpeed={cosmetics.capeWaveSpeed}
              capeWaveAmplitude={cosmetics.capeWaveAmplitude}
              wingsId={previewWingsId}
              headwearId={previewHeadwearId}
              petId={previewPetId}
              auraId={previewAuraId}
              auraIntensity={cosmetics.auraIntensity ?? 'Normal'}
              paintMode={rightTab === 'painter' && paintOn3D}
              onPaintPixel={applyPixelAction}
            />

            {previewItem && (
              <div className="absolute top-2.5 left-2.5 right-2.5 px-3 py-2 rounded-xl bg-slate-950/90 border border-amber-400/45 backdrop-blur-md flex items-center justify-between gap-2 text-xs shadow-lg">
                <div className="min-w-0">
                  <div className="text-[10px] uppercase tracking-wider font-bold text-amber-300">
                    3D Shop Preview
                  </div>
                  <div className="text-white font-semibold truncate">{previewItem.name}</div>
                </div>
                <div className="flex items-center gap-1.5 shrink-0">
                  {!previewItem.owned && wallet && (
                    <button
                      disabled={
                        buyingId === previewItem.id ||
                        (wallet.starCoins ?? 0) < (previewItem.price ?? 0)
                      }
                      onClick={() => handleBuyCosmetic(previewItem)}
                      className="px-2.5 py-1 rounded-lg bg-amber-400 hover:bg-amber-300 disabled:opacity-45 text-slate-950 font-bold text-[11px] flex items-center gap-1 cursor-pointer"
                    >
                      <Coins className="w-3 h-3" />
                      {buyingId === previewItem.id
                        ? '...'
                        : `Buy ${(previewItem.price ?? 0).toLocaleString()}`}
                    </button>
                  )}
                  <button
                    onClick={() => setPreviewItem(null)}
                    className="p-1 rounded-lg bg-slate-800 text-slate-300 hover:text-white cursor-pointer"
                    title="Clear preview"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            )}

            {(() => {
              const activeBadgeId =
                previewItem?.category === 'BADGE' ? previewItem.id : cosmetics.equippedBadge;
              const badgePreset = activeBadgeId
                ? starPresets.find((p) => p.id === activeBadgeId)
                : null;
              if (!badgePreset && cosmeticCategory !== 'BADGE') return null;
              const art = badgePreset ? getNonCapeArtwork(badgePreset) : null;
              return (
                <div className="absolute bottom-9 left-1/2 -translate-x-1/2 px-3 py-1 rounded-lg bg-slate-950/90 border border-slate-700/70 backdrop-blur-md flex items-center gap-1.5 text-xs pointer-events-none shadow">
                  <span className="text-amber-300">⭐</span>
                  <span className="font-semibold text-white">
                    {activeAccount?.username || 'Player'}
                  </span>
                  {art && (
                    <span
                      className="px-1.5 py-0.5 rounded text-[11px] font-bold"
                      style={{ color: art.primary, backgroundColor: `${art.secondary}99` }}
                      title={badgePreset?.name}
                    >
                      {art.glyph}
                    </span>
                  )}
                </div>
              );
            })()}

            <div className="absolute bottom-2.5 left-3 right-3 flex items-center justify-between text-[11px] text-slate-400 pointer-events-none">
              <span>
                {rightTab === 'painter' && paintOn3D
                  ? 'Left-click to paint 3D pixel • Scroll to zoom'
                  : 'Drag to orbit • Scroll to zoom'}
              </span>
              <span className="pointer-events-auto flex items-center gap-2">
                <label className="flex items-center gap-1 cursor-pointer text-slate-300">
                  <input
                    type="checkbox"
                    checked={showOverlay}
                    onChange={(e) => setShowOverlay(e.target.checked)}
                    className="accent-sky-400"
                  />
                  2nd Layer
                </label>
              </span>
            </div>
          </div>

          {/* Equipped Loadout Summary Strip */}
          {activeProfile && activeAccount && (
            <div className="grid grid-cols-3 xl:grid-cols-6 gap-1.5 text-[11px] shrink-0">
              {(
                [
                  ['Cape', cosmetics.equippedCape],
                  ['Wings', cosmetics.equippedWings],
                  ['Head', cosmetics.equippedHeadwear],
                  ['Pet', cosmetics.equippedPet ?? null],
                  ['Aura', cosmetics.equippedAura],
                  ['Badge', cosmetics.equippedBadge],
                ] as const
              ).map(([label, equippedId]) => {
                const match = equippedId ? starPresets.find((p) => p.id === equippedId) : null;
                return (
                  <div
                    key={label}
                    className="surface-subtle rounded-lg px-2 py-1.5 flex flex-col min-w-0"
                  >
                    <span className="text-[9px] uppercase tracking-wider text-slate-500">
                      {label}
                    </span>
                    <span className="text-slate-200 font-semibold truncate">
                      {match ? match.name : 'None'}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Right Workspace */}
        <div className="lg:col-span-8 xl:col-span-8 2xl:col-span-9 glass-card rounded-2xl p-5 flex flex-col gap-4 min-h-0 lg:h-full lg:overflow-hidden">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800 pb-3 shrink-0">
            <div className="flex flex-wrap gap-1.5">
              {(
                [
                  ['painter', '3D/2D Pixel Painter'],
                  ['wardrobe', 'Wardrobe & Mojang'],
                ] as const
              ).map(([id, label]) => (
                <button
                  key={id}
                  onClick={() => setRightTab(id)}
                  className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                    rightTab === id
                      ? 'bg-sky-500/20 border border-sky-400/40 text-sky-300'
                      : 'surface-subtle text-slate-400 hover:text-white'
                  }`}
                >
                  {label}
                </button>
              ))}
              <button
                onClick={() => {
                  setRightTab('cosmetics');
                  setCosmeticSubView('locker');
                }}
                className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer flex items-center gap-1.5 ${
                  rightTab === 'cosmetics' && cosmeticSubView === 'locker'
                    ? 'bg-sky-500/20 border border-sky-400/40 text-sky-300'
                    : 'surface-subtle text-slate-400 hover:text-white'
                }`}
              >
                <Sparkles className="w-3.5 h-3.5" />
                Cosmetic Locker
                {starPresets.length > 0 && (
                  <span className="px-1.5 py-0.2 rounded-md bg-slate-800 text-[10px] text-slate-300">
                    {ownedPresetsCount}
                  </span>
                )}
              </button>
              <button
                onClick={() => {
                  setRightTab('cosmetics');
                  setCosmeticSubView('shop');
                }}
                className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer flex items-center gap-1.5 ${
                  rightTab === 'cosmetics' && cosmeticSubView === 'shop'
                    ? 'bg-amber-500/20 border border-amber-400/50 text-amber-300'
                    : 'surface-subtle text-slate-300 hover:text-amber-200'
                }`}
              >
                <ShoppingBag className="w-3.5 h-3.5" />
                Shop
              </button>
            </div>
          </div>

          {/* 1. Built-In Pixel Painter */}
          {rightTab === 'painter' && (
            <div className="flex-1 min-h-0 overflow-y-auto pr-1 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-1.5">
                  {(
                    [
                      ['brush', Brush, 'Brush'],
                      ['eraser', Eraser, 'Eraser'],
                      ['eyedropper', Pipette, 'Eyedropper'],
                      ['fill', PaintBucket, 'Bucket Fill'],
                    ] as const
                  ).map(([t, Icon, title]) => (
                    <button
                      key={t}
                      onClick={() => setTool(t)}
                      className={`p-2 rounded-xl border cursor-pointer ${
                        tool === t
                          ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                          : 'surface-subtle text-slate-300'
                      }`}
                      title={title}
                    >
                      <Icon className="w-4 h-4" />
                    </button>
                  ))}

                  <input
                    type="color"
                    value={color}
                    onChange={(e) => setColor(e.target.value)}
                    className="w-9 h-9 rounded-lg bg-transparent border border-slate-700 cursor-pointer ml-1"
                    title="Brush Color"
                  />

                  <button
                    onClick={() => setMirrorX((v) => !v)}
                    className={`px-2.5 py-2 rounded-xl border text-xs font-semibold flex items-center gap-1 cursor-pointer ${
                      mirrorX
                        ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                        : 'surface-subtle text-slate-400'
                    }`}
                  >
                    <FlipHorizontal className="w-3.5 h-3.5" />
                    Mirror
                  </button>
                </div>

                <div className="flex items-center gap-1.5">
                  <button
                    onClick={() => setPaintOn3D((v) => !v)}
                    className={`px-2.5 py-1.5 rounded-lg text-xs font-semibold border cursor-pointer ${
                      paintOn3D
                        ? 'bg-emerald-500/15 border-emerald-500/35 text-emerald-300'
                        : 'surface-subtle text-slate-400'
                    }`}
                  >
                    {paintOn3D ? '3D Paint: ON' : '3D Orbit Only'}
                  </button>
                  <button
                    onClick={handleUndo}
                    className="p-2 rounded-lg surface-subtle text-slate-300 hover:text-white cursor-pointer"
                    title="Undo"
                  >
                    <RotateCcw className="w-3.5 h-3.5" />
                  </button>
                  <button
                    onClick={handleRedo}
                    className="p-2 rounded-lg surface-subtle text-slate-300 hover:text-white cursor-pointer"
                    title="Redo"
                  >
                    <RotateCw className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4 items-start">
                <div className="space-y-1.5">
                  <div className="text-[11px] font-semibold text-slate-400">
                    2D 64×64 UV Canvas (Click or drag to paint)
                  </div>
                  <canvas
                    ref={uvCanvasRef}
                    width={256}
                    height={256}
                    onPointerDown={(e) => {
                      uvDragging.current = true;
                      const rect = e.currentTarget.getBoundingClientRect();
                      const px = Math.floor(((e.clientX - rect.left) / rect.width) * 64);
                      const py = Math.floor(((e.clientY - rect.top) / rect.height) * 64);
                      applyPixelAction(px, py, 'down');
                    }}
                    onPointerMove={(e) => {
                      if (!uvDragging.current) return;
                      const rect = e.currentTarget.getBoundingClientRect();
                      const px = Math.floor(((e.clientX - rect.left) / rect.width) * 64);
                      const py = Math.floor(((e.clientY - rect.top) / rect.height) * 64);
                      applyPixelAction(px, py, 'move');
                    }}
                    onPointerUp={() => {
                      uvDragging.current = false;
                    }}
                    onPointerLeave={() => {
                      uvDragging.current = false;
                    }}
                    className="w-64 h-64 xl:w-80 xl:h-80 rounded-xl border border-slate-700 pixelated cursor-crosshair"
                  />
                </div>

                <div className="space-y-3">
                  <div className="space-y-1">
                    <label className="text-xs font-semibold text-slate-300">Skin Name</label>
                    <input
                      value={skinName}
                      onChange={(e) => setSkinName(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl surface-subtle text-xs text-white"
                    />
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <label className="px-3 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 hover:border-sky-400/40 cursor-pointer flex items-center gap-1.5">
                      <Upload className="w-3.5 h-3.5 text-sky-400" />
                      Import PNG
                      <input
                        type="file"
                        accept="image/png"
                        className="hidden"
                        onChange={(e) => {
                          const file = e.target.files?.[0];
                          if (!file) return;
                          const reader = new FileReader();
                          reader.onload = () => {
                            if (typeof reader.result === 'string') {
                              setEditingSkinId(null);
                              setSkinName(file.name.replace(/\.png$/i, ''));
                              loadDataUrlOntoCanvas(reader.result);
                            }
                          };
                          reader.readAsDataURL(file);
                        }}
                      />
                    </label>
                    <button
                      onClick={() => {
                        const a = document.createElement('a');
                        a.href = skinCanvas.toDataURL('image/png');
                        a.download = `${skinName || 'skin'}.png`;
                        a.click();
                      }}
                      className="px-3 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 hover:border-sky-400/40 flex items-center gap-1.5 cursor-pointer"
                    >
                      <Download className="w-3.5 h-3.5 text-sky-400" />
                      Export PNG
                    </button>
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* 2. Wardrobe & Player Fetch */}
          {rightTab === 'wardrobe' && (
            <div className="flex-1 min-h-0 flex flex-col gap-4">
              <div className="flex gap-2">
                <input
                  value={lookupName}
                  onChange={(e) => setLookupName(e.target.value)}
                  onKeyDown={async (e) => {
                    if (e.key === 'Enter' && lookupName.trim()) {
                      setFetchingPlayer(true);
                      try {
                        const res = await launcherApi.fetchPlayerSkin(lookupName.trim());
                        setEditingSkinId(null);
                        setSkinName(res.username);
                        setVariant(res.variant === 'slim' ? 'slim' : 'classic');
                        loadDataUrlOntoCanvas(res.skinDataUrl);
                        setStatusMsg(`Loaded ${res.username}'s skin (${res.variant})`);
                      } catch (err) {
                        onError(String(err));
                      } finally {
                        setFetchingPlayer(false);
                      }
                    }
                  }}
                  placeholder="Fetch any player's skin by Minecraft username..."
                  className="flex-1 px-3 py-2 rounded-xl surface-subtle text-xs text-white"
                />
                <button
                  disabled={fetchingPlayer || !lookupName.trim()}
                  onClick={async () => {
                    setFetchingPlayer(true);
                    try {
                      const res = await launcherApi.fetchPlayerSkin(lookupName.trim());
                      setEditingSkinId(null);
                      setSkinName(res.username);
                      setVariant(res.variant === 'slim' ? 'slim' : 'classic');
                      loadDataUrlOntoCanvas(res.skinDataUrl);
                      setStatusMsg(`Loaded ${res.username}'s skin (${res.variant})`);
                    } catch (err) {
                      onError(String(err));
                    } finally {
                      setFetchingPlayer(false);
                    }
                  }}
                  className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 font-semibold text-xs flex items-center gap-1.5 cursor-pointer"
                >
                  <Search className="w-3.5 h-3.5" />
                  {fetchingPlayer ? '...' : 'Fetch'}
                </button>
              </div>

              {mojangCapes.length > 0 && (
                <div className="surface-subtle rounded-xl p-3 space-y-2">
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-semibold text-white">Official Mojang Capes</span>
                    <button
                      onClick={() =>
                        activeAccount &&
                        launcherApi
                          .setMojangCape(activeAccount.uuid, null)
                          .then(() => launcherApi.getMojangCapes(activeAccount.uuid))
                          .then(setMojangCapes)
                          .catch((e) => onError(String(e)))
                      }
                      className="text-[11px] text-slate-400 hover:text-white cursor-pointer"
                    >
                      Hide Cape
                    </button>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    {mojangCapes.map((c) => (
                      <button
                        key={c.id}
                        onClick={() =>
                          activeAccount &&
                          launcherApi
                            .setMojangCape(activeAccount.uuid, c.id)
                            .then(() => launcherApi.getMojangCapes(activeAccount.uuid))
                            .then(setMojangCapes)
                            .catch((e) => onError(String(e)))
                        }
                        className={`px-3 py-1.5 rounded-lg text-xs border cursor-pointer ${
                          c.state === 'ACTIVE'
                            ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-300'
                            : 'bg-slate-900 border-slate-700 text-slate-300'
                        }`}
                      >
                        {c.alias}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5 gap-3 flex-1 min-h-0 overflow-y-auto pr-1 content-start">
                {wardrobe.length === 0 ? (
                  <div className="col-span-full py-8 text-center text-xs text-slate-500">
                    No skins saved yet — click &ldquo;Save to Wardrobe&rdquo; above!
                  </div>
                ) : (
                  wardrobe.map((w) => (
                    <div
                      key={w.id}
                      className="surface-subtle rounded-xl p-3 flex flex-col justify-between gap-2"
                    >
                      <div className="flex items-center gap-2.5">
                        <img
                          src={w.dataUrl}
                          alt={w.name}
                          className="w-10 h-10 rounded bg-slate-900 pixelated border border-slate-700"
                        />
                        <div className="min-w-0">
                          <div className="text-xs font-semibold text-white truncate">{w.name}</div>
                          <div className="text-[10px] text-slate-400 capitalize">{w.variant}</div>
                        </div>
                      </div>
                      <div className="flex justify-between gap-1.5">
                        <button
                          onClick={() => {
                            setEditingSkinId(w.id);
                            setSkinName(w.name);
                            setVariant(w.variant === 'slim' ? 'slim' : 'classic');
                            loadDataUrlOntoCanvas(w.dataUrl);
                          }}
                          className="flex-1 py-1 rounded-lg bg-sky-500/15 text-sky-300 text-[11px] font-semibold cursor-pointer"
                        >
                          Load
                        </button>
                        <button
                          onClick={async () => {
                            await launcherApi.deleteWardrobeSkin(w.id);
                            setWardrobe(await launcherApi.listWardrobeSkins());
                          }}
                          className="p-1 rounded-lg bg-slate-800 text-slate-400 hover:text-rose-400 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  ))
                )}
              </div>
            </div>
          )}

          {/* 3. Star Client Cosmetic Locker & Shop */}
          {rightTab === 'cosmetics' && (
            <div className="flex-1 min-h-0 flex flex-col gap-3.5">
              {!activeProfile || !activeAccount ? (
                <div className="text-xs text-slate-400 py-10 text-center">
                  Select an active Profile and Account to manage your Star Client Cosmetics & Star Coins.
                </div>
              ) : (
                <>
                  {/* Wallet + Locker/Shop Mode Bar */}
                  <div className="flex flex-wrap items-center justify-between gap-2.5 surface-subtle rounded-xl p-3 shrink-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-950/70 border border-slate-800">
                        <button
                          onClick={() => setCosmeticSubView('locker')}
                          className={`px-3 py-1.5 rounded-lg text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition ${
                            cosmeticSubView === 'locker'
                              ? 'bg-sky-500/25 text-sky-300 border border-sky-400/40'
                              : 'text-slate-400 hover:text-white'
                          }`}
                        >
                          <Sparkles className="w-3.5 h-3.5" />
                          Locker ({ownedPresetsCount}/{starPresets.length})
                        </button>
                        <button
                          onClick={() => setCosmeticSubView('shop')}
                          className={`px-3 py-1.5 rounded-lg text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition ${
                            cosmeticSubView === 'shop'
                              ? 'bg-amber-500/25 text-amber-300 border border-amber-400/45'
                              : 'text-slate-400 hover:text-amber-200'
                          }`}
                        >
                          <ShoppingBag className="w-3.5 h-3.5" />
                          Cosmetic Shop ({starPresets.length - ownedPresetsCount} new)
                        </button>
                        <button
                          onClick={() => setCosmeticSubView('coins')}
                          className={`px-3 py-1.5 rounded-lg text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition ${
                            cosmeticSubView === 'coins'
                              ? 'bg-amber-400 text-slate-950 font-bold'
                              : 'text-amber-300/85 hover:text-amber-200'
                          }`}
                        >
                          <Coins className="w-3.5 h-3.5" />
                          Coin Bundles
                        </button>
                      </div>

                      {wallet && wallet.canClaimDaily && (
                        <button
                          disabled={claimingDaily}
                          onClick={handleClaimDaily}
                          title={`Day ${wallet.dailyStreak + 1} Daily Login Streak Reward`}
                          className="px-3 py-1.5 rounded-xl bg-gradient-to-r from-amber-500 to-orange-500 hover:from-amber-400 hover:to-orange-400 disabled:opacity-50 text-slate-950 font-bold text-xs flex items-center gap-1.5 cursor-pointer shadow-[0_0_16px_rgba(245,158,11,0.35)]"
                        >
                          <Gift className="w-3.5 h-3.5" />
                          {claimingDaily
                            ? 'Claiming...'
                            : `Claim Daily +${wallet.nextDailyReward} Coins`}
                        </button>
                      )}
                    </div>

                    <div className="flex items-center gap-2">
                      {wallet && (
                        <div className="text-[11px] text-slate-400 hidden xl:block">
                          Streak: <span className="text-amber-300 font-semibold">{wallet.dailyStreak}d</span>
                        </div>
                      )}
                      <button
                        disabled={syncingCosmetics}
                        onClick={() => refreshCosmetics(true).then(() => setStatusMsg('Synced cosmetics with in-game Star Client config'))}
                        className="px-2.5 py-1.5 rounded-xl text-xs font-semibold border surface-subtle text-slate-300 hover:border-sky-400/40 hover:text-sky-200 flex items-center gap-1.5 cursor-pointer disabled:opacity-50"
                        title="Sync loadout & unlocks with in-game Star Client config"
                      >
                        <RefreshCw className={`w-3.5 h-3.5 ${syncingCosmetics ? 'animate-spin' : ''}`} />
                        Sync
                      </button>
                      <button
                        onClick={() => setShowPhysicsControls((v) => !v)}
                        className={`px-2.5 py-1.5 rounded-xl text-xs font-semibold border flex items-center gap-1.5 cursor-pointer ${
                          showPhysicsControls
                            ? 'bg-sky-500/20 border-sky-400/40 text-sky-300'
                            : 'surface-subtle text-slate-300 hover:border-slate-600'
                        }`}
                      >
                        <Sliders className="w-3.5 h-3.5" />
                        Cape Physics
                      </button>
                    </div>
                  </div>

                  {/* Collapsible Cape Physics Bar */}
                  {showPhysicsControls && (
                    <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 text-xs shrink-0">
                      <div className="surface-subtle rounded-xl p-2.5 space-y-1">
                        <div className="flex justify-between text-slate-300">
                          <span>Cape Wave Speed</span>
                          <span className="font-mono text-sky-300">
                            {cosmetics.capeWaveSpeed.toFixed(1)}x
                          </span>
                        </div>
                        <input
                          type="range"
                          min={0.2}
                          max={2.5}
                          step={0.1}
                          value={cosmetics.capeWaveSpeed}
                          onChange={(e) =>
                            saveStarCosmetics({
                              ...cosmetics,
                              capeWaveSpeed: Number(e.target.value),
                            })
                          }
                          className="w-full accent-sky-400"
                        />
                      </div>
                      <div className="surface-subtle rounded-xl p-2.5 space-y-1">
                        <div className="flex justify-between text-slate-300">
                          <span>Wave Amplitude</span>
                          <span className="font-mono text-sky-300">
                            {cosmetics.capeWaveAmplitude.toFixed(1)}x
                          </span>
                        </div>
                        <input
                          type="range"
                          min={0.2}
                          max={2.0}
                          step={0.1}
                          value={cosmetics.capeWaveAmplitude}
                          onChange={(e) =>
                            saveStarCosmetics({
                              ...cosmetics,
                              capeWaveAmplitude: Number(e.target.value),
                            })
                          }
                          className="w-full accent-sky-400"
                        />
                      </div>
                      <label className="surface-subtle rounded-xl p-2.5 flex items-center justify-between cursor-pointer">
                        <span className="text-slate-300">Wind Sway</span>
                        <input
                          type="checkbox"
                          checked={cosmetics.capeWindSway}
                          onChange={(e) =>
                            saveStarCosmetics({ ...cosmetics, capeWindSway: e.target.checked })
                          }
                          className="w-4 h-4 accent-sky-400"
                        />
                      </label>
                      <label className="surface-subtle rounded-xl p-2.5 flex items-center justify-between cursor-pointer">
                        <span className="text-slate-300">Auto-Hide Helmet Headwear</span>
                        <input
                          type="checkbox"
                          checked={cosmetics.autoHideHelmetHeadwear ?? false}
                          onChange={(e) =>
                            saveStarCosmetics({
                              ...cosmetics,
                              autoHideHelmetHeadwear: e.target.checked,
                            })
                          }
                          className="w-4 h-4 accent-sky-400"
                        />
                      </label>
                      <label className="surface-subtle rounded-xl p-2.5 flex items-center justify-between cursor-pointer">
                        <span className="text-slate-300">Auto-Hide Elytra Wings</span>
                        <input
                          type="checkbox"
                          checked={cosmetics.autoHideElytraWings ?? true}
                          onChange={(e) =>
                            saveStarCosmetics({
                              ...cosmetics,
                              autoHideElytraWings: e.target.checked,
                            })
                          }
                          className="w-4 h-4 accent-sky-400"
                        />
                      </label>
                      <div className="surface-subtle rounded-xl p-2.5 flex items-center justify-between gap-2">
                        <span className="text-slate-300">Aura Mode</span>
                        <select
                          value={cosmetics.auraMode || 'Always'}
                          onChange={(e) =>
                            saveStarCosmetics({ ...cosmetics, auraMode: e.target.value })
                          }
                          className="px-2 py-1 rounded-lg bg-slate-950 border border-slate-700 text-xs text-sky-300"
                        >
                          <option value="Always">Always</option>
                          <option value="Only Moving">Only Moving</option>
                          <option value="Only Sprinting">Only Sprinting</option>
                        </select>
                      </div>
                      <div className="surface-subtle rounded-xl p-2.5 flex items-center justify-between gap-2">
                        <span className="text-slate-300">Aura Intensity</span>
                        <select
                          value={cosmetics.auraIntensity || 'Normal'}
                          onChange={(e) =>
                            saveStarCosmetics({ ...cosmetics, auraIntensity: e.target.value })
                          }
                          className="px-2 py-1 rounded-lg bg-slate-950 border border-slate-700 text-xs text-sky-300"
                        >
                          <option value="Low">Low</option>
                          <option value="Normal">Normal</option>
                          <option value="High">High</option>
                        </select>
                      </div>
                      <label className="surface-subtle rounded-xl p-2.5 flex items-center justify-between cursor-pointer">
                        <span className="text-slate-300">Hide Aura in 1st-Person</span>
                        <input
                          type="checkbox"
                          checked={cosmetics.hideAuraInFirstPerson ?? false}
                          onChange={(e) =>
                            saveStarCosmetics({
                              ...cosmetics,
                              hideAuraInFirstPerson: e.target.checked,
                            })
                          }
                          className="w-4 h-4 accent-sky-400"
                        />
                      </label>
                    </div>
                  )}

                  {/* Category Filter Pills + Search (Locker & Shop) */}
                  {cosmeticSubView !== 'coins' && (
                  <div className="flex flex-wrap items-center justify-between gap-2 shrink-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      {(
                        [
                          ['ALL', 'All'],
                          ['CAPE', 'Capes'],
                          ['WINGS', 'Wings'],
                          ['HEADWEAR', 'Headwear'],
                          ['PET', 'Pets'],
                          ['AURA', 'Auras'],
                          ['BADGE', 'Badges'],
                        ] as const
                      ).map(([cat, label]) => {
                        const count = starPresets.filter((p) => {
                          if (cat !== 'ALL' && p.category !== cat) return false;
                          return cosmeticSubView === 'locker' ? p.owned : true;
                        }).length;
                        return (
                          <button
                            key={cat}
                            onClick={() => setCosmeticCategory(cat)}
                            className={`px-3 py-1.5 rounded-xl text-xs font-semibold cursor-pointer transition flex items-center gap-1.5 ${
                              cosmeticCategory === cat
                                ? 'bg-sky-500/20 border border-sky-400/45 text-sky-300'
                                : 'surface-subtle text-slate-400 hover:text-white'
                            }`}
                          >
                            <span>{label}</span>
                            <span className="text-[10px] opacity-75">{count}</span>
                          </button>
                        );
                      })}
                    </div>

                    <div className="flex items-center gap-2">
                      {cosmeticSubView === 'shop' && (
                        <div className="flex items-center gap-1 surface-subtle rounded-xl p-1 text-[11px]">
                          {(
                            [
                              ['all', 'All'],
                              ['unowned', 'Unowned'],
                              ['owned', 'Owned'],
                            ] as const
                          ).map(([f, lbl]) => (
                            <button
                              key={f}
                              onClick={() => setShopFilter(f)}
                              className={`px-2 py-1 rounded-lg font-semibold cursor-pointer ${
                                shopFilter === f
                                  ? 'bg-amber-500/20 text-amber-300'
                                  : 'text-slate-400 hover:text-white'
                              }`}
                            >
                              {lbl}
                            </button>
                          ))}
                        </div>
                      )}

                      <div className="relative">
                        <Search className="w-3.5 h-3.5 text-slate-500 absolute left-2.5 top-1/2 -translate-y-1/2" />
                        <input
                          value={cosmeticSearch}
                          onChange={(e) => setCosmeticSearch(e.target.value)}
                          placeholder="Search cosmetics..."
                          className="pl-8 pr-3 py-1.5 rounded-xl surface-subtle text-xs text-white w-44 sm:w-52"
                        />
                      </div>
                    </div>
                  </div>
                  )}

                  {/* Star Coins & Bundles Store View */}
                  {cosmeticSubView === 'coins' ? (
                    <div className="flex-1 min-h-0 overflow-y-auto pr-1 space-y-5 pb-2">
                      {bundleReceipt && (
                        <div className="p-4 rounded-2xl bg-emerald-500/15 border border-emerald-400/40 flex flex-wrap items-center justify-between gap-3">
                          <div className="space-y-0.5">
                            <div className="text-xs font-bold uppercase tracking-wider text-emerald-300 flex items-center gap-1.5">
                              <Check className="w-4 h-4" />
                              Order Complete • {bundleReceipt.orderNumber}
                            </div>
                            <div className="text-sm font-semibold text-white">
                              {bundleReceipt.productName} (+{bundleReceipt.coinsAdded.toLocaleString()} Star Coins) credited to{' '}
                              {activeAccount.username}!
                            </div>
                          </div>
                          <button
                            onClick={() => setBundleReceipt(null)}
                            className="p-1.5 rounded-lg bg-slate-900/70 text-slate-300 hover:text-white cursor-pointer"
                          >
                            <X className="w-4 h-4" />
                          </button>
                        </div>
                      )}

                      {/* 7-Day Daily Streak Calendar */}
                      <div className="surface-subtle rounded-2xl p-4 space-y-3">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div>
                            <div className="text-xs font-bold uppercase tracking-wider text-amber-300 flex items-center gap-1.5">
                              <Gift className="w-4 h-4" />
                              Daily Star Coins & Streak Rewards
                            </div>
                            <div className="text-xs text-slate-400 mt-0.5">
                              Current Streak:{' '}
                              <span className="text-amber-300 font-semibold">
                                {wallet?.dailyStreak ?? 0} day(s)
                              </span>{' '}
                              • Best: {wallet?.bestDailyStreak ?? 0}d
                            </div>
                          </div>
                          <div className="flex items-center gap-2">
                            {wallet?.canClaimDaily ? (
                              <button
                                disabled={claimingDaily}
                                onClick={handleClaimDaily}
                                className="px-3.5 py-2 rounded-xl bg-gradient-to-r from-amber-500 to-orange-500 hover:from-amber-400 hover:to-orange-400 text-slate-950 font-bold text-xs flex items-center gap-1.5 cursor-pointer"
                              >
                                <Gift className="w-3.5 h-3.5" />
                                {claimingDaily
                                  ? 'Claiming...'
                                  : `Claim +${wallet.nextDailyReward} Coins`}
                              </button>
                            ) : (
                              <span className="px-3 py-1.5 rounded-xl bg-emerald-500/15 border border-emerald-500/35 text-emerald-300 text-xs font-semibold flex items-center gap-1">
                                <Check className="w-3.5 h-3.5" />
                                Claimed Today
                              </span>
                            )}
                            <button
                              onClick={handleOpenWebStore}
                              className="px-3 py-2 rounded-xl surface-subtle text-xs font-semibold text-sky-300 hover:border-sky-400/50 flex items-center gap-1.5 cursor-pointer"
                            >
                              <ExternalLink className="w-3.5 h-3.5" />
                              Web Store
                            </button>
                          </div>
                        </div>

                        <div className="grid grid-cols-7 gap-2">
                          {[1, 2, 3, 4, 5, 6, 7].map((day) => {
                            const rewards = [100, 125, 150, 175, 200, 250, 350];
                            const reward = rewards[day - 1];
                            const streak = wallet?.dailyStreak ?? 0;
                            const canClaim = wallet?.canClaimDaily ?? true;
                            const activeDay = canClaim
                              ? Math.min(7, streak + 1)
                              : Math.min(7, Math.max(1, streak));
                            const reached = !canClaim
                              ? day <= Math.min(7, streak)
                              : day < Math.min(7, streak + 1);
                            const isToday = day === activeDay;
                            return (
                              <div
                                key={day}
                                className={`rounded-xl p-2 text-center border ${
                                  reached
                                    ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-300'
                                    : isToday && canClaim
                                    ? 'bg-amber-500/20 border-amber-400/60 text-amber-200'
                                    : 'bg-slate-950/60 border-slate-800 text-slate-400'
                                }`}
                              >
                                <div className="text-[10px] font-bold">
                                  {day === 7 ? 'D7+' : `Day ${day}`}
                                </div>
                                <div className="text-xs font-bold text-white mt-0.5">
                                  +{reward}
                                </div>
                              </div>
                            );
                          })}
                        </div>
                      </div>

                      {/* Star Coins Packs */}
                      <div className="space-y-2.5">
                        <div className="flex items-center justify-between">
                          <h3 className="font-display text-sm font-bold text-white flex items-center gap-2">
                            <Coins className="w-4 h-4 text-amber-400" />
                            Star Coins Bundles
                          </h3>
                          <span className="text-[11px] text-slate-400">
                            Syncs directly with {activeAccount.username}&apos;s wallet
                          </span>
                        </div>

                        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-3.5">
                          {STAR_COIN_BUNDLES.map((pack) => (
                            <div
                              key={pack.sku}
                              onClick={() => setCheckoutBundle(pack)}
                              className={`group rounded-2xl p-4 border flex flex-col justify-between gap-3 cursor-pointer transition bg-slate-900/70 ${
                                pack.featured
                                  ? 'border-amber-400/50 hover:border-amber-300 shadow-[0_0_24px_rgba(251,191,36,0.12)]'
                                  : 'border-slate-700/70 hover:border-amber-400/55'
                              }`}
                            >
                              <div className="space-y-3">
                                <div className="flex items-center justify-between gap-2 min-h-[22px]">
                                  <span className="text-[10px] font-bold uppercase tracking-wider text-amber-300/90">
                                    Star Coins Pack
                                  </span>
                                  {pack.badge && (
                                    <span className="px-2 py-0.5 rounded-md bg-amber-500/20 border border-amber-400/45 text-[10px] font-bold text-amber-200">
                                      {pack.badge}
                                    </span>
                                  )}
                                </div>

                                <div className="w-full py-4 rounded-xl bg-gradient-to-b from-amber-500/18 via-orange-500/10 to-slate-950/80 border border-amber-500/25 flex flex-col items-center justify-center gap-1.5">
                                  <div className="w-14 h-14 rounded-2xl bg-amber-400/20 border border-amber-300/40 flex items-center justify-center group-hover:scale-105 transition-transform">
                                    <Coins className="w-8 h-8 text-amber-300" />
                                  </div>
                                  <div className="text-lg font-display font-bold text-amber-200">
                                    {pack.coinsAmount.toLocaleString()}
                                  </div>
                                </div>

                                <div>
                                  <div className="text-sm font-bold text-white">{pack.name}</div>
                                  <div className="text-[11px] font-semibold text-amber-300/90">
                                    {pack.subtitle}
                                  </div>
                                  <div className="text-[11px] text-slate-400 mt-1 line-clamp-2 min-h-[2rem]">
                                    {pack.description}
                                  </div>
                                </div>
                              </div>

                              <button
                                onClick={(e) => {
                                  e.stopPropagation();
                                  setCheckoutBundle(pack);
                                }}
                                className="w-full py-2.5 px-3 rounded-xl bg-amber-400 hover:bg-amber-300 text-slate-950 font-bold text-xs flex items-center justify-between cursor-pointer transition"
                              >
                                <span className="flex items-center gap-1.5">
                                  <CreditCard className="w-3.5 h-3.5" />
                                  Purchase
                                </span>
                                <span>{pack.priceEur}</span>
                              </button>
                            </div>
                          ))}
                        </div>
                      </div>

                      {/* Featured Bundles & Premium Supporter Packs */}
                      <div className="space-y-2.5">
                        <h3 className="font-display text-sm font-bold text-white flex items-center gap-2">
                          <Crown className="w-4 h-4 text-fuchsia-400" />
                          Featured Bundles & Supporter Passes
                        </h3>

                        <div className="grid grid-cols-1 md:grid-cols-3 gap-3.5">
                          {STAR_FEATURED_BUNDLES.map((pack) => (
                            <div
                              key={pack.sku}
                              onClick={() => setCheckoutBundle(pack)}
                              className="group rounded-2xl p-4 border border-fuchsia-500/35 hover:border-fuchsia-400/70 bg-gradient-to-b from-fuchsia-500/12 via-slate-900/75 to-slate-950/90 flex flex-col justify-between gap-3 cursor-pointer transition"
                            >
                              <div className="space-y-2">
                                <div className="flex items-center justify-between gap-2">
                                  <span className="px-2 py-0.5 rounded-md bg-fuchsia-500/20 border border-fuchsia-400/40 text-[10px] font-bold uppercase text-fuchsia-200">
                                    {pack.category}
                                  </span>
                                  {pack.badge && (
                                    <span className="px-2 py-0.5 rounded-md bg-amber-500/20 border border-amber-400/40 text-[10px] font-bold text-amber-200">
                                      {pack.badge}
                                    </span>
                                  )}
                                </div>
                                <div className="text-base font-display font-bold text-white">
                                  {pack.name}
                                </div>
                                <div className="text-xs font-semibold text-fuchsia-300">
                                  {pack.subtitle}
                                </div>
                                <p className="text-[11px] text-slate-300/90 leading-relaxed">
                                  {pack.description}
                                </p>
                              </div>

                              <button
                                onClick={(e) => {
                                  e.stopPropagation();
                                  setCheckoutBundle(pack);
                                }}
                                className="w-full py-2.5 px-3 rounded-xl bg-gradient-to-r from-fuchsia-500 to-sky-500 hover:from-fuchsia-400 hover:to-sky-400 text-slate-950 font-bold text-xs flex items-center justify-between cursor-pointer transition"
                              >
                                <span className="flex items-center gap-1.5">
                                  <ShoppingBag className="w-3.5 h-3.5" />
                                  Get Bundle
                                </span>
                                <span>{pack.priceEur}</span>
                              </button>
                            </div>
                          ))}
                        </div>
                      </div>
                    </div>
                  ) : (
                  <div className="flex-1 min-h-0 overflow-y-auto pr-1">
                    {filteredCosmetics.length === 0 ? (
                      <div className="py-12 text-center space-y-3">
                        <div className="text-sm text-slate-400">
                          {cosmeticSubView === 'locker'
                            ? 'No unlocked cosmetics match this filter yet.'
                            : 'No shop cosmetics match this filter.'}
                        </div>
                        {cosmeticSubView === 'locker' && (
                          <button
                            onClick={() => {
                              setCosmeticSubView('shop');
                              setShopFilter('unowned');
                            }}
                            className="px-4 py-2 rounded-xl bg-amber-500/20 border border-amber-400/40 text-amber-300 text-xs font-semibold cursor-pointer inline-flex items-center gap-1.5"
                          >
                            <ShoppingBag className="w-3.5 h-3.5" />
                            Browse Cosmetic Shop
                          </button>
                        )}
                      </div>
                    ) : (
                      <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5 gap-3.5 pb-2">
                        {filteredCosmetics.map((item) => {
                          const equipped = getEquippedForCategory(item.category) === item.id;
                          const previewing = previewItem?.id === item.id;
                          const theme = getRarityTheme(item.rarity);
                          const price = typeof item.price === 'number' ? item.price : 0;
                          const balance = wallet?.starCoins ?? 0;
                          const canAfford = balance >= price;

                          return (
                            <div
                              key={item.id}
                              onClick={() => {
                                if (item.owned) {
                                  equipPreset(item);
                                } else {
                                  setPreviewItem((cur) => (cur?.id === item.id ? null : item));
                                }
                              }}
                              className={`group rounded-2xl p-3 border flex flex-col justify-between gap-2.5 transition cursor-pointer bg-slate-900/60 ${
                                equipped
                                  ? 'border-sky-400/75 bg-sky-500/12 shadow-[0_0_24px_rgba(56,189,248,0.18)]'
                                  : previewing
                                  ? 'border-amber-400/75 bg-amber-500/10 shadow-[0_0_24px_rgba(251,191,36,0.16)]'
                                  : theme.border
                              }`}
                            >
                              <div className="space-y-2.5">
                                <div className="flex items-center justify-between gap-1.5">
                                  <span
                                    className={`px-2 py-0.5 rounded-md text-[10px] font-bold uppercase tracking-wider ${theme.badge}`}
                                  >
                                    {item.rarity}
                                  </span>
                                  {equipped ? (
                                    <span className="px-2 py-0.5 rounded-md bg-emerald-500/20 border border-emerald-400/40 text-[10px] font-bold text-emerald-300 flex items-center gap-1">
                                      <Check className="w-3 h-3" />
                                      Equipped
                                    </span>
                                  ) : item.owned ? (
                                    <span
                                      className="text-[10px] font-semibold"
                                      style={
                                        wallet?.hasStaffFreeUnlock && item.id !== 'starclient_official'
                                          ? { color: rankTheme.text }
                                          : { color: '#94a3b8' }
                                      }
                                    >
                                      {wallet?.hasStaffFreeUnlock && item.id !== 'starclient_official'
                                        ? `${wallet.accountRank} Free`
                                        : 'Owned'}
                                    </span>
                                  ) : (
                                    <span className="text-[10px] font-bold text-amber-300 flex items-center gap-1">
                                      <Lock className="w-3 h-3" />
                                      {price.toLocaleString()}
                                    </span>
                                  )}
                                </div>

                                <CosmeticVisualPreview preset={item} />

                                <div className="min-w-0">
                                  <div className="text-sm font-bold text-white truncate">
                                    {item.name}
                                  </div>
                                  <div className="text-[11px] text-slate-400 line-clamp-2 mt-0.5 min-h-[2rem]">
                                    {item.description}
                                  </div>
                                </div>
                              </div>

                              <div
                                className="flex items-center gap-1.5 pt-1"
                                onClick={(e) => e.stopPropagation()}
                              >
                                {item.owned ? (
                                  <button
                                    onClick={() => equipPreset(item)}
                                    className={`w-full py-2 rounded-xl text-xs font-bold cursor-pointer transition flex items-center justify-center gap-1.5 ${
                                      equipped
                                        ? 'bg-sky-500/25 border border-sky-400/50 text-sky-200 hover:bg-sky-500/35'
                                        : 'bg-slate-800/90 hover:bg-sky-500 hover:text-slate-950 text-slate-200 border border-slate-700'
                                    }`}
                                  >
                                    {equipped ? 'Unequip' : 'Equip'}
                                  </button>
                                ) : (
                                  <>
                                    {item.category === 'CAPE' && (
                                      <button
                                        onClick={() =>
                                          setPreviewItem((cur) =>
                                            cur?.id === item.id ? null : item,
                                          )
                                        }
                                        className={`px-2.5 py-2 rounded-xl text-xs font-semibold border cursor-pointer flex items-center gap-1 ${
                                          previewing
                                            ? 'bg-amber-500/20 border-amber-400/50 text-amber-200'
                                            : 'surface-subtle text-slate-300 hover:text-white'
                                        }`}
                                        title="Preview cape in 3D"
                                      >
                                        <Eye className="w-3.5 h-3.5" />
                                      </button>
                                    )}
                                    <button
                                      disabled={buyingId === item.id || !canAfford}
                                      onClick={() => handleBuyCosmetic(item)}
                                      className={`flex-1 py-2 px-2.5 rounded-xl text-xs font-bold flex items-center justify-center gap-1.5 transition ${
                                        canAfford
                                          ? 'bg-amber-400 hover:bg-amber-300 text-slate-950 cursor-pointer shadow-sm'
                                          : 'bg-slate-800/70 text-slate-500 border border-slate-700/60 cursor-not-allowed'
                                      }`}
                                    >
                                      <Coins className="w-3.5 h-3.5 shrink-0" />
                                      <span>
                                        {buyingId === item.id
                                          ? 'Buying...'
                                          : canAfford
                                          ? `Buy ${price.toLocaleString()}`
                                          : `Need ${Math.max(0, price - balance).toLocaleString()}`}
                                      </span>
                                    </button>
                                  </>
                                )}
                              </div>
                            </div>
                          );
                        })}

                        {cosmeticSubView === 'locker' &&
                          starPresets.length > ownedPresetsCount && (
                            <button
                              onClick={() => {
                                setCosmeticSubView('shop');
                                setShopFilter('unowned');
                              }}
                              className="rounded-2xl p-4 border-2 border-dashed border-amber-500/35 hover:border-amber-400/70 bg-amber-500/5 hover:bg-amber-500/10 flex flex-col items-center justify-center text-center gap-2.5 min-h-[240px] cursor-pointer transition"
                            >
                              <div className="w-12 h-12 rounded-2xl bg-amber-500/20 border border-amber-400/40 flex items-center justify-center text-amber-300">
                                <ShoppingBag className="w-6 h-6" />
                              </div>
                              <div>
                                <div className="text-sm font-bold text-amber-200">
                                  Visit Cosmetic Shop
                                </div>
                                <div className="text-[11px] text-slate-400 mt-1">
                                  {starPresets.length - ownedPresetsCount} more capes, wings & auras available for Star Coins
                                </div>
                              </div>
                            </button>
                          )}
                      </div>
                    )}
                  </div>
                  )}
                </>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Bundle Purchase Confirmation Modal */}
      {checkoutBundle && activeAccount && (
        <div
          onClick={() => !purchasingBundle && setCheckoutBundle(null)}
          className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-card rounded-2xl w-full max-w-md p-6 border border-amber-400/45 space-y-4 shadow-2xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div>
                <div className="text-[11px] font-bold uppercase tracking-wider text-amber-300">
                  Star Coins Store Checkout
                </div>
                <h2 className="font-display text-xl font-bold text-white mt-0.5">
                  {checkoutBundle.name}
                </h2>
                <div className="text-xs text-slate-400">{checkoutBundle.subtitle}</div>
              </div>
              <button
                disabled={purchasingBundle}
                onClick={() => setCheckoutBundle(null)}
                className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="surface-subtle rounded-xl p-3.5 space-y-2 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-400">Account</span>
                <span className="font-semibold text-white">{activeAccount.username}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">Star Coins Added</span>
                <span className="font-bold text-amber-300">
                  +{checkoutBundle.coinsAmount.toLocaleString()} Coins
                </span>
              </div>
              {checkoutBundle.cosmeticsIncluded.length > 0 && (
                <div className="flex justify-between gap-3">
                  <span className="text-slate-400 shrink-0">Cosmetics Included</span>
                  <span className="font-semibold text-sky-300 text-right">
                    {checkoutBundle.cosmeticsIncluded.length} Signature Items
                  </span>
                </div>
              )}
              <div className="flex justify-between pt-2 border-t border-slate-800">
                <span className="text-slate-300 font-semibold">Bundle Price</span>
                <span className="font-display text-base font-bold text-white">
                  {checkoutBundle.priceEur}
                </span>
              </div>
            </div>

            <p className="text-[11px] text-slate-400 leading-relaxed">
              Credits this bundle straight into{' '}
              <code className="text-slate-300">cosmetic_accounts.json</code> for your profile, or open
              the Star Client Web Store to complete checkout online.
            </p>

            <div className="flex items-center gap-2 pt-1">
              <button
                disabled={purchasingBundle}
                onClick={handleOpenWebStore}
                className="px-3.5 py-2.5 rounded-xl surface-subtle text-xs font-semibold text-sky-300 hover:border-sky-400/50 flex items-center gap-1.5 cursor-pointer"
              >
                <ExternalLink className="w-3.5 h-3.5" />
                Web Store
              </button>
              <button
                disabled={purchasingBundle}
                onClick={handlePurchaseBundle}
                className="flex-1 py-2.5 px-4 rounded-xl bg-amber-400 hover:bg-amber-300 disabled:opacity-50 text-slate-950 font-bold text-xs flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <CreditCard className="w-4 h-4" />
                {purchasingBundle
                  ? 'Completing Purchase...'
                  : `Complete Purchase (${checkoutBundle.priceEur})`}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
