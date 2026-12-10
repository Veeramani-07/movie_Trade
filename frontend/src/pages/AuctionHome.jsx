import React, { useState, useEffect, useMemo } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { auctionAPI } from '../services/api';

const LANGS = [['all', 'Mixed (all languages)'], ['ta', 'Tamil'], ['te', 'Telugu'], ['ml', 'Malayalam'], ['kn', 'Kannada'], ['hi', 'Hindi']];
const NOW_YEAR = new Date().getFullYear();
const YEAR_LIST = Array.from({ length: NOW_YEAR - 1950 + 1 }, (_, i) => String(NOW_YEAR - i));
const YEAR_FROM = [['', 'Any year'], ...YEAR_LIST.map(y => [y, y])];
const YEAR_TO = [['', 'Up to now'], ...YEAR_LIST.map(y => [y, y])];
const SHUFFLES = [
  ['RANDOM', 'Random'],
  ['HIGH_TO_LOW', 'Best first'],
  ['LOW_TO_HIGH', 'Best last (build up)'],
  ['NEWEST_FIRST', 'Newest first'],
  ['OLDEST_FIRST', 'Oldest first'],
  ['MIXED_TIERS', 'Mix of strong and weak'],
];

const saveSession = (code, token, username) =>
  sessionStorage.setItem(`auction_${code}`, JSON.stringify({ token, username }));

const Opts = ({ options }) => options.map(o => <option key={o[0]} value={o[0]}>{o[1]}</option>);

