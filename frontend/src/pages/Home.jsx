import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { leaderboardAPI, tmdbAPI } from '../services/api';

const LANGUAGES = [
  { code: 'ta', label: 'Tamil', flag: '🎭' },
  { code: 'te', label: 'Telugu', flag: '🌟' },
  { code: 'ml', label: 'Malayalam', flag: '🌴' },
  { code: 'kn', label: 'Kannada', flag: '🏔️' },
  { code: 'hi', label: 'Hindi', flag: '🎪' },
  { code: 'all', label: 'All Indian', flag: '🇮🇳' },
];

const GAME_MODES = [
  { id: 'BLIND_RANKING', title: 'Blind Ranking', icon: '🎯', desc: 'Rank movies without seeing the full list', color: 'from-red-900 to-red-700' },
  { id: 'MOVIE_BATTLE', title: 'Movie Battle', icon: '⚔️', desc: 'Vote for your favourite in head-to-head battles', color: 'from-purple-900 to-purple-700' },
  { id: 'GUESS_MOVIE', title: 'Guess the Movie', icon: '🔍', desc: 'Identify movies from clues', color: 'from-blue-900 to-blue-700' },
  { id: 'BOX_OFFICE_BATTLE', title: 'Box Office Battle', icon: '💰', desc: 'Guess box office collections', color: 'from-green-900 to-green-700' },
  { id: 'ACTOR_BATTLE', title: 'Actor Battle', icon: '🌟', desc: 'Compare actors across categories', color: 'from-yellow-900 to-yellow-700' },
  { id: 'BUDGET_CHALLENGE', title: 'Budget Challenge', icon: '📊', desc: 'Guess production budgets', color: 'from-orange-900 to-orange-700' },
];

