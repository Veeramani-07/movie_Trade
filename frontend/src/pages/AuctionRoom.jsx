import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { auctionAPI } from '../services/api';
import { connectWebSocket, subscribeToAuction, subscribeToAuctionSocial, disconnectWebSocket } from '../services/websocket';

const IMG = 'https://image.tmdb.org/t/p/w500';
const TYPES = {
  MOVIE: { icon: '🎬', badge: 'bg-red-600 text-white' },
  ACTOR: { icon: '🌟', badge: 'bg-yellow-500 text-black' },
  DIRECTOR: { icon: '🎥', badge: 'bg-blue-600 text-white' },
  MUSIC: { icon: '🎵', badge: 'bg-purple-600 text-white' },
  CREW: { icon: '🎞️', badge: 'bg-teal-600 text-white' },
  PAIR: { icon: '💞', badge: 'bg-pink-600 text-white' },
};
const typeOf = (t) => TYPES[t] || TYPES.MOVIE;
const cr = n => `₹${n} Cr`;
const SHUFFLE_LABEL = {
  NORMAL: 'Normal Shuffle', SMART: 'Smart Shuffle', COMPLETELY_RANDOM: 'Completely Random', CLASSIC_BLIND: 'Classic Blind',
  REVERSE: 'Reverse Shuffle', DIFFICULTY: 'Difficulty Shuffle', ERA: 'Era Shuffle', BUDGET: 'Budget Shuffle',
  ACTOR: 'Actor Shuffle', DIRECTOR: 'Director Shuffle',
  RANDOM: 'Random', HIGH_TO_LOW: 'Best first', LOW_TO_HIGH: 'Best last', NEWEST_FIRST: 'Newest first',
  OLDEST_FIRST: 'Oldest first', MIXED_TIERS: 'Strong and weak mix',
};

const Art = ({ path, type, className = '' }) => (
  path
    ? <img src={`${IMG}${path}`} alt="" loading="lazy" className={`object-cover ${className}`} />
    : <div className={`bg-gray-800 flex items-center justify-center text-5xl ${className}`}>{typeOf(type).icon}</div>
);

// The clock lives in its own component, so the 4 updates per second do not redraw the whole page.
const Countdown = ({ snapshot, totalMs, paused }) => {
  const [ms, setMs] = useState(snapshot.ms);
  useEffect(() => {
    setMs(snapshot.ms);
    if (paused) return undefined;
    const t = setInterval(() => setMs(Math.max(0, snapshot.ms - (Date.now() - snapshot.at))), 250);
    return () => clearInterval(t);
  }, [snapshot, paused]);
  const secs = Math.ceil(ms / 1000);
  const pct = Math.min(100, Math.round((ms / Math.max(totalMs, 1)) * 100));
  return (
    <div>
      <div className="flex justify-between text-xs mb-1">
        <span className="text-gray-500">{paused ? 'Paused' : 'Time left'}</span>
        <span className={secs <= 5 && !paused ? 'text-red-400 font-bold' : 'text-white'}>{secs}s</span>
      </div>
      <div className="h-2 bg-gray-800 rounded-full overflow-hidden">
        <div className={`h-full transition-all duration-200 ${paused ? 'bg-yellow-500' : secs <= 5 ? 'bg-red-500' : 'bg-green-500'}`}
          style={{ width: `${pct}%` }} />
      </div>
    </div>
  );
};

const PlayerPanel = ({ players, me, showItems, quota, levelNo = 1, multi = false }) => (
  <div className="space-y-3">
    {players.map(p => (
      <div key={p.id} className={`card ${p.username === me ? 'border-red-600' : ''}`}>
        <div className="flex items-center justify-between">
          <div className="text-white font-semibold">
            {p.username}{p.username === me && <span className="text-blue-400 text-xs ml-1">(You)</span>}
            {p.isHost && <span className="text-yellow-400 text-xs ml-2">👑 Host</span>}
          </div>
          <div className="text-green-400 font-bold text-sm">{cr(p.remainingBudget)}</div>
        </div>
        {showItems && (
          <>
            <div className="text-gray-500 text-xs mt-1">
              {multi
                ? `Level ${levelNo}: ${p.wonItems.filter(w => (w.level || 1) === levelNo).length}${quota ? `/${quota}` : ''} • all levels: ${p.wonItems.length}`
                : `${p.wonItems.length}${quota ? `/${quota}` : ''} items`}
            </div>
            {p.wonItems.length > 0 && (
              <div className="mt-2 space-y-1">
                {p.wonItems.map((w, i) => (
                  <div key={i} className="flex justify-between text-xs text-gray-300">
                    <span>{multi && <span className="text-gray-600 mr-1">L{w.level || 1}</span>}{typeOf(w.type).icon} {w.name}</span>
                    <span className="text-gray-500">{cr(w.bidAmount)}</span>
                  </div>
                ))}
              </div>
            )}
          </>
        )}
      </div>
    ))}
  </div>
);

