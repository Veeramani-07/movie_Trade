import React, { useState, useEffect } from 'react';
import { leaderboardAPI } from '../services/api';
import LoadingSpinner from '../components/LoadingSpinner';

const Leaderboard = () => {
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    leaderboardAPI.getGlobal().then(r => { setStats(r.data); setLoading(false); }).catch(() => setLoading(false));
  }, []);

  if (loading) return <div className="min-h-screen bg-black pt-20 flex items-center justify-center"><LoadingSpinner /></div>;

  return (
    <div className="min-h-screen bg-black pt-20 pb-10 px-4">
      <div className="max-w-4xl mx-auto">
        <h1 className="text-3xl font-black text-white mb-2 text-center">🏆 Leaderboard</h1>
        <p className="text-gray-500 text-center mb-10">Global Tamil Cinema Battle statistics</p>

        <div className="grid grid-cols-2 md:grid-cols-4 gap-4 mb-10">
          {stats && [
            { label: 'Total Movies', value: stats.totalMovies, icon: '🎬', color: 'text-red-400' },
            { label: 'Games Played', value: stats.totalGamesPlayed, icon: '🎮', color: 'text-blue-400' },
            { label: 'Active Rooms', value: stats.activeRooms, icon: '🔴', color: 'text-green-400' },
            { label: 'Total Rooms', value: stats.totalRooms, icon: '🏠', color: 'text-yellow-400' },
          ].map(s => (
            <div key={s.label} className="card text-center">
              <div className="text-3xl mb-2">{s.icon}</div>
              <div className={`text-3xl font-black ${s.color}`}>{s.value?.toLocaleString() || 0}</div>
              <div className="text-gray-500 text-xs mt-1">{s.label}</div>
            </div>
          ))}
        </div>

        <div className="card text-center py-16">
          <div className="text-5xl mb-4">🎯</div>
          <h2 className="text-white font-bold text-xl mb-2">Play to Appear Here</h2>
          <p className="text-gray-500 mb-6">Complete games to earn points and climb the leaderboard</p>
          <a href="/create" className="btn-primary inline-block">Start Playing</a>
        </div>
      </div>
    </div>
  );
};

export default Leaderboard;
