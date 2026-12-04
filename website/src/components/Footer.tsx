import React from 'react';
import { Link } from 'react-router-dom';

export const Footer: React.FC = () => {
  return (
    <footer className="border-t border-slate-800/70 bg-[#060A13] mt-20">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 grid grid-cols-1 md:grid-cols-4 gap-8">
        <div className="md:col-span-2 space-y-3">
          <div className="flex items-center gap-2.5">
            <img src="/assets/brand/logo.png" alt="Star Client" className="w-7 h-7 rounded-md" />
            <span className="font-display font-bold tracking-tight text-white text-base">STAR CLIENT</span>
          </div>
          <p className="text-sm text-slate-400 max-w-md leading-relaxed">
            Fabric modpack-ready PvP, survival, and performance client for Minecraft 26.2 &amp; Java 25. Built with
            129 configurable modules and per-account cosmetics synced in real time.
          </p>
          <p className="text-xs text-slate-500 pt-1">
            Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
          </p>
        </div>

        <div className="space-y-2.5 text-sm">
          <div className="font-display font-semibold text-white">Client</div>
          <ul className="space-y-2 text-slate-400">
            <li><Link to="/download" className="hover:text-sky-400 transition">Download JAR</Link></li>
            <li><Link to="/changelog" className="hover:text-sky-400 transition">Release Changelog</Link></li>
            <li><Link to="/news" className="hover:text-sky-400 transition">News &amp; Devblog</Link></li>
          </ul>
        </div>

        <div className="space-y-2.5 text-sm">
          <div className="font-display font-semibold text-white">Account &amp; Store</div>
          <ul className="space-y-2 text-slate-400">
            <li><Link to="/store" className="hover:text-amber-300 transition">Star Coins &amp; Ranks</Link></li>
            <li><Link to="/account" className="hover:text-sky-400 transition">Link Minecraft Account</Link></li>
            <li><Link to="/account" className="hover:text-sky-400 transition">Redeem Promo Code</Link></li>
          </ul>
        </div>
      </div>
    </footer>
  );
};
