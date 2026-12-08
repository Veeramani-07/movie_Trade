import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useGame } from '../context/GameContext';

const Navbar = () => {
  const { username, clearPlayer } = useGame();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  const handleLeave = () => {
    clearPlayer();
    navigate('/');
  };

  return (
    <nav className="fixed top-0 left-0 right-0 z-50 bg-black border-b border-gray-800">
      <div className="max-w-7xl mx-auto px-4 flex items-center justify-between h-16">
        <Link to="/" className="flex items-center gap-2">
          <span className="text-red-600 text-2xl font-black tracking-tight">🎬</span>
          <span className="text-white font-black text-lg tracking-wide">TAMIL CINEMA</span>
          <span className="text-red-500 font-black text-lg">BATTLE</span>
        </Link>

        <div className="hidden md:flex items-center gap-6">
          <Link to="/" className="text-gray-400 hover:text-white transition-colors text-sm font-medium">Home</Link>
          <Link to="/create" className="text-gray-400 hover:text-white transition-colors text-sm font-medium">Create Game</Link>
          <Link to="/join" className="text-gray-400 hover:text-white transition-colors text-sm font-medium">Join Game</Link>
          <Link to="/auction" className="text-yellow-400 hover:text-yellow-300 transition-colors text-sm font-semibold">🔨 Auction</Link>
          <Link to="/explore" className="text-gray-400 hover:text-white transition-colors text-sm font-medium">Explore</Link>
          <Link to="/leaderboard" className="text-gray-400 hover:text-white transition-colors text-sm font-medium">Leaderboard</Link>
        </div>

        <div className="flex items-center gap-3">
          {username ? (
            <div className="flex items-center gap-3">
              <span className="text-yellow-400 text-sm font-semibold">👤 {username}</span>
              <button onClick={handleLeave} className="text-gray-500 hover:text-red-400 text-xs transition-colors">Leave</button>
            </div>
          ) : (
            <Link to="/create" className="btn-primary text-sm py-2 px-4">Play Now</Link>
          )}
          <button className="md:hidden text-gray-400" onClick={() => setMenuOpen(!menuOpen)}>☰</button>
        </div>
      </div>

      {menuOpen && (
        <div className="md:hidden bg-gray-900 border-t border-gray-800 px-4 py-3 flex flex-col gap-3">
          {[['/', 'Home'], ['/create', 'Create Game'], ['/join', 'Join Game'], ['/auction', '🔨 Auction'], ['/explore', 'Explore'], ['/leaderboard', 'Leaderboard']].map(([path, label]) => (
            <Link key={path} to={path} className="text-gray-300 hover:text-white py-1" onClick={() => setMenuOpen(false)}>{label}</Link>
          ))}
        </div>
      )}
    </nav>
  );
};

export default Navbar;
