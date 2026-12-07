import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { gameAPI } from '../services/api';
import LoadingSpinner from '../components/LoadingSpinner';

const IMAGE_BASE = 'https://image.tmdb.org/t/p/w500';

const GameResults = () => {
  const { gameId } = useParams();
  const navigate = useNavigate();
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(true);
  const [activeTab, setActiveTab] = useState(0);

  useEffect(() => {
    gameAPI.getResults(gameId).then(r => {
      setResults(r.data);
      setLoading(false);
    }).catch(() => setLoading(false));
  }, [gameId]);

  if (loading) return <div className="min-h-screen bg-black pt-20 flex items-center justify-center"><LoadingSpinner message="Loading results..." /></div>;

  const winner = results.find(r => r.isWinner);

  return (
    <div className="min-h-screen bg-black pt-20 pb-10 px-4">
      <div className="max-w-4xl mx-auto">
        {/* Winner Banner */}
        {winner && (
          <div className="text-center mb-10 fade-in">
            <div className="text-6xl mb-3">🏆</div>
            <h1 className="text-4xl font-black text-yellow-400 mb-2">Game Over!</h1>
            <p className="text-white text-xl">
              <span className="text-yellow-400 font-black">{winner.username}</span> wins!
            </p>
          </div>
        )}

        {/* Leaderboard */}
        <div className="card mb-6">
          <h2 className="text-white font-bold text-lg mb-4">Final Leaderboard</h2>
          <div className="space-y-3">
            {results.map((result, i) => (
              <div key={result.playerId}
                className={`flex items-center gap-4 p-4 rounded-xl transition-all
                  ${i === 0 ? 'bg-yellow-900/20 border border-yellow-700/40' : 'bg-gray-800'}`}>
                <div className={`w-10 h-10 rounded-full flex items-center justify-center font-black text-lg flex-shrink-0
                  ${i === 0 ? 'bg-yellow-500 text-black' : i === 1 ? 'bg-gray-400 text-black' : i === 2 ? 'bg-amber-700 text-white' : 'bg-gray-700 text-white'}`}>
                  {i === 0 ? '🥇' : i === 1 ? '🥈' : i === 2 ? '🥉' : i + 1}
                </div>
                <div className="flex-1">
                  <p className="text-white font-bold">{result.username}</p>
                  <p className="text-gray-500 text-xs">{result.rankings?.length || 0} movies ranked</p>
                </div>
                <div className="text-right">
                  <p className="text-yellow-400 font-black text-xl">{result.finalScore}</p>
                  <p className="text-gray-500 text-xs">points</p>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Individual Rankings */}
        {results.length > 0 && (
          <div className="card mb-6">
            <div className="flex gap-2 mb-4 overflow-x-auto pb-1">
              {results.map((r, i) => (
                <button key={r.playerId} onClick={() => setActiveTab(i)}
                  className={`px-4 py-2 rounded-lg text-sm font-semibold whitespace-nowrap transition-all
                    ${activeTab === i ? 'bg-red-600 text-white' : 'bg-gray-800 text-gray-400 hover:bg-gray-700'}`}>
                  {r.username}
                </button>
              ))}
            </div>
            {results[activeTab] && (
              <div>
                <h3 className="text-white font-bold mb-3">{results[activeTab].username}'s Rankings</h3>
                <div className="space-y-2">
                  {(results[activeTab].rankings || []).map(ranking => (
                    <div key={ranking.rankPosition} className="flex items-center gap-3 p-2 bg-gray-800 rounded-lg">
                      <span className="bg-red-600 text-white text-xs font-bold w-7 h-7 rounded-full flex items-center justify-center flex-shrink-0">
                        #{ranking.rankPosition}
                      </span>
                      {ranking.posterPath && (
                        <img src={`${IMAGE_BASE}${ranking.posterPath}`} alt="" className="w-8 h-12 object-cover rounded" />
                      )}
                      <span className="text-gray-300 text-sm">{ranking.movieTitle}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {/* Actions */}
        <div className="flex flex-wrap gap-3 justify-center">
          <button onClick={() => navigate('/')} className="btn-secondary">🏠 Home</button>
          <button onClick={() => navigate('/create')} className="btn-primary">🎮 New Game</button>
          <button onClick={() => {
            const text = `I just played Tamil Cinema Battle! Check it out at ${window.location.origin}`;
            navigator.share ? navigator.share({ text }) : navigator.clipboard.writeText(text);
          }} className="btn-secondary">📤 Share</button>
        </div>
      </div>
    </div>
  );
};

export default GameResults;
