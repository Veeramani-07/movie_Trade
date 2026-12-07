import React, { useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { roomAPI } from '../services/api';
import { useGame } from '../context/GameContext';

const JoinGame = () => {
  const { roomCode: paramCode } = useParams();
  const navigate = useNavigate();
  const { savePlayer } = useGame();

  const [username, setUsername] = useState('');
  const [roomCode, setRoomCode] = useState(paramCode || '');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const handleJoin = async () => {
    if (!username.trim()) { setError('Please enter your username'); return; }
    if (!roomCode.trim()) { setError('Please enter a room code'); return; }
    setLoading(true);
    setError('');
    try {
      const r = await roomAPI.join({ username: username.trim(), roomCode: roomCode.trim().toUpperCase() });
      savePlayer(r.data.playerToken, username.trim(), false);
      navigate(`/room/${r.data.roomCode}`);
    } catch (e) {
      setError(e.response?.data?.error || 'Failed to join room. Check the room code.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-black pt-20 flex items-center justify-center px-4">
      <div className="w-full max-w-md">
        <div className="text-center mb-8">
          <div className="text-6xl mb-4">🔗</div>
          <h1 className="text-3xl font-black text-white mb-2">Join a Room</h1>
          <p className="text-gray-500">Enter the room code shared by your friend</p>
        </div>

        <div className="card space-y-4">
          <div>
            <label className="text-gray-400 text-sm mb-2 block">Your Username</label>
            <input
              className="input-field text-lg"
              placeholder="Enter your name"
              value={username}
              onChange={e => setUsername(e.target.value)}
              onKeyDown={e => e.key === 'Enter' && handleJoin()}
            />
          </div>
          <div>
            <label className="text-gray-400 text-sm mb-2 block">Room Code</label>
            <input
              className="input-field text-2xl font-black tracking-widest text-center uppercase"
              placeholder="ABC123"
              value={roomCode}
              maxLength={6}
              onChange={e => setRoomCode(e.target.value.toUpperCase())}
              onKeyDown={e => e.key === 'Enter' && handleJoin()}
            />
          </div>

          {error && (
            <div className="bg-red-900/30 border border-red-700 text-red-400 p-3 rounded-lg text-sm">{error}</div>
          )}

          <button onClick={handleJoin} disabled={loading} className="btn-primary w-full text-lg py-4">
            {loading ? '⏳ Joining...' : '🚀 Join Room'}
          </button>

          <div className="text-center">
            <span className="text-gray-600 text-sm">Don't have a code? </span>
            <button onClick={() => navigate('/create')} className="text-red-400 hover:text-red-300 text-sm font-semibold">
              Create a Room
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};

export default JoinGame;
