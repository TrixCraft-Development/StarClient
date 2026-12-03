import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Calendar, Pin, Tag } from 'lucide-react';
import { apiFetch } from '../api';
import { McAvatar } from '../components/CapePreview';

interface NewsPost {
  id: number;
  slug: string;
  title: string;
  summary: string;
  content_md: string;
  category: string;
  author_name: string;
  author_rank: string;
  pinned: number;
  published_at: string;
}

const RANK_COLORS: Record<string, string> = {
  OWNER: '#EF4444',
  ADMIN: '#F87171',
  DEVELOPER: '#38BDF8',
  MODERATOR: '#14B8A6',
  QA: '#FACC15',
  PARTNER: '#A855F7',
  PREMIUM: '#EC4899',
  USER: '#94A3B8',
};

function renderSimpleMarkdown(md: string) {
  return md.split('\n\n').map((block, idx) => {
    const trimmed = block.trim();
    if (trimmed.startsWith('### ')) {
      return (
        <h3 key={idx} className="text-xl font-bold text-white mt-6 mb-2">
          {trimmed.slice(4)}
        </h3>
      );
    }
    if (trimmed.startsWith('- ') || trimmed.startsWith('1. ')) {
      const lines = trimmed.split('\n');
      return (
        <ul key={idx} className="space-y-2 my-3 pl-5 list-disc text-slate-300">
          {lines.map((line, li) => {
            const clean = line.replace(/^(-|\d+\.)\s+/, '');
            return <li key={li} dangerouslySetInnerHTML={{ __html: formatInline(clean) }} />;
          })}
        </ul>
      );
    }
    return (
      <p
        key={idx}
        className="text-slate-300 leading-relaxed my-3"
        dangerouslySetInnerHTML={{ __html: formatInline(trimmed) }}
      />
    );
  });
}

function formatInline(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/\*\*(.+?)\*\*/g, '<strong class="text-white font-semibold">$1</strong>')
    .replace(/`(.+?)`/g, '<code class="px-1.5 py-0.5 rounded bg-slate-800 text-sky-300 text-xs font-mono">$1</code>');
}

