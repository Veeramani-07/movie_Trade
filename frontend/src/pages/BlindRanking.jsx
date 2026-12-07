import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { gameAPI } from '../services/api';
import { useGame } from '../context/GameContext';
import { connectWebSocket, subscribeToGame, sendRanking, disconnectWebSocket } from '../services/websocket';
import LoadingSpinner from '../components/LoadingSpinner';

const IMAGE_BASE = 'https://image.tmdb.org/t/p/w500';

const BlindRanking = () => {
  const { gameId } = useParams();
  const navigate = useNavigate();
  const { playerToken, username } = useGame();

  const [movies, setMovies] = useState([]);
  const [currentIndex, setCurrentIndex] = useState(0);
  const [rankings, setRankings] = useState({});
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [players, setPlayers] = useState([]);
  const [error, setError] = useState('');

  useEffect(() => {
    gameAPI.get(gameId).then(r => {
      setMovies(r.data.movies || []);
      setLoading(false);
    }).catch(() => { setError('Failed to load game'); setLoading(false); });

    connectWebSocket(() => {
      subscribeToGame(gameId, (msg) => {
        if (msg.event === 'RANKING_SUBMITTED') {
          setPlayers(prev => {
            const exists = prev.find(p => p.username === msg.username);
            if (exists) return prev.map(p => p.username === msg.username ? { ...p, completionStatus: msg.completionStatus } : p);
            return [...prev, { username: msg.username, completionStatus: msg.completionStatus }];
          });
        }
        if (msg.event === 'GAME_COMPLETED') navigate(`/results/${gameId}`);
      });
    });
    return () => disconnectWebSocket();
  }, [gameId]); // eslint-disable-line react-hooks/exhaustive-deps

  const currentMovie = movies[currentIndex];
  const totalMovies = movies.length;
  const usedRanks = Object.values(rankings);
  const availableRanks = Array.from({ length: totalMovies }, (_, i) => i + 1).filter(r => !usedRanks.includes(r));

  const submitRank = async (rank) => {
    if (!currentMovie || submitting) return;
    setSubmitting(true);
    const movieId = currentMovie.id;
    const newRankings = { ...rankings, [movieId]: rank };
    setRankings(newRankings);
    try {
      await gameAPI.submitRanking(gameId, { movieId, rankPosition: rank, playerToken });
      sendRanking(gameId, movieId, rank, playerToken);
      if (currentIndex + 1 >= totalMovies) {
        navigate(`/results/${gameId}`);
      } else {
        setCurrentIndex(i => i + 1);
      }
    } catch (e) {
      setError(e.response?.data?.error || 'Failed to submit ranking');
      const revert = { ...newRankings };
      delete revert[movieId];
      setRankings(revert);
    } finally {
      setSubmitting(false);
    }
  };

  if (loading) return <div className="min-h-screen bg-black pt-20 flex items-center justify-center"><LoadingSpinner message="Loading game..." /></div>;
  if (error) return (
    <div className="min-h-screen bg-black pt-20 flex items-center justify-center">
      <div className="text-center"><p className="text-red-400 mb-4">{error}</p>
        <button onClick={() => navigate('/')} className="btn-primary">Go Home</button></div>
    </div>
  );
  if (!currentMovie) return null;

  const poster = currentMovie.posterPath
    ? (currentMovie.posterPath.startsWith('http') ? currentMovie.posterPath : `${IMAGE_BASE}${currentMovie.posterPath}`)
    : null;

  const progress = (currentIndex / totalMovies) * 100;

  return (
    <div className="min-h-screen bg-black pt-16 pb-10">
      <div className="fixed top-16 left-0 right-0 z-40 h-1 bg-gray-900">
        <div className="h-full bg-red-600 transition-all duration-500" style={{ width: `${progress}%` }} />
      </div>

      <div className="max-w-5xl mx-auto px-4 pt-6">
        <div className="flex items-center justify-between mb-6">
          <div>
            <span className="text-gray-500 text-sm">Movie {currentIndex + 1} of {totalMovies}</span>
            <h1 className="text-white font-black text-xl">Blind Ranking</h1>
          </div>
          <div className="text-right">
            <span className="text-gray-500 text-xs">Playing as</span>
            <p className="text-yellow-400 font-semibold text-sm">{username}</p>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-8 items-start">
          <div className="fade-in">
            <div className="relative rounded-2xl overflow-hidden shadow-2xl">
              {poster ? (
                <img src={poster} alt={currentMovie.title} className="w-full aspect-[2/3] object-cover" />
              ) : (
                <div className="w-full aspect-[2/3] bg-gray-800 flex items-center justify-center">
                  <span className="text-8xl">🎬</span>
                </div>
              )}
              <div className="absolute inset-0 bg-gradient-to-t from-black via-transparent to-transparent" />
              <div className="absolute bottom-0 left-0 right-0 p-6">
                <h2 className="text-white font-black text-2xl mb-1">{currentMovie.title}</h2>
                <div className="flex items-center gap-3 text-sm">
                  {currentMovie.releaseDate && (
                    <span className="text-gray-300">{new Date(currentMovie.releaseDate).getFullYear()}</span>
                  )}
                  {currentMovie.rating > 0 && (
                    <span className="text-yellow-400">⭐ {currentMovie.rating?.toFixed(1)}</span>
                  )}
                  {currentMovie.language && (
                    <span className="text-gray-400 uppercase text-xs">{currentMovie.language}</span>
                  )}
                </div>
                {currentMovie.genres?.length > 0 && (
                  <div className="flex flex-wrap gap-1 mt-2">
                    {currentMovie.genres.slice(0, 3).map(g => (
                      <span key={g} className="bg-white/10 text-white text-xs px-2 py-0.5 rounded-full">{g}</span>
                    ))}
                  </div>
                )}
              </div>
            </div>
            {currentMovie.overview && (
              <div className="mt-4 p-4 bg-gray-900 rounded-xl">
                <p className="text-gray-400 text-sm leading-relaxed line-clamp-3">{currentMovie.overview}</p>
              </div>
            )}
          </div>

          <div>
            <h3 className="text-white font-bold text-lg mb-4">
              Assign a Rank
              <span className="text-gray-500 text-sm font-normal ml-2">({availableRanks.length} slots left)</span>
            </h3>
            <div className="grid grid-cols-5 gap-2 mb-6">
              {Array.from({ length: totalMovies }, (_, i) => i + 1).map(rank => {
                const isUsed = usedRanks.includes(rank);
                const isAvail = availableRanks.includes(rank);
                return (
                  <button key={rank} onClick={() => isAvail && submitRank(rank)} disabled={isUsed || submitting}
                    className={`aspect-square rounded-xl font-black text-lg transition-all duration-200
                      ${isUsed ? 'bg-gray-800 text-gray-600 cursor-not-allowed' : ''}
                      ${isAvail && !submitting ? 'bg-gray-800 hover:bg-red-600 hover:text-white text-gray-300 hover:scale-110 cursor-pointer' : ''}
                      ${submitting ? 'opacity-50 cursor-not-allowed' : ''}`}>
                    {rank}
                  </button>
                );
              })}
            </div>

            {Object.keys(rankings).length > 0 && (
              <div className="bg-gray-900 rounded-xl p-4">
                <h4 className="text-gray-400 text-xs uppercase tracking-wider mb-3">Your Rankings So Far</h4>
                <div className="space-y-2 max-h-48 overflow-y-auto">
                  {Object.entries(rankings).sort(([, a], [, b]) => a - b).map(([movieId, rank]) => {
                    const movie = movies.find(m => String(m.id) === String(movieId));
                    return (
                      <div key={movieId} className="flex items-center gap-3">
                        <span className="bg-red-600 text-white text-xs font-bold w-6 h-6 rounded-full flex items-center justify-center flex-shrink-0">{rank}</span>
                        <span className="text-gray-300 text-sm truncate">{movie?.title || 'Movie'}</span>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {players.length > 0 && (
              <div className="mt-4 bg-gray-900 rounded-xl p-4">
                <h4 className="text-gray-400 text-xs uppercase tracking-wider mb-3">Live Progress</h4>
                {players.map(p => (
                  <div key={p.username} className="flex items-center justify-between py-1">
                    <span className="text-gray-300 text-sm">{p.username}</span>
                    <span className={`text-xs font-semibold ${p.completionStatus === 'COMPLETED' ? 'text-green-400' : 'text-yellow-400'}`}>
                      {p.completionStatus === 'COMPLETED' ? '✓ Done' : '⏳ Playing'}
                    </span>
                  </div>
                ))}
              </div>
            )}

            {error && <div className="mt-4 bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm">{error}</div>}
          </div>
        </div>
      </div>
    </div>
  );
};

export default BlindRanking;
