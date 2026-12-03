import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Download, Search, Sparkles } from 'lucide-react';
import { apiFetch } from '../api';

interface ChangeEntry {
  tag: string;
  text: string;
}

interface ChangelogRelease {
  id: number;
  version: string;
  title: string;
  mc_version: string;
  summary: string;
  entries: ChangeEntry[];
  released_at: string;
}

const TAG_STYLE: Record<string, string> = {
  NEW: 'bg-emerald-500/20 text-emerald-300 border-emerald-400/40',
  PERF: 'bg-amber-500/20 text-amber-300 border-amber-400/40',
  IMPROVED: 'bg-sky-500/20 text-sky-300 border-sky-400/40',
  FIXED: 'bg-purple-500/20 text-purple-300 border-purple-400/40',
};

export const ChangelogPage: React.FC = () => {
  const [releases, setReleases] = useState<ChangelogRelease[]>([]);
  const [query, setQuery] = useState('');
  const [tagFilter, setTagFilter] = useState('ALL');

  useEffect(() => {
    apiFetch<{ changelogs: ChangelogRelease[] }>('/api/changelogs')
      .then((d) => setReleases(d.changelogs || []))
      .catch(() => {});
  }, []);

  const q = query.trim().toLowerCase();

  return (
    <div className="max-w-5xl mx-auto px-4 sm:px-6 py-10 space-y-8">
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-4">
        <div>
          <span className="text-xs font-mono uppercase tracking-widest text-sky-400">Release History</span>
          <h1 className="font-display text-3xl sm:text-4xl font-bold text-white mt-1">Star Client Changelog</h1>
          <p className="text-sm text-slate-400 mt-1">
            Every new module, performance pass, and bugfix across Star Client releases.
          </p>
        </div>
        <Link
          to="/download"
          className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-sky-500 hover:bg-sky-400 text-slate-950 text-sm font-bold transition self-start md:self-auto"
        >
          <Download className="w-4 h-4" />
          <span>Download Latest</span>
        </Link>
      </div>

      {/* Filter & Search Bar */}
      <div className="glass-card rounded-xl p-4 flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
        <div className="relative flex-1">
          <Search className="w-4 h-4 text-slate-500 absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search modules, optimizations, or versions..."
            className="w-full pl-10 pr-4 py-2 rounded-lg bg-slate-950/80 border border-slate-800 focus:border-sky-400/60 focus:outline-none text-sm text-white"
          />
        </div>
        <div className="flex flex-wrap gap-1.5">
          {['ALL', 'NEW', 'PERF', 'IMPROVED', 'FIXED'].map((tag) => (
            <button
              key={tag}
              onClick={() => setTagFilter(tag)}
              className={`px-3 py-1.5 rounded-lg text-xs font-mono font-semibold border transition ${
                tagFilter === tag
                  ? 'bg-sky-500/15 text-sky-300 border-sky-400/45'
                  : 'bg-slate-950/60 text-slate-400 border-slate-800 hover:text-white'
              }`}
            >
              {tag}
            </button>
          ))}
        </div>
      </div>

      {/* Vertical Timeline */}
      <div className="relative space-y-6 before:hidden sm:before:block before:absolute before:left-5 before:top-4 before:bottom-4 before:w-px before:bg-slate-800">
        {releases.map((rel, idx) => {
          const matchingEntries = (rel.entries || []).filter((e) => {
            if (tagFilter !== 'ALL' && e.tag.toUpperCase() !== tagFilter) return false;
            if (!q) return true;
            return (
              e.text.toLowerCase().includes(q) ||
              rel.version.toLowerCase().includes(q) ||
              rel.title.toLowerCase().includes(q)
            );
          });
          if (matchingEntries.length === 0) return null;

          return (
            <div key={rel.id} className="sm:pl-14 relative">
              <div
                className={`hidden sm:flex absolute left-2.5 top-6 w-5 h-5 rounded-full items-center justify-center border ${
                  idx === 0
                    ? 'bg-sky-500/25 border-sky-400 shadow-[0_0_14px_rgba(56,189,248,0.45)]'
                    : 'bg-slate-900 border-slate-700'
                }`}
              >
                <div className={`w-2 h-2 rounded-full ${idx === 0 ? 'bg-sky-300' : 'bg-slate-500'}`} />
              </div>

              <div className="glass-card rounded-xl p-6 sm:p-7">
                <div className="flex flex-wrap items-center gap-2.5 mb-2">
                  <span className="font-mono text-sm font-bold px-2.5 py-0.5 rounded bg-sky-500/15 text-sky-300 border border-sky-400/35">
                    {rel.version}
                  </span>
                  {idx === 0 && (
                    <span className="inline-flex items-center gap-1 font-mono text-[11px] font-bold px-2 py-0.5 rounded bg-emerald-500/15 text-emerald-300 border border-emerald-400/35">
                      <Sparkles className="w-3 h-3" /> LATEST
                    </span>
                  )}
                  <span className="font-mono text-xs px-2 py-0.5 rounded bg-slate-800 text-slate-300">
                    MC {rel.mc_version}
                  </span>
                  <span className="font-mono text-xs text-slate-500 ml-auto">{rel.released_at?.slice(0, 10)}</span>
                </div>

                <h2 className="font-display text-xl font-bold text-white">{rel.title}</h2>
                <p className="text-sm text-slate-400 mt-1">{rel.summary}</p>

                <ul className="mt-5 space-y-2.5">
                  {matchingEntries.map((entry, ei) => (
                    <li key={ei} className="flex items-start gap-3 text-sm text-slate-200 leading-relaxed">
                      <span
                        className={`font-mono text-[10px] font-bold px-2 py-0.5 rounded border mt-0.5 shrink-0 ${
                          TAG_STYLE[entry.tag.toUpperCase()] || 'bg-slate-800 text-slate-300 border-slate-700'
                        }`}
                      >
                        {entry.tag.toUpperCase()}
                      </span>
                      <span>{entry.text}</span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