export const NewsPage: React.FC = () => {
  const { slug } = useParams<{ slug?: string }>();
  const [posts, setPosts] = useState<NewsPost[]>([]);
  const [article, setArticle] = useState<NewsPost | null>(null);
  const [category, setCategory] = useState<string>('All');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    if (slug) {
      apiFetch<{ post: NewsPost }>(`/api/news/${encodeURIComponent(slug)}`)
        .then((d) => setArticle(d.post))
        .catch(() => setArticle(null))
        .finally(() => setLoading(false));
    } else {
      setArticle(null);
      apiFetch<{ posts: NewsPost[] }>('/api/news')
        .then((d) => setPosts(d.posts || []))
        .catch(() => setPosts([]))
        .finally(() => setLoading(false));
    }
  }, [slug]);

  if (slug) {
    if (loading) {
      return <div className="max-w-4xl mx-auto px-4 py-20 text-center text-slate-400">Loading article...</div>;
    }
    if (!article) {
      return (
        <div className="max-w-4xl mx-auto px-4 py-20 text-center space-y-4">
          <div className="text-2xl font-bold text-white">Article not found</div>
          <Link to="/news" className="text-sky-400 hover:underline text-sm">
            ← Back to News
          </Link>
        </div>
      );
    }

    const authorColor = RANK_COLORS[article.author_rank] || '#94A3B8';
    return (
      <article className="max-w-4xl mx-auto px-4 sm:px-6 py-12">
        <Link
          to="/news"
          className="inline-flex items-center gap-2 text-sm text-slate-400 hover:text-sky-300 mb-6 transition"
        >
          <ArrowLeft className="w-4 h-4" />
          <span>Back to all News</span>
        </Link>

        <div className="glass-card rounded-xl p-7 sm:p-10 max-w-3xl">
          <div className="flex flex-wrap items-center gap-3 text-xs mb-4">
            <span className="font-mono px-2.5 py-0.5 rounded bg-sky-500/15 text-sky-300 border border-sky-400/30 font-semibold">
              {article.category}
            </span>
            <span className="inline-flex items-center gap-1.5 font-mono text-slate-400">
              <Calendar className="w-3.5 h-3.5" />
              {article.published_at?.slice(0, 10)}
            </span>
          </div>

          <h1 className="font-display text-3xl sm:text-4xl font-bold text-white leading-tight">{article.title}</h1>
          <p className="mt-3 text-slate-400 text-base">{article.summary}</p>

          <div className="mt-6 pb-6 border-b border-slate-800 flex items-center gap-3">
            <McAvatar username={article.author_name} size={36} />
            <div>
              <div className="flex items-center gap-2">
                <span className="font-bold text-white text-sm">{article.author_name}</span>
                <span
                  className="text-[10px] font-bold px-2 py-0.5 rounded uppercase"
                  style={{
                    color: authorColor,
                    backgroundColor: `${authorColor}22`,
                    border: `1px solid ${authorColor}66`,
                  }}
                >
                  {article.author_rank}
                </span>
              </div>
              <div className="text-xs text-slate-500">Star Client Team</div>
            </div>
          </div>

          <div className="mt-6 text-[15px]">{renderSimpleMarkdown(article.content_md)}</div>
        </div>
      </article>
    );
  }

  const categories = ['All', ...Array.from(new Set(posts.map((p) => p.category)))];
  const filtered = category === 'All' ? posts : posts.filter((p) => p.category === category);
  const pinnedPost = filtered.find((p) => p.pinned);
  const restPosts = pinnedPost ? filtered.filter((p) => p.id !== pinnedPost.id) : filtered;

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 py-10 space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <span className="text-xs font-mono uppercase tracking-widest text-sky-400">Announcements</span>
          <h1 className="font-display text-3xl sm:text-4xl font-bold text-white mt-1">News &amp; Devblog</h1>
        </div>
        <div className="flex flex-wrap gap-2">
          {categories.map((cat) => (
            <button
              key={cat}
              onClick={() => setCategory(cat)}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold border transition ${
                category === cat
                  ? 'bg-sky-500/15 text-sky-300 border-sky-400/45'
                  : 'bg-slate-900/70 text-slate-400 border-slate-800 hover:text-white'
              }`}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      {loading && <div className="text-slate-400 py-10">Loading news...</div>}

      {pinnedPost && (
        <Link
          to={`/news/${pinnedPost.slug}`}
          className="block glass-card glass-card-gold-hover rounded-xl p-6 sm:p-8 border-amber-400/35"
        >
          <div className="flex flex-wrap items-center gap-2.5 text-xs mb-3">
            <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded bg-amber-500/15 text-amber-300 border border-amber-400/35 font-mono font-bold">
              <Pin className="w-3 h-3" /> FEATURED
            </span>
            <span className="font-mono px-2.5 py-0.5 rounded bg-sky-500/15 text-sky-300 border border-sky-400/30 font-semibold">
              {pinnedPost.category}
            </span>
            <span className="font-mono text-slate-400">{pinnedPost.published_at?.slice(0, 10)}</span>
          </div>
          <h2 className="font-display text-2xl sm:text-3xl font-bold text-white">{pinnedPost.title}</h2>
          <p className="mt-3 text-slate-300 max-w-3xl leading-relaxed">{pinnedPost.summary}</p>
          <div className="mt-5 flex items-center gap-2.5 text-xs text-slate-400">
            <McAvatar username={pinnedPost.author_name} size={24} />
            <span className="font-semibold text-white">{pinnedPost.author_name}</span>
            <span className="text-sky-400 font-semibold ml-auto">Read Full Post →</span>
          </div>
        </Link>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
        {restPosts.map((post) => (
          <Link
            key={post.id}
            to={`/news/${post.slug}`}
            className="glass-card glass-card-hover rounded-xl p-6 flex flex-col justify-between"
          >
            <div>
              <div className="flex items-center justify-between text-xs mb-3">
                <span className="inline-flex items-center gap-1 font-mono px-2 py-0.5 rounded bg-slate-800 text-sky-300 border border-slate-700 font-semibold">
                  <Tag className="w-3 h-3" /> {post.category}
                </span>
                <span className="font-mono text-slate-500">{post.published_at?.slice(0, 10)}</span>
              </div>
              <h3 className="font-display text-lg font-bold text-white leading-snug">{post.title}</h3>
              <p className="text-sm text-slate-400 mt-2.5 leading-relaxed">{post.summary}</p>
            </div>
            <div className="mt-5 pt-3 border-t border-slate-800/80 flex items-center justify-between text-xs">
              <span className="flex items-center gap-2 text-slate-300">
                <McAvatar username={post.author_name} size={20} />
                {post.author_name}
              </span>
              <span className="text-sky-400 font-semibold">Read →</span>
            </div>
          </Link>
        ))}
      </div>
    </div>
  );
};