const Home = () => {
  const [stats, setStats] = useState({ totalMovies: 0, totalGamesPlayed: 0, activeRooms: 0, totalRooms: 0 });
  const [popularMovies, setPopularMovies] = useState([]);

  useEffect(() => {
    leaderboardAPI.getGlobal().then(r => setStats(r.data)).catch(() => {});
    tmdbAPI.getPopular('ta', 1).then(r => {
      setPopularMovies((r.data.results || []).slice(0, 8));
    }).catch(() => {});
  }, []);

  return (
    <div className="min-h-screen bg-black">
      {/* Hero */}
      <section className="relative min-h-screen flex items-center justify-center overflow-hidden">
        <div className="absolute inset-0 z-0">
          <div className="absolute inset-0 bg-gradient-to-b from-black/70 via-black/50 to-black z-10" />
          <div className="grid grid-cols-4 gap-1 opacity-20 h-full">
            {popularMovies.map((m, i) => (
              <div key={i} className="bg-gray-800 overflow-hidden">
                {m.poster_path && (
                  <img src={`https://image.tmdb.org/t/p/w500${m.poster_path}`} alt="" className="w-full h-full object-cover" />
                )}
              </div>
            ))}
          </div>
        </div>

        <div className="relative z-20 text-center px-4 max-w-4xl mx-auto fade-in">
          <div className="inline-block bg-red-600/20 border border-red-600/40 text-red-400 text-xs font-bold px-4 py-2 rounded-full mb-6 tracking-widest uppercase">
            🎬 Tamil Cinema Multiplayer Gaming Platform
          </div>
          <h1 className="text-5xl md:text-7xl font-black text-white mb-4 leading-tight">
            TAMIL CINEMA
            <span className="block text-red-500">BATTLE</span>
          </h1>
          <p className="text-gray-300 text-lg md:text-xl mb-10 max-w-2xl mx-auto leading-relaxed">
            Create rooms, invite friends, rank movies blindly and battle in real-time multiplayer movie games.
          </p>
          <div className="flex flex-col sm:flex-row gap-4 justify-center">
            <Link to="/create" className="btn-primary text-lg py-4 px-10 rounded-xl">
              🎮 Create Game
            </Link>
            <Link to="/join" className="btn-secondary text-lg py-4 px-10 rounded-xl">
              🔗 Join Room
            </Link>
            <Link to="/auction" className="btn-gold text-lg py-4 px-10 rounded-xl">
              🔨 Movie Auction
            </Link>
          </div>
        </div>

        <div className="absolute bottom-8 left-0 right-0 z-20">
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4 max-w-3xl mx-auto px-4">
            {[
              { label: 'Movies', value: stats.totalMovies?.toLocaleString() || '0', icon: '🎬' },
              { label: 'Games Played', value: stats.totalGamesPlayed?.toLocaleString() || '0', icon: '🎮' },
              { label: 'Active Rooms', value: stats.activeRooms?.toLocaleString() || '0', icon: '🔴' },
              { label: 'Total Rooms', value: stats.totalRooms?.toLocaleString() || '0', icon: '🏠' },
            ].map(s => (
              <div key={s.label} className="bg-black/60 border border-gray-800 rounded-xl p-4 text-center backdrop-blur">
                <div className="text-2xl mb-1">{s.icon}</div>
                <div className="text-2xl font-black text-white">{s.value}</div>
                <div className="text-gray-500 text-xs uppercase tracking-wider">{s.label}</div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* Game Modes */}
      <section className="py-20 px-4 max-w-7xl mx-auto">
        <h2 className="section-title text-center text-3xl">Game Modes</h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-6">
          {GAME_MODES.map(mode => (
            <Link key={mode.id} to={`/create?gameType=${mode.id}`}
              className={`bg-gradient-to-br ${mode.color} rounded-2xl p-6 border border-white/10 hover:scale-105 transition-all duration-300 group`}>
              <div className="text-4xl mb-3">{mode.icon}</div>
              <h3 className="text-white font-bold text-xl mb-2">{mode.title}</h3>
              <p className="text-white/70 text-sm">{mode.desc}</p>
              <div className="mt-4 text-white/50 text-xs group-hover:text-white transition-colors">Play Now →</div>
            </Link>
          ))}
        </div>
      </section>

      {/* Languages */}
      <section className="py-16 px-4 bg-gray-950">
        <div className="max-w-4xl mx-auto text-center">
          <h2 className="section-title text-3xl">Choose Your Cinema</h2>
          <div className="flex flex-wrap justify-center gap-4">
            {LANGUAGES.map(lang => (
              <Link key={lang.code} to={`/create?language=${lang.code}`}
                className="flex items-center gap-2 bg-gray-900 hover:bg-gray-800 border border-gray-700 hover:border-red-500 rounded-xl px-6 py-4 transition-all">
                <span className="text-2xl">{lang.flag}</span>
                <span className="text-white font-semibold">{lang.label}</span>
              </Link>
            ))}
          </div>
        </div>
      </section>

      {/* How to Play */}
      <section className="py-20 px-4 max-w-5xl mx-auto">
        <h2 className="section-title text-center text-3xl">How to Play</h2>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
          {[
            { step: '01', title: 'Create a Room', desc: 'Choose language, genre, actors, directors, budget range and game mode. Get a shareable room link.', icon: '🏠' },
            { step: '02', title: 'Invite Friends', desc: 'Share the room link or code. Friends join with their username — no registration needed.', icon: '👥' },
            { step: '03', title: 'Battle & Rank', desc: 'All players get the same movies. Rank independently, then compare results on the leaderboard.', icon: '🏆' },
          ].map(item => (
            <div key={item.step} className="card text-center">
              <div className="text-5xl mb-4">{item.icon}</div>
              <div className="text-red-500 font-black text-sm tracking-widest mb-2">{item.step}</div>
              <h3 className="text-white font-bold text-xl mb-3">{item.title}</h3>
              <p className="text-gray-400 text-sm leading-relaxed">{item.desc}</p>
            </div>
          ))}
        </div>
      </section>

      {/* CTA */}
      <section className="py-20 px-4 text-center bg-gradient-to-b from-black to-red-950/20">
        <h2 className="text-4xl font-black text-white mb-4">Ready to Battle?</h2>
        <p className="text-gray-400 mb-8">Create a room and challenge your friends right now.</p>
        <Link to="/create" className="btn-gold text-lg py-4 px-12 rounded-xl inline-block">
          🎬 Start Playing
        </Link>
      </section>
    </div>
  );
};

export default Home;
