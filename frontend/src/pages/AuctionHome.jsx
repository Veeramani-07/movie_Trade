import React, { useState, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { auctionAPI } from '../services/api';

const LANGS = [['indian', 'Indian movies (all Indian languages)'], ['all', 'Mixed (Indian + Hollywood)'], ['ta', 'Tamil'], ['te', 'Telugu'], ['ml', 'Malayalam'], ['kn', 'Kannada'], ['hi', 'Hindi'], ['en', 'Hollywood (English)']];
const NOW_YEAR = new Date().getFullYear();
const YEAR_LIST = Array.from({ length: NOW_YEAR - 1950 + 1 }, (_, i) => String(NOW_YEAR - i));
const YEAR_FROM = [['', 'Any year'], ...YEAR_LIST.map(y => [y, y])];
const YEAR_TO = [['', 'Up to now'], ...YEAR_LIST.map(y => [y, y])];
// the same shuffle types as the Blind Ranking game, then a few auction orders
const BLIND_SHUFFLES = [
  ['NORMAL', 'Normal Shuffle'], ['SMART', 'Smart Shuffle'], ['COMPLETELY_RANDOM', 'Completely Random'],
  ['CLASSIC_BLIND', 'Classic Blind'], ['REVERSE', 'Reverse Shuffle'], ['DIFFICULTY', 'Difficulty Shuffle'],
  ['ERA', 'Era Shuffle'], ['BUDGET', 'Budget Shuffle'], ['ACTOR', 'Actor Shuffle'], ['DIRECTOR', 'Director Shuffle'],
];
const AUCTION_ORDERS = [
  ['HIGH_TO_LOW', 'Best first'], ['LOW_TO_HIGH', 'Best last (build up)'],
  ['NEWEST_FIRST', 'Newest first'], ['OLDEST_FIRST', 'Oldest first'],
];

// one level = its own category, language, items for each player, release years and order
const newLevel = (language = 'ta') => ({
  group: 'Classic', categoryId: 'MIXED', language, perPlayer: 3, yearFrom: '', yearTo: '', shuffleMode: 'NORMAL',
});
const MAX_LEVELS = 8;
// these categories have names for Indian cinema only
const INDIAN_ONLY = ['actor_villain', 'actor_comedian', 'fun_mother', 'fun_father'];

// saved in this tab and on this device, so a player who leaves can walk back in
const saveSession = (code, token, username, key) => {
  const value = JSON.stringify({ token, username, key });
  try { sessionStorage.setItem(`auction_${code}`, value); } catch (e) { /* storage may be blocked */ }
  try { localStorage.setItem(`auction_${code}`, value); } catch (e) { /* storage may be blocked */ }
};

const Opts = ({ options }) => options.map(o => <option key={o[0]} value={o[0]}>{o[1]}</option>);

const AuctionHome = () => {
  const navigate = useNavigate();
  const [params] = useSearchParams();

  const [cUser, setCUser] = useState('');
  const [roomName, setRoomName] = useState('');
  const [budget, setBudget] = useState('100');
  const [startPrice, setStartPrice] = useState('5');
  const [seconds, setSeconds] = useState('15');
  const [extend, setExtend] = useState('5');
  const [step, setStep] = useState('1');
  const [maxPlayers, setMaxPlayers] = useState(8);
  const [groups, setGroups] = useState([]);
  const [levels, setLevels] = useState([newLevel()]);

  const [jUser, setJUser] = useState('');
  const [rejoinMode, setRejoinMode] = useState(false);
  const [jKey, setJKey] = useState('');
  const [code, setCode] = useState((params.get('code') || '').toUpperCase());

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    auctionAPI.categories().then(r => setGroups(r.data || [])).catch(() => {});
  }, []);

  const updateLevel = (i, patch) => setLevels(ls => ls.map((l, j) => (j === i ? { ...l, ...patch } : l)));
  const changeGroup = (i, g) => {
    const first = groups.find(x => x.group === g)?.items?.[0];
    updateLevel(i, { group: g, categoryId: first ? first.id : 'MIXED' });
  };
  const addLevel = () => setLevels(ls => (ls.length >= MAX_LEVELS ? ls : [...ls, newLevel(ls[ls.length - 1].language)]));
  const removeLevel = (i) => setLevels(ls => (ls.length <= 1 ? ls : ls.filter((_, j) => j !== i)));
  const totalEach = levels.reduce((sum, l) => sum + l.perPlayer, 0);

  const create = async () => {
    if (!cUser.trim()) { setError('Enter your name to create an auction'); return; }
    if (Number(budget) < totalEach * Number(startPrice)) {
      setError(`Purse must be at least ${totalEach * Number(startPrice)} (${totalEach} items each in all levels x starting price ${startPrice})`);
      return;
    }
    setLoading(true); setError('');
    try {
      const r = await auctionAPI.create({
        username: cUser.trim(), roomName: roomName.trim() || 'Movie Auction',
        budgetPerPlayer: Number(budget), startPrice: Number(startPrice), bidDurationSeconds: Number(seconds),
        extendSeconds: Number(extend), bidStep: Number(step), maxPlayers,
        levels: levels.map(l => ({
          categoryId: l.categoryId, language: l.language, itemsPerPlayer: l.perPlayer, shuffleMode: l.shuffleMode,
          yearFrom: l.yearFrom ? Number(l.yearFrom) : null, yearTo: l.yearTo ? Number(l.yearTo) : null,
        })),
      });
      saveSession(r.data.roomCode, r.data.playerToken, cUser.trim(), r.data.rejoinKey);
      navigate(`/auction/${r.data.roomCode}`);
    } catch (e) {
      setError(e.response?.data?.error || 'Could not create auction');
    } finally { setLoading(false); }
  };

  const join = async () => {
    if (!jUser.trim()) { setError('Enter your name to join'); return; }
    if (code.trim().length < 6) { setError('Enter the 6 letter room code'); return; }
    if (rejoinMode && !jKey.trim()) { setError('Enter your secret key'); return; }
    setLoading(true); setError('');
    try {
      const payload = { username: jUser.trim(), roomCode: code.trim().toUpperCase() };
      const r = rejoinMode
        ? await auctionAPI.rejoin({ ...payload, rejoinKey: jKey.trim() })
        : await auctionAPI.join(payload);
      saveSession(r.data.roomCode, r.data.playerToken, jUser.trim(), r.data.rejoinKey);
      navigate(`/auction/${r.data.roomCode}`);
    } catch (e) {
      setError(e.response?.data?.error || (rejoinMode ? 'Could not rejoin. Check the code, name and key.' : 'Could not join. Check the code.'));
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

            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <div className="text-yellow-400 text-sm font-semibold">Levels ({levels.length})</div>
                <div className="text-gray-500 text-xs">Each player buys {totalEach} items in all</div>
              </div>
              {levels.map((l, i) => {
                const items = groups.find(g => g.group === l.group)?.items || [];
                const note = items.find(x => x.id === l.categoryId)?.note;
                return (
                  <div key={i} className="bg-black/40 border border-gray-800 rounded-lg p-3 space-y-3">
                    <div className="flex items-center justify-between">
                      <div className="text-white font-semibold text-sm">Level {i + 1}</div>
                      {levels.length > 1 && (
                        <button type="button" onClick={() => removeLevel(i)} className="text-gray-500 hover:text-red-400 text-xs">Remove</button>
                      )}
                    </div>
                    <select className="input-field" value={l.group} onChange={e => changeGroup(i, e.target.value)}>
                      {groups.length === 0 && <option value="Classic">Classic</option>}
                      {groups.map(g => <option key={g.group} value={g.group}>{g.group}</option>)}
                    </select>
                    <select className="input-field" value={l.categoryId} onChange={e => updateLevel(i, { categoryId: e.target.value })}>
                      {items.length === 0 && <option value="MIXED">Mixed: movies + actors + directors</option>}
                      {items.map(x => <option key={x.id} value={x.id}>{x.label}</option>)}
                    </select>
                    {note && <p className="text-gray-500 text-xs">{note}</p>}
                    {l.language === 'en' && INDIAN_ONLY.includes(l.categoryId) && (
                      <p className="text-red-400 text-xs">This category is for Indian cinema only. Pick an Indian language, Indian movies or Mixed.</p>
                    )}
                    <div className="grid grid-cols-2 gap-3">
                      <div>
                        <label className="text-gray-400 text-xs mb-1 block">Language</label>
                        <select className="input-field" value={l.language} onChange={e => updateLevel(i, { language: e.target.value })}><Opts options={LANGS} /></select>
                      </div>
                      <div>
                        <label className="text-gray-400 text-xs mb-1 block">Items each player buys</label>
                        <select className="input-field" value={l.perPlayer} onChange={e => updateLevel(i, { perPlayer: Number(e.target.value) })}>
                          <Opts options={[[1, '1'], [2, '2'], [3, '3'], [4, '4'], [5, '5'], [6, '6'], [8, '8'], [10, '10']]} />
                        </select>
                      </div>
                      <div>
                        <label className="text-gray-400 text-xs mb-1 block">Movies released from</label>
                        <select className="input-field" value={l.yearFrom} onChange={e => updateLevel(i, { yearFrom: e.target.value })}><Opts options={YEAR_FROM} /></select>
                      </div>
                      <div>
                        <label className="text-gray-400 text-xs mb-1 block">Up to</label>
                        <select className="input-field" value={l.yearTo} onChange={e => updateLevel(i, { yearTo: e.target.value })}><Opts options={YEAR_TO} /></select>
                      </div>
                      <div className="col-span-2">
                        <label className="text-gray-400 text-xs mb-1 block">Order of items</label>
                        <select className="input-field" value={l.shuffleMode} onChange={e => updateLevel(i, { shuffleMode: e.target.value })}><optgroup label="Blind Ranking shuffles"><Opts options={BLIND_SHUFFLES} /></optgroup>
                          <optgroup label="Auction orders"><Opts options={AUCTION_ORDERS} /></optgroup>
                        </select>
                      </div>
                    </div>
                  </div>
                );
              })}
              {levels.length < MAX_LEVELS && (
                <button type="button" onClick={addLevel} className="btn-secondary w-full text-sm">➕ Add level</button>
              )}
            </div>

            <div className="grid grid-cols-2 gap-3">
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
            {rejoinMode && (
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Your secret key</label>
                <input className="input-field text-xl font-black tracking-widest text-center uppercase"
                  value={jKey} maxLength={12} placeholder="ABCD2345"
                  onChange={e => setJKey(e.target.value.toUpperCase())}
                  onKeyDown={e => e.key === 'Enter' && join()} />
                <p className="text-gray-600 text-xs mt-1">Use the same name you joined with. The key was shown to you inside the auction room.</p>
              </div>
            )}
            <button onClick={join} disabled={loading} className="btn-primary w-full">
              {loading ? 'Please wait...' : (rejoinMode ? '🔑 Rejoin with my key' : '🔗 Join Auction')}
            </button>
            <button type="button" onClick={() => { setRejoinMode(m => !m); setError(''); }}
              className="text-gray-400 hover:text-white text-xs w-full text-center">
              {rejoinMode ? 'I am a new player' : 'I was already in this auction: rejoin with my secret key'}
            </button>
            <div className="text-gray-500 text-xs leading-relaxed pt-2 border-t border-gray-800">
              <p className="mb-1">How it works</p>
              <p>• Every player gets the same purse.</p>
              <p>• Add several levels (Movie, Hero, Villain...). Each level has its own category, language, years and order, with a short break between levels.</p>
              <p>• Items for the chosen category come up one by one.</p>
              <p>• Every bid adds a few seconds (never above the bid timer). Highest bid when the timer ends wins.</p>
              <p>• Every player buys the same number of items. Unsold items come back again.</p>
              <p>• The host can pause and resume the auction.</p>
              <p>• Every player gets a secret key. If you leave or lose the page, rejoin with the room code, your name and the key.</p>
              <p>• Best total power at the end wins the auction.</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default AuctionHome;
