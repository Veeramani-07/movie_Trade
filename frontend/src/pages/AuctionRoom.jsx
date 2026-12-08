import React, { useState, useEffect, useRef, useCallback, useMemo } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { auctionAPI } from '../services/api';
import { connectWebSocket, subscribeToAuction, disconnectWebSocket } from '../services/websocket';

const IMG = 'https://image.tmdb.org/t/p/w500';
const TYPES = {
  MOVIE: { icon: '🎬', label: 'MOVIE', badge: 'bg-red-600 text-white' },
  ACTOR: { icon: '🌟', label: 'ACTOR', badge: 'bg-yellow-500 text-black' },
  DIRECTOR: { icon: '🎥', label: 'DIRECTOR', badge: 'bg-blue-600 text-white' },
};
const cr = n => `₹${n} Cr`;

const Art = ({ path, type, className = '' }) => (
  path
    ? <img src={`${IMG}${path}`} alt="" className={`object-cover ${className}`} />
    : <div className={`bg-gray-800 flex items-center justify-center text-5xl ${className}`}>{(TYPES[type] || TYPES.MOVIE).icon}</div>
);

const AuctionRoom = () => {
  const { roomCode: rawCode } = useParams();
  const roomCode = (rawCode || '').toUpperCase();
  const navigate = useNavigate();

  const session = useMemo(() => {
    try { return JSON.parse(sessionStorage.getItem(`auction_${roomCode}`)); } catch { return null; }
  }, [roomCode]);

  const [room, setRoom] = useState(null);
  const [state, setState] = useState(null);
  const [remaining, setRemaining] = useState(0);
  const [error, setError] = useState('');
  const [fatal, setFatal] = useState('');
  const [busy, setBusy] = useState(false);
  const [wsLive, setWsLive] = useState(false);
  const [copied, setCopied] = useState(false);
  const deadlineRef = useRef(0);

  const applyState = useCallback((s) => {
    if (!s) return;
    setState(s);
    deadlineRef.current = Date.now() + (s.timeRemainingMs || 0);
    setRemaining(s.timeRemainingMs || 0);
  }, []);

  // no saved player for this room → go to join page
  useEffect(() => {
    if (!session) navigate(`/auction?code=${roomCode}`, { replace: true });
  }, [session, roomCode, navigate]);

  // first load
  useEffect(() => {
    if (!session) return;
    auctionAPI.get(roomCode).then(r => setRoom(r.data)).catch(() => setFatal('Auction room not found'));
    auctionAPI.getState(roomCode).then(r => applyState(r.data)).catch(() => {});
  }, [roomCode, session, applyState]);

  // live updates (WebSocket) + safety polling in case the socket drops
  useEffect(() => {
    if (!session) return;
    connectWebSocket(
      () => { setWsLive(true); subscribeToAuction(roomCode, applyState); },
      () => setWsLive(false)
    );
    const poll = setInterval(() => {
      auctionAPI.getState(roomCode).then(r => applyState(r.data)).catch(() => {});
    }, 3000);
    return () => { clearInterval(poll); disconnectWebSocket(); };
  }, [roomCode, session, applyState]);

  // countdown
  useEffect(() => {
    const t = setInterval(() => {
      setRemaining(Math.max(0, deadlineRef.current - Date.now()));
    }, 200);
    return () => clearInterval(t);
  }, []);

  useEffect(() => {
    if (!error) return;
    const t = setTimeout(() => setError(''), 3500);
    return () => clearTimeout(t);
  }, [error]);

  const phase = state?.phase || room?.status || 'WAITING';
  const players = state?.players || room?.players || [];
  const me = players.find(p => p.username === session?.username);
  const isHost = !!me?.isHost;
  const lot = state?.currentLot;
  const highest = state?.currentHighestBid || 0;
  const hasBid = !!state?.currentHighestBidder;
  const iAmHighest = hasBid && state.currentHighestBidder === session?.username;
  const minBid = lot ? (hasBid ? highest + 1 : lot.basePrice) : 0;
  const totalMs = (room?.bidDurationSeconds || 20) * 1000;
  const pct = Math.min(100, Math.round((remaining / totalMs) * 100));
  const secs = Math.ceil(remaining / 1000);

  const standings = useMemo(() => [...players].sort((a, b) =>
    (b.totalPower - a.totalPower) || (b.remainingBudget - a.remainingBudget)), [players]);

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

  const PlayerPanel = ({ showItems }) => (
    <div className="space-y-3">
      {players.map(p => (
        <div key={p.id} className={`card ${p.username === session.username ? 'border-red-600' : ''}`}>
          <div className="flex items-center justify-between">
            <div className="text-white font-semibold">
              {p.username}{p.username === session.username && <span className="text-blue-400 text-xs ml-1">(You)</span>}
              {p.isHost && <span className="text-yellow-400 text-xs ml-2">👑 Host</span>}
            </div>
            <div className="text-green-400 font-bold text-sm">{cr(p.remainingBudget)}</div>
          </div>
          {showItems && (
            <>
              <div className="text-gray-500 text-xs mt-1">{p.wonItems.length} items • power {p.totalPower}</div>
              {p.wonItems.length > 0 && (
                <div className="mt-2 space-y-1">
                  {p.wonItems.map((w, i) => (
                    <div key={i} className="flex justify-between text-xs text-gray-300">
                      <span>{(TYPES[w.type] || TYPES.MOVIE).icon} {w.name}</span>
                      <span className="text-gray-500">{w.power} • {cr(w.bidAmount)}</span>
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

  return (
    <div className="min-h-screen bg-black pt-20 pb-10 px-4">
      <div className="max-w-6xl mx-auto">
        {/* header */}
        <div className="flex items-center justify-between mb-5 flex-wrap gap-2">
          <div>
            <h1 className="text-2xl font-black text-white">🔨 {room?.roomName || 'Movie Auction'}</h1>
            <div className="flex items-center gap-3 mt-1 text-xs">
              <span className="text-gray-500">Code: <b className="text-white tracking-widest">{roomCode}</b></span>
              <span className={`px-2 py-1 rounded-full font-semibold ${wsLive ? 'bg-green-900/40 text-green-400' : 'bg-gray-800 text-gray-500'}`}>
                {wsLive ? '● Live' : '○ Connecting...'}
              </span>
            </div>
          </div>
          <button onClick={() => navigate('/auction')} className="text-gray-500 hover:text-red-400 text-sm">Leave</button>
        </div>

        {error && <div className="bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm mb-4">{error}</div>}

        {/* LOBBY */}
        {phase === 'WAITING' && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="space-y-4">
              <div className="card space-y-2">
                <h3 className="text-white font-semibold text-sm uppercase tracking-wider">Auction Settings</h3>
                {[['Language', room?.language?.toUpperCase()], ['Items', room?.totalMovies],
                  ['Purse each', room && cr(room.budgetPerPlayer)], ['Bid timer', room && `${room.bidDurationSeconds}s`],
                  ['Max players', room?.maxPlayers]].map(([l, v]) => (
                  <div key={l} className="flex justify-between text-sm"><span className="text-gray-500">{l}</span><span className="text-white">{v || '—'}</span></div>
                ))}
                <p className="text-gray-500 text-xs pt-2 border-t border-gray-800">Mix: about 50% movies, 30% actors, 20% directors.</p>
              </div>
              <button onClick={copyLink} className="btn-secondary w-full text-sm">{copied ? '✓ Link copied' : '📋 Copy invite link'}</button>
            </div>
            <div className="lg:col-span-2 space-y-4">
              <h2 className="text-white font-bold text-lg">Players ({players.length}/{room?.maxPlayers})</h2>
              <PlayerPanel showItems={false} />
              {isHost
                ? <button onClick={start} className="btn-gold w-full text-lg">🚀 Start Auction</button>
                : <p className="text-center text-gray-500 text-sm">Waiting for the host to start...</p>}
            </div>
          </div>
        )}

        {/* LIVE AUCTION */}
        {(phase === 'BIDDING' || phase === 'SOLD') && lot && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="lg:col-span-2 space-y-4">
              <div className="flex items-center justify-between text-sm text-gray-400">
                <span>Item {state.currentSlot} of {state.totalSlots}</span>
                <span>Your purse: <b className="text-green-400">{cr(me?.remainingBudget ?? 0)}</b></span>
              </div>

              <div className="card relative overflow-hidden">
                <div className="flex flex-col sm:flex-row gap-5">
                  <Art path={lot.imagePath} type={lot.type} className="w-full sm:w-52 h-72 rounded-lg shrink-0" />
                  <div className="flex-1 space-y-3">
                    <span className={`badge ${(TYPES[lot.type] || TYPES.MOVIE).badge}`}>{(TYPES[lot.type] || TYPES.MOVIE).icon} {lot.type}</span>
                    <h2 className="text-3xl font-black text-white leading-tight">{lot.name}</h2>
                    <p className="text-gray-400 text-sm">{lot.subtitle}</p>
                    <div className="flex gap-6 text-sm">
                      <div><div className="text-gray-500 text-xs">POWER</div><div className="text-white font-black text-xl">{lot.power}</div></div>
                      <div><div className="text-gray-500 text-xs">BASE PRICE</div><div className="text-white font-black text-xl">{cr(lot.basePrice)}</div></div>
                    </div>

                    <div className="bg-black/50 rounded-xl p-4">
                      <div className="text-gray-500 text-xs">CURRENT BID</div>
                      <div className="text-yellow-400 font-black text-4xl">{hasBid ? cr(highest) : '—'}</div>
                      <div className="text-gray-300 text-sm">{hasBid ? `by ${state.currentHighestBidder}` : 'No bids yet'}</div>
                    </div>

                    {phase === 'BIDDING' && (
                      <div>
                        <div className="flex justify-between text-xs mb-1">
                          <span className="text-gray-500">Time left</span>
                          <span className={secs <= 5 ? 'text-red-400 font-bold' : 'text-white'}>{secs}s</span>
                        </div>
                        <div className="h-2 bg-gray-800 rounded-full overflow-hidden">
                          <div className={`h-full transition-all duration-200 ${secs <= 5 ? 'bg-red-500' : 'bg-green-500'}`} style={{ width: `${pct}%` }} />
                        </div>
                      </div>
                    )}
                  </div>
                </div>

                {phase === 'SOLD' && state.lastResult && (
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
                <div>
                  {iAmHighest
                    ? <div className="text-center text-green-400 font-semibold py-3">🔥 You are the highest bidder</div>
                    : (
                      <div className="grid grid-cols-3 gap-3">
                        {[minBid, minBid + 5, minBid + 10].map(a => (
                          <button key={a} onClick={() => bid(a)}
                            disabled={busy || remaining <= 0 || a > (me?.remainingBudget ?? 0)}
                            className="btn-gold py-4 text-lg disabled:opacity-40 disabled:cursor-not-allowed">
                            Bid {cr(a)}
                          </button>
                        ))}
                      </div>
                    )}
                </div>
              )}
            </div>

            <div className="space-y-3">
              <h3 className="text-white font-bold">Teams</h3>
              <PlayerPanel showItems={true} />
            </div>
          </div>
        )}

        {/* RESULTS */}
        {phase === 'COMPLETED' && (
          <div className="space-y-6">
            {standings[0] && (
              <div className="text-center py-6 fade-in">
                <div className="text-6xl mb-2">🏆</div>
                <div className="text-gray-400 text-sm">Auction winner</div>
                <div className="text-4xl font-black text-yellow-400">{standings[0].username}</div>
                <div className="text-white mt-1">Squad power {standings[0].totalPower}</div>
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
                        <span>{(TYPES[w.type] || TYPES.MOVIE).icon} {w.name}</span>
                        <span className="text-gray-500">{w.power} • {cr(w.bidAmount)}</span>
                      </div>
                    ))}
                </div>
              ))}
            </div>
            <div className="flex gap-3 justify-center">
              <button className="btn-gold" onClick={() => navigate('/auction')}>🔨 New Auction</button>
              <button className="btn-secondary" onClick={() => navigate('/')}>Home</button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

export default AuctionRoom;