const REACTIONS = ['🔥', '😂', '👏', '😮', '😡', '😢', '❤️', '🔨'];
// optional: a free Giphy key (developers.giphy.com) turns on the GIF search. Without it, GIF links can still be pasted.
const GIPHY_KEY = process.env.REACT_APP_GIPHY_KEY || '';

// Reactions float up on every screen, and a small chat. It has its own state, so the auction page is not redrawn for every message.
const SocialDock = ({ roomCode, token, username, wsLive, socialRef }) => {
  const [open, setOpen] = useState(false);
  const [messages, setMessages] = useState([]);
  const [floating, setFloating] = useState([]);
  const [text, setText] = useState('');
  const [unread, setUnread] = useState(0);
  const [err, setErr] = useState('');
  const [gifOpen, setGifOpen] = useState(false);
  const [gifQuery, setGifQuery] = useState('');
  const [gifs, setGifs] = useState([]);
  const [gifLoading, setGifLoading] = useState(false);
  const [gifLink, setGifLink] = useState('');
  const seen = useRef(new Set());
  const openRef = useRef(false);
  const endRef = useRef(null);

  useEffect(() => {
    openRef.current = open;
    if (open) setUnread(0);
  }, [open]);

  const flash = useCallback((e, fallback) => {
    setErr(e?.response?.data?.error || fallback);
    setTimeout(() => setErr(''), 2000);
  }, []);

  const addChat = useCallback((m) => {
    if (seen.current.has(m.id)) return;
    seen.current.add(m.id);
    setMessages(ms => [...ms.slice(-99), m]);
    if (!openRef.current && m.username !== username) setUnread(u => u + 1);
  }, [username]);

  const addReaction = useCallback((m) => {
    if (seen.current.has(m.id)) return;
    seen.current.add(m.id);
    setFloating(f => [...f.slice(-29), { ...m, left: 8 + Math.random() * 80 }]);
    setTimeout(() => setFloating(f => f.filter(x => x.id !== m.id)), 2900);
  }, []);

  // messages that arrive over the WebSocket
  useEffect(() => {
    socialRef.current = (m) => {
      if (m.type === 'CHAT') addChat(m);
      else if (m.type === 'REACTION') addReaction(m);
    };
    return () => { socialRef.current = null; };
  }, [socialRef, addChat, addReaction]);

  // the last messages when the page opens, and every few seconds only while the WebSocket is down
  useEffect(() => {
    let alive = true;
    const load = () => auctionAPI.chatHistory(roomCode, token)
      .then(r => { if (alive) (r.data || []).forEach(addChat); }).catch(() => {});
    load();
    if (wsLive) return () => { alive = false; };
    const t = setInterval(load, 4000);
    return () => { alive = false; clearInterval(t); };
  }, [roomCode, token, wsLive, addChat]);

  useEffect(() => { endRef.current?.scrollIntoView({ block: 'end' }); }, [messages, open]);

  const react = (emoji) => {
    auctionAPI.react(roomCode, token, emoji).then(r => addReaction(r.data)).catch(e => flash(e, 'Could not send'));
  };

  const loadGifs = useCallback(async (q) => {
    if (!GIPHY_KEY) return;
    setGifLoading(true);
    try {
      const url = q.trim()
        ? `https://api.giphy.com/v1/gifs/search?api_key=${GIPHY_KEY}&q=${encodeURIComponent(q.trim())}&limit=18&rating=g&lang=en`
        : `https://api.giphy.com/v1/gifs/trending?api_key=${GIPHY_KEY}&limit=18&rating=g`;
      const res = await fetch(url);
      const json = await res.json();
      setGifs((json.data || []).map(g => ({ id: g.id, preview: g.images.fixed_height_small.url, url: g.images.fixed_height.url })));
    } catch (e) {
      setGifs([]);
    } finally {
      setGifLoading(false);
    }
  }, []);

  useEffect(() => {
    if (open && gifOpen && GIPHY_KEY && gifs.length === 0) loadGifs('');
  }, [open, gifOpen, gifs.length, loadGifs]);

  const sendGif = (url) => {
    auctionAPI.chat(roomCode, token, '', url)
      .then(r => { addChat(r.data); setGifOpen(false); setGifLink(''); })
      .catch(e => flash(e, 'Could not send the GIF'));
  };

  const send = () => {
    const t = text.trim();
    if (!t) return;
    auctionAPI.chat(roomCode, token, t).then(r => { addChat(r.data); setText(''); }).catch(e => flash(e, 'Could not send'));
  };

  return (
    <>
      <style>{'@keyframes auctionFloat{0%{transform:translateY(0) scale(.6);opacity:0}12%{opacity:1;transform:translateY(-20px) scale(1)}100%{transform:translateY(-280px) scale(1.15);opacity:0}}'}</style>
      <div className="pointer-events-none fixed inset-x-0 bottom-16 h-80 overflow-hidden z-40">
        {floating.map(f => (
          <div key={f.id} className="absolute flex flex-col items-center" style={{ left: `${f.left}%`, bottom: 0, animation: 'auctionFloat 2.8s ease-out forwards' }}>
            <span className="text-4xl">{f.emoji}</span>
            <span className="text-[10px] text-white bg-black/60 rounded px-1">{f.username}</span>
          </div>
        ))}
      </div>

      <div className="fixed bottom-0 inset-x-0 z-40 bg-black/95 border-t border-gray-800 px-3 py-2 flex items-center justify-center gap-1 flex-wrap">
        {REACTIONS.map(e => (
          <button key={e} type="button" onClick={() => react(e)} className="text-2xl hover:scale-125 transition-transform px-1" aria-label={`React ${e}`}>{e}</button>
        ))}
        <button type="button" onClick={() => setOpen(o => !o)} className="relative ml-2 btn-secondary text-sm py-1 px-3">
          💬 Chat
          {unread > 0 && <span className="absolute -top-2 -right-2 bg-red-600 text-white text-xs rounded-full px-1.5">{unread}</span>}
        </button>
        {err && <span className="text-red-400 text-xs ml-2">{err}</span>}
      </div>

      {open && (
        <div className="fixed bottom-16 right-3 left-3 sm:left-auto sm:w-80 z-50 bg-gray-900 border border-gray-700 rounded-xl shadow-xl flex flex-col" style={{ maxHeight: '60vh' }}>
          <div className="flex items-center justify-between px-3 py-2 border-b border-gray-800">
            <span className="text-white text-sm font-semibold">Room chat</span>
            <button type="button" onClick={() => setOpen(false)} className="text-gray-500 hover:text-white text-sm">✕</button>
          </div>
          <div className="flex-1 overflow-y-auto p-3 space-y-1 text-sm" style={{ minHeight: '8rem' }}>
            {messages.length === 0 && <p className="text-gray-600 text-xs">No messages yet. Say hello 👋</p>}
            {messages.map(m => (
              <div key={m.id} className="text-gray-300 break-words">
                <b className={m.username === username ? 'text-yellow-400' : 'text-blue-400'}>{m.username}</b> {m.text}
                {m.gif && <img src={m.gif} alt="GIF" loading="lazy" className="mt-1 rounded max-h-40" />}
              </div>
            ))}
            <div ref={endRef} />
          </div>
          {gifOpen && (
            <div className="border-t border-gray-800 p-2 space-y-2">
              {GIPHY_KEY && (
                <>
                  <div className="flex gap-2">
                    <input className="input-field flex-1 text-sm" value={gifQuery} placeholder="Search GIFs"
                      onChange={e => setGifQuery(e.target.value)} onKeyDown={e => e.key === 'Enter' && loadGifs(gifQuery)} />
                    <button type="button" onClick={() => loadGifs(gifQuery)} className="btn-secondary text-sm px-3">Go</button>
                  </div>
                  <div className="grid grid-cols-3 gap-1 overflow-y-auto" style={{ maxHeight: '9rem' }}>
                    {gifLoading && <p className="col-span-3 text-gray-500 text-xs">Loading...</p>}
                    {gifs.map(g => (
                      <button key={g.id} type="button" onClick={() => sendGif(g.url)} className="rounded overflow-hidden bg-black">
                        <img src={g.preview} alt="GIF" loading="lazy" className="w-full h-16 object-cover" />
                      </button>
                    ))}
                  </div>
                </>
              )}
              <div className="flex gap-2">
                <input className="input-field flex-1 text-sm" value={gifLink} placeholder="Or paste a Giphy / Tenor GIF link"
                  onChange={e => setGifLink(e.target.value)} onKeyDown={e => e.key === 'Enter' && gifLink.trim() && sendGif(gifLink.trim())} />
                <button type="button" onClick={() => gifLink.trim() && sendGif(gifLink.trim())} className="btn-primary text-sm px-3">GIF</button>
              </div>
            </div>
          )}
          <div className="flex gap-2 p-2 border-t border-gray-800">
            <button type="button" onClick={() => setGifOpen(g => !g)} className="btn-secondary text-sm px-2" aria-label="GIF">GIF</button>
            <input className="input-field flex-1 text-sm" value={text} maxLength={200} placeholder="Type a message"
              onChange={e => setText(e.target.value)} onKeyDown={e => e.key === 'Enter' && send()} />
            <button type="button" onClick={send} className="btn-primary text-sm px-3">Send</button>
          </div>
        </div>
      )}
    </>
  );
};

