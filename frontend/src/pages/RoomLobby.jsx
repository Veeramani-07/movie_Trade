import React, { useState, useEffect, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { roomAPI, gameAPI } from '../services/api';
import { useGame } from '../context/GameContext';
import { connectWebSocket, subscribeToRoom, sendRoomJoin, sendPlayerReady, sendPlayerLeave, sendGameStarted, disconnectWebSocket } from '../services/websocket';
import PlayerCard from '../components/PlayerCard';
import RoomCode from '../components/RoomCode';
import LoadingSpinner from '../components/LoadingSpinner';

const RoomLobby = () => {
  const { roomCode } = useParams();
  const navigate = useNavigate();
  const { playerToken, username, setCurrentRoom, setCurrentGame } = useGame();

  const [room, setRoom] = useState(null);
  const [players, setPlayers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [starting, setStarting] = useState(false);
  const [wsConnected, setWsConnected] = useState(false);
  const [error, setError] = useState('');

  const fetchRoom = useCallback(async () => {
    try {
      const r = await roomAPI.getByCode(roomCode);
      setRoom(r.data);
      setPlayers(r.data.players || []);
      setCurrentRoom(r.data);
    } catch {
      setError('Room not found or has ended');
    } finally {
      setLoading(false);
    }
  }, [roomCode, setCurrentRoom]);

  useEffect(() => {
    fetchRoom();
    connectWebSocket(
      () => {
        setWsConnected(true);
        subscribeToRoom(roomCode, (msg) => {
          if (msg.players) setPlayers(msg.players);
          if (msg.event === 'GAME_STARTED' && msg.gameId) navigate(`/game/${msg.gameId}`);
        });
        if (username) sendRoomJoin(roomCode, username);
      },
      () => setWsConnected(false)
    );
    return () => disconnectWebSocket();
  }, [roomCode]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleReady = async () => {
    const me = players.find(p => p.username === username);
    const newReady = !me?.isReady;
    sendPlayerReady(roomCode, playerToken, newReady);
    try { await roomAPI.setReady(newReady); } catch {}
    setPlayers(prev => prev.map(p => p.username === username ? { ...p, isReady: newReady } : p));
  };

  const handleStart = async () => {
    if (!room) return;
    setStarting(true);
    try {
      const r = await gameAPI.create(room.id);
      setCurrentGame(r.data);
      sendGameStarted(roomCode, r.data.id);   // tell all players in the room
      setTimeout(() => navigate(`/game/${r.data.id}`), 300);
    } catch (e) {
      setError(e.response?.data?.error || 'Failed to start game');
      setStarting(false);
    }
  };

  const handleLeave = () => {
    if (playerToken) sendPlayerLeave(roomCode, playerToken);
    disconnectWebSocket();
    navigate('/');
  };

  if (loading) return <div className="min-h-screen bg-black pt-20 flex items-center justify-center"><LoadingSpinner message="Loading room..." /></div>;
  if (error && !room) return (
    <div className="min-h-screen bg-black pt-20 flex items-center justify-center">
      <div className="text-center">
        <div className="text-5xl mb-4">⚠️</div>
        <p className="text-red-400 mb-4">{error}</p>
        <button onClick={() => navigate('/')} className="btn-primary">Go Home</button>
      </div>
    </div>
  );

  const currentPlayer = players.find(p => p.username === username);
  // Host is decided from server data, so it survives refresh / reconnect
  const isHost = !!currentPlayer?.isHost || room?.hostUsername === username;
  const allReady = players.length > 1 && players.every(p => p.isReady);
  const readyCount = players.filter(p => p.isReady).length;

  return (
    <div className="min-h-screen bg-black pt-20 pb-10 px-4">
      <div className="max-w-4xl mx-auto">
        <div className="flex items-center justify-between mb-6">
          <div>
            <h1 className="text-2xl font-black text-white">{room?.roomName}</h1>
            <div className="flex items-center gap-3 mt-1">
              <span className={`text-xs font-semibold px-2 py-1 rounded-full ${wsConnected ? 'bg-green-900/40 text-green-400' : 'bg-gray-800 text-gray-500'}`}>
                {wsConnected ? '● Live' : '○ Connecting...'}
              </span>
              <span className="text-gray-500 text-sm">{room?.gameType?.replace(/_/g, ' ')}</span>
            </div>
          </div>
          <button onClick={handleLeave} className="text-gray-500 hover:text-red-400 text-sm transition-colors">Leave Room</button>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <div className="space-y-4">
            <RoomCode code={roomCode} />
            <div className="card space-y-3">
              <h3 className="text-white font-semibold text-sm uppercase tracking-wider">Room Settings</h3>
              {[
                ['Language', room?.language?.toUpperCase()],
                ['Game Type', room?.gameType?.replace(/_/g, ' ')],
                ['Movies', room?.totalMovies],
                ['Shuffle', room?.shuffleMode?.replace(/_/g, ' ')],
                ['Max Players', room?.maxPlayers],
              ].map(([label, value]) => (
                <div key={label} className="flex justify-between text-sm">
                  <span className="text-gray-500">{label}</span>
                  <span className="text-white font-medium">{value || '—'}</span>
                </div>
              ))}
            </div>
          </div>

          <div className="lg:col-span-2 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-white font-bold text-lg">Players ({players.length}/{room?.maxPlayers})</h2>
              <span className="text-sm text-gray-500">{readyCount}/{players.length} ready</span>
            </div>

            <div className="space-y-2">
              {players.map(player => (
                <PlayerCard key={player.id} player={player} isCurrentPlayer={player.username === username} />
              ))}
              {players.length < (room?.maxPlayers || 8) && (
                <div className="border border-dashed border-gray-800 rounded-lg p-3 text-center text-gray-600 text-sm">
                  Waiting for players... Share the room code!
                </div>
              )}
            </div>

            {error && <div className="bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm">{error}</div>}

            <div className="flex gap-3 pt-2">
              {!isHost && (
                <button onClick={handleReady}
                  className={`flex-1 py-3 rounded-xl font-bold transition-all ${currentPlayer?.isReady ? 'bg-gray-700 text-gray-300 hover:bg-gray-600' : 'bg-green-600 hover:bg-green-500 text-white'}`}>
                  {currentPlayer?.isReady ? '✓ Ready (Click to Unready)' : '○ Mark as Ready'}
                </button>
              )}
              {isHost && (
                <button onClick={handleStart} disabled={starting || players.length < 1}
                  className={`flex-1 py-3 rounded-xl font-bold transition-all ${allReady || players.length >= 1 ? 'btn-gold' : 'bg-gray-700 text-gray-500 cursor-not-allowed'}`}>
                  {starting ? '⏳ Starting...' : `🚀 Start Game${!allReady && players.length > 1 ? ' (Not all ready)' : ''}`}
                </button>
              )}
            </div>
            {isHost && players.length < 2 && (
              <p className="text-gray-600 text-xs text-center">You can start solo or wait for friends to join</p>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default RoomLobby;
