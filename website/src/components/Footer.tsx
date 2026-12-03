import React from 'react';
import { Link } from 'react-router-dom';

export const Footer: React.FC = () => {
  return (
    <footer className="border-t border-slate-800/80 bg-[#060911] mt-20">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 grid grid-cols-1 md:grid-cols-4 gap-8">
        <div className="md:col-span-2 space-y-3">
          <div className="flex items-center gap-3">
            <img src="/assets/brand/logo.png" alt="Star Client" className="w-8 h-8 rounded-lg" />
            <span className="font-extrabold tracking-tight text-white text-lg">STAR CLIENT</span>
          </div>
          <p className="text-sm text-slate-400 max-w-md leading-relaxed">
            Built on Fabric for Minecraft 26.2 &amp; Java 25 by TrixCraft Development. Featuring 129 customizable
            modules, zero-GC rendering optimizations, and 105+ unlockable cosmetics.
          </p>
          <p className="text-xs text-slate-500 pt-2">
            Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
          </p>
        </div>

        <div className="space-y-2.5 text-sm">
          <div className="font-semibold text-white">Client</div>
          <ul className="space-y-2 text-slate-400">
            <li><Link to="/download" className="hover:text-sky-400 transition">Download Client</Link></li>
            <li><Link to="/changelog" className="hover:text-sky-400 transition">Release Changelog</Link></li>
            <li><Link to="/news" className="hover:text-sky-400 transition">News &amp; Updates</Link></li>
          </ul>
        </div>

        <div className="space-y-2.5 text-sm">
          <div className="font-semibold text-white">Account &amp; Store</div>
          <ul className="space-y-2 text-slate-400">
            <li><Link to="/store" className="hover:text-amber-300 transition">Star Coins &amp; Ranks Store</Link></li>
            <li><Link to="/account" className="hover:text-sky-400 transition">Link Minecraft Account</Link></li>
            <li><Link to="/account" className="hover:text-sky-400 transition">Redeem Gift Code</Link></li>
          </ul>
        </div>
      </div>
    </footer>
  );
};