const saveFile = (text, filename, type) => {
  // Excel needs the BOM to show Tamil letters correctly, and the browser removes it while reading
  const body = type.startsWith('text/csv') && !text.startsWith('\uFEFF') ? `\uFEFF${text}` : text;
  const url = URL.createObjectURL(new Blob([body], { type }));
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
};

// Who bought what and for how much. No power points. Works at any time, also after the auction ended.
const DownloadMenu = ({ roomCode, token, onError }) => {
  const [open, setOpen] = useState(false);
  const [note, setNote] = useState('');

  const download = async (format) => {
    setOpen(false);
    try {
      const r = await auctionAPI.results(roomCode, token, format);
      saveFile(r.data, `auction-${roomCode}-results.${format === 'csv' ? 'csv' : 'txt'}`,
        format === 'csv' ? 'text/csv;charset=utf-8' : 'text/plain;charset=utf-8');
    } catch (e) { onError('Could not download the results'); }
  };

  const copy = async () => {
    setOpen(false);
    try {
      const r = await auctionAPI.results(roomCode, token, 'text');
      await navigator.clipboard.writeText(r.data);
      setNote('✓ Copied');
      setTimeout(() => setNote(''), 1500);
    } catch (e) { onError('Could not copy the results'); }
  };

  return (
    <div className="relative">
      <button type="button" onClick={() => setOpen(o => !o)} className="text-gray-400 hover:text-white text-sm">{note || '⬇ Results'}</button>
      {open && (
        <div className="absolute right-0 mt-2 w-60 bg-gray-900 border border-gray-700 rounded-lg shadow-xl z-50 text-sm overflow-hidden">
          <button type="button" onClick={() => download('csv')} className="block w-full text-left px-3 py-2 text-gray-200 hover:bg-gray-800">⬇ Download for Excel (CSV)</button>
          <button type="button" onClick={() => download('text')} className="block w-full text-left px-3 py-2 text-gray-200 hover:bg-gray-800">⬇ Download as text</button>
          <button type="button" onClick={copy} className="block w-full text-left px-3 py-2 text-gray-200 hover:bg-gray-800">📋 Copy to share (WhatsApp)</button>
          <p className="px-3 py-2 text-gray-600 text-xs border-t border-gray-800">Items, prices and purse left. No points.</p>
        </div>
      )}
    </div>
  );
};