const AuctionHome = () => {
  const navigate = useNavigate();
  const [params] = useSearchParams();

  const [cUser, setCUser] = useState('');
  const [roomName, setRoomName] = useState('');
  const [language, setLanguage] = useState('ta');
  const [perPlayer, setPerPlayer] = useState(5);
  const [budget, setBudget] = useState('100');
  const [startPrice, setStartPrice] = useState('5');
  const [seconds, setSeconds] = useState('15');
  const [extend, setExtend] = useState('5');
  const [step, setStep] = useState('1');
  const [maxPlayers, setMaxPlayers] = useState(8);
  const [groups, setGroups] = useState([]);
  const [group, setGroup] = useState('Classic');
  const [categoryId, setCategoryId] = useState('MIXED');
  const [yearFrom, setYearFrom] = useState('');
  const [yearTo, setYearTo] = useState('');
  const [shuffleMode, setShuffleMode] = useState('RANDOM');

  const [jUser, setJUser] = useState('');
  const [code, setCode] = useState((params.get('code') || '').toUpperCase());

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    auctionAPI.categories().then(r => setGroups(r.data || [])).catch(() => {});
  }, []);

  const items = useMemo(() => (groups.find(g => g.group === group)?.items) || [], [groups, group]);
  const selected = useMemo(() => items.find(i => i.id === categoryId), [items, categoryId]);

  const changeGroup = (g) => {
    setGroup(g);
    const first = groups.find(x => x.group === g)?.items?.[0];
    if (first) setCategoryId(first.id);
  };

  const create = async () => {
    if (!cUser.trim()) { setError('Enter your name to create an auction'); return; }
    setLoading(true); setError('');
    try {
      const r = await auctionAPI.create({
        username: cUser.trim(), roomName: roomName.trim() || 'Movie Auction', language,
        itemsPerPlayer: perPlayer, budgetPerPlayer: Number(budget), startPrice: Number(startPrice), bidDurationSeconds: Number(seconds),
        extendSeconds: Number(extend), bidStep: Number(step), maxPlayers,
        categoryId, shuffleMode,
        yearFrom: yearFrom ? Number(yearFrom) : null,
        yearTo: yearTo ? Number(yearTo) : null,
      });
      saveSession(r.data.roomCode, r.data.playerToken, cUser.trim());
      navigate(`/auction/${r.data.roomCode}`);
    } catch (e) {
      setError(e.response?.data?.error || 'Could not create auction');
    } finally { setLoading(false); }
  };

  const join = async () => {
    if (!jUser.trim()) { setError('Enter your name to join'); return; }
    if (code.trim().length < 6) { setError('Enter the 6 letter room code'); return; }
    setLoading(true); setError('');
    try {
      const r = await auctionAPI.join({ username: jUser.trim(), roomCode: code.trim().toUpperCase() });
      saveSession(r.data.roomCode, r.data.playerToken, jUser.trim());
      navigate(`/auction/${r.data.roomCode}`);
    } catch (e) {
      setError(e.response?.data?.error || 'Could not join. Check the code.');
    } finally { setLoading(false); }
  };

  return (
    <div className="min-h-screen bg-black pt-24 pb-12 px-4">
      <div className="max-w-5xl mx-auto">
        <div className="text-center mb-8 fade-in">
          <div className="text-6xl mb-3">🔨</div>
          <h1 className="text-4xl font-black text-white">Movie Auction</h1>
          <p className="text-gray-400 mt-2">Pick a category, bid for the best, build the strongest squad.</p>
        </div>

        {error && <div className="bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm mb-4 text-center">{error}</div>}

        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <div className="card space-y-4">
            <h2 className="text-white font-bold text-xl">Create Auction</h2>
            <div>
              <label className="text-gray-400 text-sm mb-1 block">Your name</label>
              <input className="input-field" value={cUser} onChange={e => setCUser(e.target.value)} placeholder="Enter your name" />
            </div>
            <div>
              <label className="text-gray-400 text-sm mb-1 block">Room name</label>
              <input className="input-field" value={roomName} onChange={e => setRoomName(e.target.value)} placeholder="Friday Night Auction" />
            </div>

            <div className="bg-black/40 border border-gray-800 rounded-lg p-3 space-y-3">
              <div className="text-yellow-400 text-sm font-semibold">What do you want to auction?</div>
              <div className="grid grid-cols-1 gap-3">
                <select className="input-field" value={group} onChange={e => changeGroup(e.target.value)}>
                  {groups.length === 0 && <option value="Classic">Classic</option>}
                  {groups.map(g => <option key={g.group} value={g.group}>{g.group}</option>)}
                </select>
                <select className="input-field" value={categoryId} onChange={e => setCategoryId(e.target.value)}>
                  {items.length === 0 && <option value="MIXED">Mixed: movies + actors + directors</option>}
                  {items.map(i => <option key={i.id} value={i.id}>{i.label}</option>)}
                </select>
              </div>
              {selected?.note && <p className="text-gray-500 text-xs">{selected.note}</p>}
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Language</label>
                <select className="input-field" value={language} onChange={e => setLanguage(e.target.value)}><Opts options={LANGS} /></select>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Items each player buys</label>
                <select className="input-field" value={perPlayer} onChange={e => setPerPlayer(Number(e.target.value))}>
                  <Opts options={[[2, '2'], [3, '3'], [4, '4'], [5, '5'], [6, '6'], [8, '8'], [10, '10']]} />
                </select>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Movies released from</label>
                <select className="input-field" value={yearFrom} onChange={e => setYearFrom(e.target.value)}><Opts options={YEAR_FROM} /></select>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Up to</label>
                <select className="input-field" value={yearTo} onChange={e => setYearTo(e.target.value)}><Opts options={YEAR_TO} /></select>
              </div>
              <div className="col-span-2">
                <label className="text-gray-400 text-sm mb-1 block">Order of items</label>
                <select className="input-field" value={shuffleMode} onChange={e => setShuffleMode(e.target.value)}><Opts options={SHUFFLES} /></select>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Purse each (₹ Cr)</label>
                <input type="number" min="1" className="input-field" value={budget} onChange={e => setBudget(e.target.value)} />
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Starting price (₹ Cr)</label>
                <input type="number" min="1" className="input-field" value={startPrice} onChange={e => setStartPrice(e.target.value)} />
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Bid timer (seconds)</label>
                <input type="number" min="5" max="120" className="input-field" value={seconds} onChange={e => setSeconds(e.target.value)} />
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Seconds added per bid</label>
                <input type="number" min="0" max="30" className="input-field" value={extend} onChange={e => setExtend(e.target.value)} />
              </div>
              <div className="col-span-2">
                <label className="text-gray-400 text-sm mb-1 block">Smallest raise per bid (₹ Cr)</label>
                <input type="number" min="1" className="input-field" value={step} onChange={e => setStep(e.target.value)} />
              </div>
              <div className="col-span-2">
                <label className="text-gray-400 text-sm mb-1 block">Max players</label>
                <select className="input-field" value={maxPlayers} onChange={e => setMaxPlayers(Number(e.target.value))}>
                  <Opts options={[[4, '4'], [8, '8'], [12, '12'], [20, '20']]} />
                </select>
              </div>
            </div>
            <p className="text-gray-600 text-xs">Pick any years. Only movies with a real rating and enough reviews are used, they match your category closely, and a new auction gets different items. Every bid adds the seconds you set, but the clock never goes above the bid timer.</p>
            <button onClick={create} disabled={loading} className="btn-gold w-full">
              {loading ? 'Please wait...' : '🔨 Create Auction'}
            </button>
          </div>

          <div className="card space-y-4 self-start">
            <h2 className="text-white font-bold text-xl">Join Auction</h2>
            <div>
              <label className="text-gray-400 text-sm mb-1 block">Your name</label>
              <input className="input-field" value={jUser} onChange={e => setJUser(e.target.value)} placeholder="Enter your name" />
            </div>
            <div>
              <label className="text-gray-400 text-sm mb-1 block">Room code</label>
              <input className="input-field text-2xl font-black tracking-widest text-center uppercase"
                value={code} maxLength={6} placeholder="ABC123"
                onChange={e => setCode(e.target.value.toUpperCase())}
                onKeyDown={e => e.key === 'Enter' && join()} />
            </div>
            <button onClick={join} disabled={loading} className="btn-primary w-full">
              {loading ? 'Please wait...' : '🔗 Join Auction'}
            </button>
            <div className="text-gray-500 text-xs leading-relaxed pt-2 border-t border-gray-800">
              <p className="mb-1">How it works</p>
              <p>• Every player gets the same purse.</p>
              <p>• Items for the chosen category come up one by one.</p>
              <p>• Every bid adds a few seconds (never above the bid timer). Highest bid when the timer ends wins.</p>
              <p>• Every player buys the same number of items. Unsold items come back again.</p>
              <p>• The host can pause and resume the auction.</p>
              <p>• Best total power at the end wins the auction.</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default AuctionHome;
