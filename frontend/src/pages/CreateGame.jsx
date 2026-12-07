import React, { useState, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { movieAPI, roomAPI } from '../services/api';
import { useGame } from '../context/GameContext';
import GenreCard from '../components/GenreCard';

const LANGUAGES = [
  { code: 'ta', label: 'Tamil' }, { code: 'te', label: 'Telugu' },
  { code: 'ml', label: 'Malayalam' }, { code: 'kn', label: 'Kannada' },
  { code: 'hi', label: 'Hindi' }, { code: 'all', label: 'All Indian' },
];

const ACTOR_CATEGORIES = [
  'Best Actor', 'Best Versatile Actor', 'Best Action Hero', 'Best Romantic Hero',
  'Best Comedy Actor', 'Best Villain', 'Best Character Artist', 'Best Debut Actor',
  'Best Performer', 'Best Pan-India Star',
];

const DIRECTOR_CATEGORIES = [
  'Best Director', 'Best Debut Director', 'Best Action Director', 'Best Thriller Director',
  'Best Comedy Director', 'Best Romantic Director', 'Best Storytelling Director',
  'Best Screenplay Writer', 'Best Visual Director', 'Best Experimental Director',
];

const TECHNICAL_CATEGORIES = [
  'Best Music Director', 'Best Background Score', 'Best Cinematographer', 'Best Editor',
  'Best Screenwriter', 'Best Dialogue Writer', 'Best Production Design',
  'Best Action Choreographer', 'Best Dance Choreographer', 'Best Film Overall',
];

const SHUFFLE_MODES = [
  { id: 'NORMAL', label: 'Normal Shuffle' }, { id: 'SMART', label: 'Smart Shuffle' },
  { id: 'COMPLETELY_RANDOM', label: 'Completely Random' }, { id: 'CLASSIC_BLIND', label: 'Classic Blind' },
  { id: 'REVERSE', label: 'Reverse Shuffle' }, { id: 'DIFFICULTY', label: 'Difficulty Shuffle' },
  { id: 'ERA', label: 'Era Shuffle' }, { id: 'BUDGET', label: 'Budget Shuffle' },
  { id: 'ACTOR', label: 'Actor Shuffle' }, { id: 'DIRECTOR', label: 'Director Shuffle' },
];

const GAME_TYPES = [
  { id: 'BLIND_RANKING', label: 'Blind Ranking' }, { id: 'MOVIE_BATTLE', label: 'Movie Battle' },
  { id: 'GUESS_MOVIE', label: 'Guess the Movie' }, { id: 'BOX_OFFICE_BATTLE', label: 'Box Office Battle' },
  { id: 'ACTOR_BATTLE', label: 'Actor Battle' }, { id: 'BUDGET_CHALLENGE', label: 'Budget Challenge' },
  { id: 'RANDOM_CHALLENGE', label: 'Random Challenge' },
];

const MOVIE_COUNTS = [5, 10, 15, 20, 25, 30, 50];

const BUDGET_RANGES = [
  { label: 'Below ₹1 Cr', min: 0, max: 10000000 },
  { label: '₹1–5 Cr', min: 10000000, max: 50000000 },
  { label: '₹5–10 Cr', min: 50000000, max: 100000000 },
  { label: '₹10–25 Cr', min: 100000000, max: 250000000 },
  { label: '₹25–50 Cr', min: 250000000, max: 500000000 },
  { label: '₹50–100 Cr', min: 500000000, max: 1000000000 },
  { label: '₹100–200 Cr', min: 1000000000, max: 2000000000 },
  { label: '₹200–500 Cr', min: 2000000000, max: 5000000000 },
  { label: 'Above ₹500 Cr', min: 5000000000, max: null },
];

const CreateGame = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { savePlayer } = useGame();

  const [step, setStep] = useState(1);
  const [loading, setLoading] = useState(false);
  const [genres, setGenres] = useState([]);
  const [movieCount, setMovieCount] = useState(null);
  const [error, setError] = useState('');

  const [form, setForm] = useState({
    username: '',
    roomName: '',
    language: searchParams.get('language') || 'ta',
    selectedGenres: [],
    actorCategory: '',
    directorCategory: '',
    technicalCategory: '',
    budgetRange: null,
    minBudget: '',
    maxBudget: '',
    includeUnknownBudget: true,
    totalMovies: 10,
    shuffleMode: 'NORMAL',
    gameType: searchParams.get('gameType') || 'BLIND_RANKING',
    maxPlayers: 8,
  });

  useEffect(() => {
    movieAPI.getGenres().then(r => setGenres(r.data)).catch(() => {});
  }, []);

  useEffect(() => {
    if (form.language && step >= 3) fetchMovieCount();
  }, [form.language, form.selectedGenres, form.minBudget, form.maxBudget, form.includeUnknownBudget]); // eslint-disable-line react-hooks/exhaustive-deps

  const fetchMovieCount = async () => {
    try {
      const params = {
        language: form.language === 'all' ? undefined : form.language,
        genreId: form.selectedGenres[0] || undefined,
        minBudget: form.minBudget || undefined,
        maxBudget: form.maxBudget || undefined,
        includeUnknown: form.includeUnknownBudget,
      };
      const r = await movieAPI.forGame(params);
      setMovieCount(r.data.length);
    } catch { setMovieCount(null); }
  };

  const toggleGenre = (genre) => {
    setForm(f => ({
      ...f,
      selectedGenres: f.selectedGenres.includes(genre.id)
        ? f.selectedGenres.filter(id => id !== genre.id)
        : [...f.selectedGenres, genre.id],
    }));
  };

  const selectBudgetRange = (range) => {
    setForm(f => ({
      ...f,
      budgetRange: range,
      minBudget: range.min || '',
      maxBudget: range.max || '',
    }));
  };

  const handleCreate = async () => {
    if (!form.username.trim()) { setError('Please enter your username'); return; }
    if (!form.roomName.trim()) { setError('Please enter a room name'); return; }
    setLoading(true);
    setError('');
    try {
      const payload = {
        username: form.username,
        roomName: form.roomName,
        language: form.language === 'all' ? null : form.language,
        genreIds: form.selectedGenres.join(',') || null,
        actorCategory: form.actorCategory || null,
        directorCategory: form.directorCategory || null,
        technicalCategory: form.technicalCategory || null,
        minBudget: form.minBudget ? Number(form.minBudget) : null,
        maxBudget: form.maxBudget ? Number(form.maxBudget) : null,
        includeUnknownBudget: form.includeUnknownBudget,
        totalMovies: form.totalMovies,
        shuffleMode: form.shuffleMode,
        gameType: form.gameType,
        maxPlayers: form.maxPlayers,
      };
      const r = await roomAPI.create(payload);
      savePlayer(r.data.playerToken, form.username, true);
      navigate(`/room/${r.data.roomCode}`);
    } catch (e) {
      setError(e.response?.data?.error || 'Failed to create room');
    } finally {
      setLoading(false);
    }
  };

  const steps = [
    { num: 1, label: 'Setup' },
    { num: 2, label: 'Language' },
    { num: 3, label: 'Genre' },
    { num: 4, label: 'Perspective' },
    { num: 5, label: 'Budget' },
    { num: 6, label: 'Movies' },
    { num: 7, label: 'Game' },
  ];

  return (
    <div className="min-h-screen bg-black pt-20 pb-10 px-4">
      <div className="max-w-3xl mx-auto">
        <h1 className="text-3xl font-black text-white mb-2 text-center">Create Game Room</h1>
        <p className="text-gray-500 text-center mb-8">Configure your game and invite friends</p>

        {/* Step indicator */}
        <div className="flex items-center justify-center gap-1 mb-10 overflow-x-auto pb-2">
          {steps.map((s, i) => (
            <React.Fragment key={s.num}>
              <button
                onClick={() => step > s.num && setStep(s.num)}
                className={`flex flex-col items-center gap-1 px-2 ${step > s.num ? 'cursor-pointer' : 'cursor-default'}`}
              >
                <div className={`w-8 h-8 rounded-full flex items-center justify-center text-xs font-bold transition-all
                  ${step === s.num ? 'bg-red-600 text-white' : step > s.num ? 'bg-green-600 text-white' : 'bg-gray-800 text-gray-500'}`}>
                  {step > s.num ? '✓' : s.num}
                </div>
                <span className={`text-xs hidden sm:block ${step === s.num ? 'text-white' : 'text-gray-600'}`}>{s.label}</span>
              </button>
              {i < steps.length - 1 && <div className={`flex-1 h-px max-w-8 ${step > s.num ? 'bg-green-600' : 'bg-gray-800'}`} />}
            </React.Fragment>
          ))}
        </div>

        <div className="card fade-in">
          {/* Step 1: Basic Setup */}
          {step === 1 && (
            <div className="space-y-4">
              <h2 className="section-title">Basic Setup</h2>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Your Username *</label>
                <input className="input-field" placeholder="Enter your name" value={form.username}
                  onChange={e => setForm(f => ({ ...f, username: e.target.value }))} />
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Room Name *</label>
                <input className="input-field" placeholder="e.g. Friday Night Movie Battle" value={form.roomName}
                  onChange={e => setForm(f => ({ ...f, roomName: e.target.value }))} />
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Max Players</label>
                <select className="input-field" value={form.maxPlayers}
                  onChange={e => setForm(f => ({ ...f, maxPlayers: Number(e.target.value) }))}>
                  {[2, 3, 4, 5, 6, 8, 10, 12].map(n => <option key={n} value={n}>{n} Players</option>)}
                </select>
              </div>
            </div>
          )}

          {/* Step 2: Language */}
          {step === 2 && (
            <div>
              <h2 className="section-title">Select Cinema Language</h2>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
                {LANGUAGES.map(lang => (
                  <button key={lang.code} onClick={() => setForm(f => ({ ...f, language: lang.code }))}
                    className={`p-4 rounded-xl border-2 font-semibold transition-all
                      ${form.language === lang.code ? 'border-red-500 bg-red-900/20 text-white' : 'border-gray-700 text-gray-400 hover:border-gray-500'}`}>
                    {lang.label}
                    {lang.code === 'ta' && <span className="block text-xs text-red-400 mt-1">Default</span>}
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Step 3: Genre */}
          {step === 3 && (
            <div>
              <h2 className="section-title">Select Genres</h2>
              <p className="text-gray-500 text-sm mb-4">Select one or more genres (optional)</p>
              <div className="flex flex-wrap gap-2 max-h-80 overflow-y-auto pr-1">
                {genres.map(genre => (
                  <GenreCard key={genre.id} genre={genre}
                    selected={form.selectedGenres.includes(genre.id)}
                    onClick={toggleGenre} />
                ))}
              </div>
              {form.selectedGenres.length > 0 && (
                <div className="mt-4 flex items-center justify-between">
                  <span className="text-green-400 text-sm">{form.selectedGenres.length} genre(s) selected</span>
                  <button onClick={() => setForm(f => ({ ...f, selectedGenres: [] }))}
                    className="text-gray-500 hover:text-red-400 text-xs">Clear All</button>
                </div>
              )}
              {movieCount !== null && (
                <div className={`mt-4 p-3 rounded-lg text-sm font-semibold ${movieCount >= form.totalMovies ? 'bg-green-900/30 text-green-400' : 'bg-yellow-900/30 text-yellow-400'}`}>
                  {movieCount} movies available {movieCount < form.totalMovies ? `(need ${form.totalMovies})` : '✓'}
                </div>
              )}
            </div>
          )}

          {/* Step 4: Perspective */}
          {step === 4 && (
            <div className="space-y-6">
              <h2 className="section-title">Select Perspective (Optional)</h2>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Actor Category</label>
                <select className="input-field" value={form.actorCategory}
                  onChange={e => setForm(f => ({ ...f, actorCategory: e.target.value }))}>
                  <option value="">None</option>
                  {ACTOR_CATEGORIES.map(c => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Director Category</label>
                <select className="input-field" value={form.directorCategory}
                  onChange={e => setForm(f => ({ ...f, directorCategory: e.target.value }))}>
                  <option value="">None</option>
                  {DIRECTOR_CATEGORIES.map(c => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Technical Category</label>
                <select className="input-field" value={form.technicalCategory}
                  onChange={e => setForm(f => ({ ...f, technicalCategory: e.target.value }))}>
                  <option value="">None</option>
                  {TECHNICAL_CATEGORIES.map(c => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
            </div>
          )}

          {/* Step 5: Budget */}
          {step === 5 && (
            <div>
              <h2 className="section-title">Budget Filter</h2>
              <p className="text-gray-500 text-sm mb-4">Filter movies by production budget (optional)</p>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2 mb-4">
                {BUDGET_RANGES.map(range => (
                  <button key={range.label} onClick={() => selectBudgetRange(range)}
                    className={`p-3 rounded-lg border text-xs font-semibold transition-all
                      ${form.budgetRange?.label === range.label ? 'border-red-500 bg-red-900/20 text-white' : 'border-gray-700 text-gray-400 hover:border-gray-500'}`}>
                    {range.label}
                  </button>
                ))}
              </div>
              <div className="grid grid-cols-2 gap-3 mb-3">
                <div>
                  <label className="text-gray-400 text-xs mb-1 block">Min Budget (₹)</label>
                  <input type="number" className="input-field text-sm" placeholder="0"
                    value={form.minBudget} onChange={e => setForm(f => ({ ...f, minBudget: e.target.value, budgetRange: null }))} />
                </div>
                <div>
                  <label className="text-gray-400 text-xs mb-1 block">Max Budget (₹)</label>
                  <input type="number" className="input-field text-sm" placeholder="No limit"
                    value={form.maxBudget} onChange={e => setForm(f => ({ ...f, maxBudget: e.target.value, budgetRange: null }))} />
                </div>
              </div>
              <label className="flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={form.includeUnknownBudget}
                  onChange={e => setForm(f => ({ ...f, includeUnknownBudget: e.target.checked }))}
                  className="w-4 h-4 accent-red-600" />
                <span className="text-gray-400 text-sm">Include movies with unknown budget</span>
              </label>
              {form.budgetRange && (
                <button onClick={() => setForm(f => ({ ...f, budgetRange: null, minBudget: '', maxBudget: '' }))}
                  className="mt-3 text-gray-500 hover:text-red-400 text-xs">Clear budget filter</button>
              )}
            </div>
          )}

          {/* Step 6: Movie Count */}
          {step === 6 && (
            <div>
              <h2 className="section-title">Number of Movies</h2>
              {movieCount !== null && (
                <div className={`mb-4 p-3 rounded-lg text-sm font-semibold ${movieCount > 0 ? 'bg-blue-900/30 text-blue-400' : 'bg-red-900/30 text-red-400'}`}>
                  {movieCount} movies match your filters
                </div>
              )}
              <div className="grid grid-cols-4 gap-3 mb-4">
                {MOVIE_COUNTS.map(n => (
                  <button key={n} onClick={() => setForm(f => ({ ...f, totalMovies: n }))}
                    className={`p-3 rounded-xl font-bold text-lg transition-all
                      ${form.totalMovies === n ? 'bg-red-600 text-white' : 'bg-gray-800 text-gray-400 hover:bg-gray-700'}`}>
                    {n}
                  </button>
                ))}
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Custom Number</label>
                <input type="number" min="3" max="100" className="input-field" placeholder="Enter custom count"
                  value={MOVIE_COUNTS.includes(form.totalMovies) ? '' : form.totalMovies}
                  onChange={e => setForm(f => ({ ...f, totalMovies: Number(e.target.value) }))} />
              </div>
            </div>
          )}

          {/* Step 7: Game Settings */}
          {step === 7 && (
            <div className="space-y-5">
              <h2 className="section-title">Game Settings</h2>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Game Type</label>
                <div className="grid grid-cols-2 gap-2">
                  {GAME_TYPES.map(gt => (
                    <button key={gt.id} onClick={() => setForm(f => ({ ...f, gameType: gt.id }))}
                      className={`p-3 rounded-lg border text-sm font-semibold transition-all text-left
                        ${form.gameType === gt.id ? 'border-red-500 bg-red-900/20 text-white' : 'border-gray-700 text-gray-400 hover:border-gray-500'}`}>
                      {gt.label}
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <label className="text-gray-400 text-sm mb-2 block">Shuffle Mode</label>
                <select className="input-field" value={form.shuffleMode}
                  onChange={e => setForm(f => ({ ...f, shuffleMode: e.target.value }))}>
                  {SHUFFLE_MODES.map(m => <option key={m.id} value={m.id}>{m.label}</option>)}
                </select>
              </div>
              {error && <div className="bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm">{error}</div>}
            </div>
          )}

          {/* Navigation */}
          <div className="flex justify-between mt-8 pt-6 border-t border-gray-800">
            <button onClick={() => setStep(s => s - 1)} disabled={step === 1}
              className="btn-secondary disabled:opacity-30 disabled:cursor-not-allowed">
              ← Back
            </button>
            {step < 7 ? (
              <button onClick={() => setStep(s => s + 1)}
                disabled={step === 1 && (!form.username.trim() || !form.roomName.trim())}
                className="btn-primary disabled:opacity-50 disabled:cursor-not-allowed">
                Next →
              </button>
            ) : (
              <button onClick={handleCreate} disabled={loading} className="btn-gold">
                {loading ? '⏳ Creating...' : '🚀 Create Room'}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default CreateGame;
