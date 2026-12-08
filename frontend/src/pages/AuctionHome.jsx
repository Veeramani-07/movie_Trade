import React, { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { auctionAPI } from '../services/api';

const LANGS = [
  ['ta', 'Tamil'], ['te', 'Telugu'], ['ml', 'Malayalam'], ['kn', 'Kannada'], ['hi', 'Hindi'],
];

const saveSession = (code, token, username) =>
  sessionStorage.setItem(`auction_${code}`, JSON.stringify({ token, username }));

const AuctionHome = () => {
  const navigate = useNavigate();
  const [params] = useSearchParams();

  const [cUser, setCUser] = useState('');
  const [roomName, setRoomName] = useState('');
  const [language, setLanguage] = useState('ta');
  const [totalMovies, setTotalMovies] = useState(10);
  const [budget, setBudget] = useState(100);
  const [seconds, setSeconds] = useState(20);
  const [maxPlayers, setMaxPlayers] = useState(8);

  const [jUser, setJUser] = useState('');
  const [code, setCode] = useState((params.get('code') || '').toUpperCase());

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const create = async () => {
    if (!cUser.trim()) { setError('Enter your name to create an auction'); return; }
    setLoading(true); setError('');
    try {
      const r = await auctionAPI.create({
        username: cUser.trim(), roomName: roomName.trim() || 'Movie Auction', language,
        totalMovies, budgetPerPlayer: budget, bidDurationSeconds: seconds, maxPlayers,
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

  const select = (value, set, options, numeric = true) => (
    <select className="input-field" value={value} onChange={e => set(numeric ? Number(e.target.value) : e.target.value)}>
      {options.map(o => <option key={o[0]} value={o[0]}>{o[1]}</option>)}
    </select>
  );

  return (
    <div className="min-h-screen bg-black pt-24 pb-12 px-4">
      <div className="max-w-5xl mx-auto">
        <div className="text-center mb-8 fade-in">
          <div className="text-6xl mb-3">🔨</div>
          <h1 className="text-4xl font-black text-white">Movie Auction</h1>
          <p className="text-gray-400 mt-2">Bid for movies, actors and directors. Build the strongest squad with your purse.</p>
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
            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Language</label>
                {select(language, setLanguage, LANGS, false)}
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Items to auction</label>
                {select(totalMovies, setTotalMovies, [[6, '6'], [10, '10'], [15, '15'], [20, '20'],[40, '40'],[50, '50'],[75, '75'],[100, '100']])}
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Purse each</label>
                {select(budget, setBudget, [[60, '₹60 Cr'], [100, '₹100 Cr'], [150, '₹150 Cr'], [200, '₹200 Cr']])}
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-1 block">Bid timer</label>
                {select(seconds, setSeconds, [[15, '15 sec'], [20, '20 sec'], [30, '30 sec']])}
              </div>
              <div className="col-span-2">
                <label className="text-gray-400 text-sm mb-1 block">Max players</label>
                {select(maxPlayers, setMaxPlayers, [[4, '4'], [8, '8'], [12, '12'], [20, '20']])}
              </div>
            </div>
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
              <p>• Movies, actors and directors come up one by one.</p>
              <p>• Highest bid when the timer ends wins the item.</p>
              <p>• Best total power at the end wins the auction.</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default AuctionHome;