const AuctionRoom = () => {
  const { roomCode: rawCode } = useParams();
  const roomCode = (rawCode || '').toUpperCase();
  const navigate = useNavigate();

  const session = useMemo(() => {
    const k = `auction_${roomCode}`;
    try {
      let raw = sessionStorage.getItem(k);
      if (!raw) {   // the tab was closed: the player is still remembered on this device
        raw = localStorage.getItem(k);
        if (raw) sessionStorage.setItem(k, raw);
      }
      return raw ? JSON.parse(raw) : null;
    } catch { return null; }
  }, [roomCode]);

  const [room, setRoom] = useState(null);
  const [state, setState] = useState(null);
  const [clock, setClock] = useState({ ms: 0, at: Date.now() });
  const [error, setError] = useState('');
  const [fatal, setFatal] = useState('');
  const [busy, setBusy] = useState(false);
  const [wsLive, setWsLive] = useState(false);
  const [copied, setCopied] = useState(false);
  const [showKey, setShowKey] = useState(false);
  const socialRef = useRef(null);
  const [keyCopied, setKeyCopied] = useState(false);

  const applyState = useCallback((s) => {
    if (!s) return;
    setState(s);
    setClock({ ms: s.timeRemainingMs || 0, at: Date.now() });
  }, []);

  useEffect(() => {
    if (!session) navigate(`/auction?code=${roomCode}`, { replace: true });
  }, [session, roomCode, navigate]);

  useEffect(() => {
    if (!session) return;
    auctionAPI.get(roomCode).then(r => setRoom(r.data)).catch(() => setFatal('Auction room not found'));
    auctionAPI.getState(roomCode).then(r => applyState(r.data)).catch(() => {});
  }, [roomCode, session, applyState]);

  // live updates over WebSocket. Polling is only a slow safety net while the socket is live.
  useEffect(() => {
    if (!session) return undefined;
    connectWebSocket(
      () => {
        setWsLive(true);
        subscribeToAuction(roomCode, applyState);
        subscribeToAuctionSocial(roomCode, m => { if (socialRef.current) socialRef.current(m); });
      },
      () => setWsLive(false)
    );
    return () => disconnectWebSocket();
  }, [roomCode, session, applyState]);

  useEffect(() => {
    if (!session) return undefined;
    const poll = setInterval(() => {
      auctionAPI.getState(roomCode).then(r => applyState(r.data)).catch(() => {});
    }, wsLive ? 10000 : 3000);
    return () => clearInterval(poll);
  }, [roomCode, session, applyState, wsLive]);

  useEffect(() => {
    if (!error) return undefined;
    const t = setTimeout(() => setError(''), 3500);
    return () => clearTimeout(t);
  }, [error]);

  const phase = state?.phase || room?.status || 'WAITING';
  const paused = !!state?.paused;
  const players = useMemo(() => state?.players || room?.players || [], [state, room]);
  const me = players.find(p => p.username === session?.username);
  const isHost = !!me?.isHost;
  const lot = state?.currentLot;
  const highest = state?.currentHighestBid || 0;
  const hasBid = !!state?.currentHighestBidder;
  const iAmHighest = hasBid && state.currentHighestBidder === session?.username;
  const bidStep = room?.bidStep || 1;
  const minBid = lot ? (hasBid ? highest + bidStep : lot.basePrice) : 0;
  const quota = state?.quota || 0;
  const levelNo = state?.levelNumber || 1;
  const levelCount = state?.levelCount || room?.levels?.length || 1;
  const multi = levelCount > 1;
  const won = (me?.wonItems || []).filter(w => (w.level || 1) === levelNo).length;   // items bought in this level
  const full = quota > 0 && won >= quota;
  // keep enough purse to still buy the rest of your items
  const maxBid = (me?.remainingBudget ?? 0) - Math.max(0, quota - won - 1) * (state?.maxBase || 0) - (state?.futureReserve || 0);
  const totalMs = Math.max((room?.bidDurationSeconds || 20) * 1000, clock.ms);

  const standings = useMemo(() => [...players].sort((a, b) =>
    (b.totalPower - a.totalPower) || (b.remainingBudget - a.remainingBudget)), [players]);

  // how every player did in each level (power is revealed only when the auction is over)
  const levelResults = useMemo(() => {
    const out = [];
    for (let lv = 1; lv <= levelCount; lv += 1) {
      const rows = players.map(p => {
        const items = p.wonItems.filter(w => (w.level || 1) === lv);
        return { username: p.username, items, power: items.reduce((sum, w) => sum + (w.power || 0), 0) };
      }).sort((a, b) => b.power - a.power);
      out.push({ level: lv, label: room?.levels?.[lv - 1]?.categoryLabel || `Level ${lv}`, rows });
    }
    return out;
  }, [players, levelCount, room]);

  const start = async () => {
    setError('');
    try { const r = await auctionAPI.start(roomCode, session.token); applyState(r.data); }
    catch (e) { setError(e.response?.data?.error || 'Could not start the auction'); }
  };

  const bid = async (amount) => {
    if (busy) return;
    setBusy(true); setError('');
    try { const r = await auctionAPI.bid(roomCode, session.token, amount); applyState(r.data); }
    catch (e) { setError(e.response?.data?.error || 'Bid failed'); }
    finally { setBusy(false); }
  };

  const togglePause = async () => {
    setError('');
    try { const r = await auctionAPI.pause(roomCode, session.token); applyState(r.data); }
    catch (e) { setError(e.response?.data?.error || 'Could not pause'); }
  };

  const nextLevel = async () => {
    setError('');
    try { const r = await auctionAPI.nextLevel(roomCode, session.token); applyState(r.data); }
    catch (e) { setError(e.response?.data?.error || 'Could not start the next level'); }
  };

  const copyKey = () => {
    navigator.clipboard?.writeText(session.key || '').then(() => { setKeyCopied(true); setTimeout(() => setKeyCopied(false), 1500); });
  };

  const copyLink = () => {
    const link = `${window.location.origin}/auction?code=${roomCode}`;
    navigator.clipboard?.writeText(link).then(() => { setCopied(true); setTimeout(() => setCopied(false), 1500); });
  };

  if (!session) return null;
  if (fatal) return (
    <div className="min-h-screen bg-black pt-20 flex items-center justify-center text-center">
      <div><div className="text-5xl mb-3">⚠️</div><p className="text-red-400 mb-4">{fatal}</p>
        <button className="btn-primary" onClick={() => navigate('/auction')}>Back</button></div>
    </div>
  );

  const yearsText = (l) => ((l.yearFrom || l.yearTo) ? `${l.yearFrom || 'Any'} to ${l.yearTo || 'now'}` : 'Any year');
  const langText = (code) => (code === 'all' ? 'Mixed (Indian + Hollywood)' : code === 'indian' ? 'Indian movies' : code === 'en' ? 'Hollywood' : (code || '').toUpperCase());

  return (
    <div className="min-h-screen bg-black pt-20 pb-28 px-4">
      <div className="max-w-6xl mx-auto">
        <div className="flex items-center justify-between mb-5 flex-wrap gap-2">
          <div>
            <h1 className="text-2xl font-black text-white">🔨 {room?.roomName || 'Movie Auction'}</h1>
            <div className="flex items-center gap-3 mt-1 text-xs flex-wrap">
              <span className="text-gray-500">Code: <b className="text-white tracking-widest">{roomCode}</b></span>
              {multi && phase !== 'WAITING' && state?.levelLabel
                ? <span className="bg-gray-800 text-yellow-400 px-2 py-1 rounded-full font-semibold">Level {levelNo}/{levelCount}: {state.levelLabel}</span>
                : (room?.categoryLabel && <span className="bg-gray-800 text-yellow-400 px-2 py-1 rounded-full font-semibold">{multi ? `${levelCount} levels` : room.categoryLabel}</span>)}
              <span className={`px-2 py-1 rounded-full font-semibold ${wsLive ? 'bg-green-900/40 text-green-400' : 'bg-gray-800 text-gray-500'}`}>
                {wsLive ? '● Live' : '○ Connecting...'}
              </span>
            </div>
          </div>
          <div className="flex items-center gap-3">
            {isHost && (phase === 'BIDDING' || phase === 'SOLD') && (
              <button onClick={togglePause} className={paused ? 'btn-gold py-2 px-4 text-sm' : 'btn-secondary py-2 px-4 text-sm'}>
                {paused ? '▶ Resume' : '⏸ Pause'}
              </button>
            )}
            {phase !== 'WAITING' && <DownloadMenu roomCode={roomCode} token={session.token} onError={setError} />}
            {session.key && phase !== 'WAITING' && (
              <button onClick={() => setShowKey(k => !k)} className="text-gray-400 hover:text-yellow-400 text-sm">🔑 Key</button>
            )}
            <button onClick={() => navigate('/auction')} className="text-gray-500 hover:text-red-400 text-sm">Leave</button>
          </div>
        </div>

        {session.key && (showKey || phase === 'WAITING') && (
          <div className="bg-yellow-900/20 border border-yellow-700 text-yellow-300 p-3 rounded-lg text-sm mb-4 flex items-center justify-between gap-3 flex-wrap">
            <span>
              🔑 Your secret key: <b className="tracking-widest text-lg">{session.key}</b>
              <span className="block text-yellow-500/80 text-xs mt-1">Save it. If you leave or lose this page, open Join Auction, choose "rejoin" and enter the room code, your name and this key.</span>
            </span>
            <button onClick={copyKey} className="btn-secondary text-xs py-1 px-3">{keyCopied ? '✓ Copied' : 'Copy key'}</button>
          </div>
        )}

        {error && <div className="bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm mb-4">{error}</div>}
        {state?.notice && phase !== 'WAITING' && (
          <div className="bg-yellow-900/20 border border-yellow-700 text-yellow-400 p-3 rounded-lg text-xs mb-4">{state.notice}</div>
        )}

        {phase === 'WAITING' && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="space-y-4">
              <div className="card space-y-2">
                <h3 className="text-white font-semibold text-sm uppercase tracking-wider">Levels ({room?.levels?.length || 1})</h3>
                {(room?.levels || []).map(l => (
                  <div key={l.number} className="border-t border-gray-800 pt-2 first:border-0 first:pt-0">
                    <div className="text-white text-sm font-semibold">Level {l.number}: {l.categoryLabel}</div>
                    <div className="text-gray-500 text-xs">
                      {langText(l.language)} • {l.itemsPerPlayer} each • {yearsText(l)} • {SHUFFLE_LABEL[l.shuffleMode] || l.shuffleMode}
                    </div>
                  </div>
                ))}
              </div>
              <div className="card space-y-2">
                <h3 className="text-white font-semibold text-sm uppercase tracking-wider">Auction Settings</h3>
                {[['Items each player buys', room?.itemsPerPlayer],
                  ['Purse each', room && cr(room.budgetPerPlayer)], ['Starting price', room && (room.startPrice ? cr(room.startPrice) : 'By item type')],
                  ['Smallest raise', room && cr(room.bidStep || 1)],
                  ['Bid timer', room && `${room.bidDurationSeconds}s (+${room.extendSeconds ?? 5}s per bid, never above ${room.bidDurationSeconds}s)`],
                  ['Max players', room?.maxPlayers]].map(([l, v]) => (
                  <div key={l} className="flex justify-between text-sm gap-3"><span className="text-gray-500">{l}</span><span className="text-white text-right">{v || '—'}</span></div>
                ))}
                {room?.categoryNote && !multi && <p className="text-gray-500 text-xs pt-2 border-t border-gray-800">{room.categoryNote}</p>}
              </div>
              <button onClick={copyLink} className="btn-secondary w-full text-sm">{copied ? '✓ Link copied' : '📋 Copy invite link'}</button>
            </div>
            <div className="lg:col-span-2 space-y-4">
              <h2 className="text-white font-bold text-lg">Players ({players.length}/{room?.maxPlayers})</h2>
              <PlayerPanel players={players} me={session.username} showItems={false} />
              {isHost
                ? <button onClick={start} className="btn-gold w-full text-lg">🚀 Start Auction</button>
                : <p className="text-center text-gray-500 text-sm">Waiting for the host to start...</p>}
            </div>
          </div>
        )}

        {(phase === 'BIDDING' || phase === 'SOLD') && lot && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="lg:col-span-2 space-y-4">
              <div className="flex items-center justify-between text-sm text-gray-400">
                <span>Sold {state.soldCount || 0} of {state.totalToSell} • each player buys {quota}</span>
                <span>Your purse: <b className="text-green-400">{cr(me?.remainingBudget ?? 0)}</b></span>
              </div>

              <div className="card relative overflow-hidden">
                <div className="flex flex-col sm:flex-row gap-5">
                  <Art path={lot.imagePath} type={lot.type} className="w-full sm:w-52 h-72 rounded-lg shrink-0" />
                  <div className="flex-1 space-y-3">
                    <div className="flex gap-2 flex-wrap">
                      <span className={`badge ${typeOf(lot.type).badge}`}>{typeOf(lot.type).icon} {lot.type}</span>
                      {lot.round > 1 && <span className="badge bg-orange-600 text-white">🔁 Again (unsold)</span>}
                    </div>
                    <h2 className="text-3xl font-black text-white leading-tight">{lot.name}</h2>
                    <p className="text-gray-400 text-sm">{lot.subtitle}</p>
                    <div className="flex gap-6 text-sm">
                     
                      <div><div className="text-gray-500 text-xs">BASE PRICE</div><div className="text-white font-black text-xl">{cr(lot.basePrice)}</div></div>
                    </div>
                    <div className="bg-black/50 rounded-xl p-4">
                      <div className="text-gray-500 text-xs">CURRENT BID</div>
                      <div className="text-yellow-400 font-black text-4xl">{hasBid ? cr(highest) : '—'}</div>
                      <div className="text-gray-300 text-sm">{hasBid ? `by ${state.currentHighestBidder}` : 'No bids yet'}</div>
                    </div>
                    {phase === 'BIDDING' && <Countdown snapshot={clock} totalMs={totalMs} paused={paused} />}
                  </div>
                </div>

                {paused && (
                  <div className="absolute inset-0 bg-black/80 flex items-center justify-center text-center p-4 fade-in">
                    <div><div className="text-5xl mb-2">⏸</div><div className="text-3xl font-black text-yellow-400">PAUSED</div>
                      <div className="text-gray-400 text-sm mt-1">{isHost ? 'Press Resume to continue' : 'The host paused the auction'}</div></div>
                  </div>
                )}

                {!paused && phase === 'SOLD' && state.lastResult && (
                  <div className="absolute inset-0 bg-black/80 flex items-center justify-center text-center p-4 fade-in">
                    {state.lastResult.winner === 'UNSOLD'
                      ? <div><div className="text-5xl mb-2">❌</div><div className="text-3xl font-black text-gray-300">UNSOLD</div></div>
                      : <div><div className="text-5xl mb-2">🔨</div><div className="text-4xl font-black text-yellow-400">SOLD!</div>
                          <div className="text-white text-xl mt-2">to <b>{state.lastResult.winner}</b></div>
                          <div className="text-green-400 text-2xl font-bold">{cr(state.lastResult.amount)}</div></div>}
                  </div>
                )}
              </div>

              {phase === 'BIDDING' && (
                full
                  ? <div className="text-center text-blue-400 font-semibold py-3">✅ You bought all {quota} items. Watch the others bid.</div>
                  : iAmHighest
                  ? <div className="text-center text-green-400 font-semibold py-3">🔥 You are the highest bidder</div>
                  : (
                    <div className="grid grid-cols-3 gap-3">
                      {[minBid, minBid + bidStep, minBid + bidStep * 2].map(a => (
                        <button key={a} onClick={() => bid(a)}
                          disabled={busy || paused || a > maxBid}
                          className="btn-gold py-4 text-lg disabled:opacity-40 disabled:cursor-not-allowed">
                          Bid {cr(a)}
                        </button>
                      ))}
                    </div>
                  )
              )}
            </div>

            <div className="space-y-3">
              <h3 className="text-white font-bold">Teams</h3>
              <PlayerPanel players={players} me={session.username} showItems={true} quota={quota} levelNo={levelNo} multi={multi} />
            </div>
          </div>
        )}

        {phase === 'LEVEL_BREAK' && (
          <div className="space-y-6">
            <div className="text-center py-4 fade-in">
              <div className="text-5xl mb-2">✅</div>
              <div className="text-white text-2xl font-black">Level {levelNo} complete</div>
              {state?.nextLevelLabel && (
                <div className="text-gray-400 mt-1">Next: Level {levelNo + 1} • <b className="text-yellow-400">{state.nextLevelLabel}</b></div>
              )}
              <div className="max-w-xs mx-auto mt-4"><Countdown snapshot={clock} totalMs={60000} paused={false} /></div>
              {isHost
                ? <button onClick={nextLevel} className="btn-gold mt-4">▶ Start Level {levelNo + 1} now</button>
                : <p className="text-gray-500 text-sm mt-3">The next level starts when the host is ready, or when the timer ends.</p>}
            </div>
            <h3 className="text-white font-bold">Bought in Level {levelNo}</h3>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {players.map(p => {
                const mine = p.wonItems.filter(w => (w.level || 1) === levelNo);
                return (
                  <div key={p.id} className={`card ${p.username === session.username ? 'border-red-600' : ''}`}>
                    <div className="flex items-center justify-between mb-2">
                      <div className="text-white font-semibold">{p.username}{p.username === session.username && <span className="text-blue-400 text-xs ml-1">(You)</span>}</div>
                      <div className="text-green-400 font-bold text-sm">{cr(p.remainingBudget)}</div>
                    </div>
                    {mine.length === 0
                      ? <div className="text-gray-600 text-sm">Nothing bought in this level</div>
                      : mine.map((w, j) => (
                        <div key={j} className="flex justify-between text-sm text-gray-300 py-1 border-t border-gray-800">
                          <span>{typeOf(w.type).icon} {w.name}</span>
                          <span className="text-gray-500">{cr(w.bidAmount)}</span>
                        </div>
                      ))}
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {phase === 'COMPLETED' && (
          <div className="space-y-6">
            {standings[0] && (
              <div className="text-center py-6 fade-in">
                <div className="text-6xl mb-2">🏆</div>
                <div className="text-gray-400 text-sm">Auction winner</div>
                <div className="text-4xl font-black text-yellow-400">{standings[0].username}</div>
                <div className="text-white mt-1">Squad power {standings[0].totalPower}</div>
                <div className="text-gray-500 text-xs mt-1">Power comes from movie reviews: ratings weighted by how many people reviewed each one.</div>
              </div>
            )}
            {multi && (
              <div>
                <h3 className="text-white font-bold mb-3">Level by level</h3>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  {levelResults.map(lr => (
                    <div key={lr.level} className="card">
                      <div className="text-white font-semibold text-sm mb-2">Level {lr.level}: {lr.label}</div>
                      {lr.rows.map((r, k) => (
                        <div key={r.username} className="flex justify-between text-sm py-1 border-t border-gray-800 first:border-0">
                          <span className={k === 0 && r.power > 0 ? 'text-yellow-400 font-semibold' : 'text-gray-300'}>
                            {k === 0 && r.power > 0 ? '🏆 ' : ''}{r.username}
                          </span>
                          <span className="text-gray-400">{r.power}</span>
                        </div>
                      ))}
                    </div>
                  ))}
                </div>
              </div>
            )}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {standings.map((p, i) => (
                <div key={p.id} className={`card ${i === 0 ? 'border-yellow-500' : ''}`}>
                  <div className="flex items-center justify-between mb-2">
                    <div className="text-white font-bold">#{i + 1} {p.username}{p.username === session.username && <span className="text-blue-400 text-xs ml-1">(You)</span>}</div>
                    <div className="text-yellow-400 font-black">{p.totalPower}</div>
                  </div>
                  <div className="text-gray-500 text-xs mb-2">Purse left {cr(p.remainingBudget)}</div>
                  {p.wonItems.length === 0
                    ? <div className="text-gray-600 text-sm">No items won</div>
                    : p.wonItems.map((w, j) => (
                      <div key={j} className="flex justify-between text-sm text-gray-300 py-1 border-t border-gray-800">
                        <span>{multi && <span className="text-gray-600 mr-1">L{w.level || 1}</span>}{typeOf(w.type).icon} {w.name}</span>
                        <span className="text-gray-500">{w.power} • {cr(w.bidAmount)}</span>
                      </div>
                    ))}
                </div>
              ))}
            </div>
            <div className="flex gap-3 justify-center">
              <DownloadMenu roomCode={roomCode} token={session.token} onError={setError} />
              <button className="btn-gold" onClick={() => navigate('/auction')}>🔨 New Auction</button>
              <button className="btn-secondary" onClick={() => navigate('/')}>Home</button>
            </div>
          </div>
        )}
      </div>
      <SocialDock roomCode={roomCode} token={session.token} username={session.username} wsLive={wsLive} socialRef={socialRef} />
    </div>
  );
};

export default AuctionRoom;
