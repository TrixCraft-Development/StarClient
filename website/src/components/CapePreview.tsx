import React, { useEffect, useRef, useState } from 'react';
import { CosmeticCatalogItem } from '../api';

export const RARITY_COLORS: Record<string, string> = {
  STARTER: '#34D399',
  COMMON: '#94A3B8',
  RARE: '#60A5FA',
  EPIC: '#A78BFA',
  LEGENDARY: '#FBBF24',
  MYTHIC: '#F472B6',
};

/**
 * Crops the exact front outer face (u=1..11, v=1..17 on a 64x32 cape sheet) onto a crisp
 * pixelated canvas — matching Minecraft's native cape geometry and CosmeticsScreen.java!
 */
export const CapeThumbnail: React.FC<{ item: CosmeticCatalogItem; size?: 'sm' | 'md' | 'lg' }> = ({
  item,
  size = 'md',
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [loaded, setLoaded] = useState(false);

  const dims =
    size === 'sm'
      ? { w: 28, h: 44, box: 'w-11 h-14' }
      : size === 'lg'
      ? { w: 50, h: 80, box: 'w-20 h-26' }
      : { w: 36, h: 58, box: 'w-14 h-18' };

  useEffect(() => {
    setLoaded(false);
    if (!item.capeTexture) return;
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      const canvas = canvasRef.current;
      if (!canvas) return;
      const ctx = canvas.getContext('2d');
      if (!ctx) return;
      ctx.imageSmoothingEnabled = false;
      ctx.clearRect(0, 0, canvas.width, canvas.height);

      // Standard cape sheet is 64x32 (or HD multiple, e.g. 128x64, 512x256, 1024x512)
      const scaleX = img.width / 64;
      const scaleY = img.height / 32;
      ctx.drawImage(
        img,
        1 * scaleX,
        1 * scaleY,
        10 * scaleX,
        16 * scaleY,
        0,
        0,
        canvas.width,
        canvas.height
      );
      setLoaded(true);
    };
    img.src = item.capeTexture;
  }, [item.capeTexture]);

  const rarityColor = RARITY_COLORS[item.rarity] || '#94A3B8';

  return (
    <div
      className={`${dims.box} rounded-xl bg-slate-950/90 border flex items-center justify-center relative overflow-hidden shrink-0`}
      style={{ borderColor: `${rarityColor}55` }}
    >
      {item.capeTexture ? (
        <>
          <canvas
            ref={canvasRef}
            width={dims.w}
            height={dims.h}
            className={`pixelated drop-shadow-[0_4px_10px_rgba(0,0,0,0.7)] transition-opacity ${
              loaded ? 'opacity-100' : 'opacity-0'
            }`}
          />
          {!loaded && <span className="text-xl">{item.icon}</span>}
        </>
      ) : (
        <div
          className="w-full h-full flex items-center justify-center relative"
          style={{ background: item.gradient || 'linear-gradient(135deg, #1e293b, #0f172a)' }}
        >
          <span className="text-2xl drop-shadow">{item.icon}</span>
          {item.isAnimated && (
            <div className="absolute inset-0 bg-gradient-to-tr from-white/0 via-white/20 to-white/0 animate-pulse" />
          )}
        </div>
      )}
    </div>
  );
};

export const McAvatar: React.FC<{ username: string; size?: number; className?: string }> = ({
  username,
  size = 32,
  className = '',
}) => {
  const [failed, setFailed] = useState(false);

  if (failed || !username) {
    return (
      <div
        style={{ width: size, height: size }}
        className={`rounded-lg bg-sky-500/20 border border-sky-400/40 flex items-center justify-center font-bold text-sky-300 text-xs shrink-0 ${className}`}
      >
        {(username || 'P').slice(0, 2).toUpperCase()}
      </div>
    );
  }

  return (
    <img
      src={`https://mc-heads.net/avatar/${encodeURIComponent(username)}/${size * 2}`}
      alt={username}
      width={size}
      height={size}
      onError={() => setFailed(true)}
      className={`rounded-lg pixelated bg-slate-800 shrink-0 ${className}`}
    />
  );
};
