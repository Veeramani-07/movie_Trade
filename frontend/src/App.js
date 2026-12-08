import React from 'react';
import { BrowserRouter, Routes, Route } from 'react-router-dom';
import { GameProvider } from './context/GameContext';
import Navbar from './components/Navbar';
import Home from './pages/Home';
import CreateGame from './pages/CreateGame';
import JoinGame from './pages/JoinGame';
import RoomLobby from './pages/RoomLobby';
import BlindRanking from './pages/BlindRanking';
import GameResults from './pages/GameResults';
import Explore from './pages/Explore';
import Leaderboard from './pages/Leaderboard';
import AuctionHome from './pages/AuctionHome';
import AuctionRoom from './pages/AuctionRoom';

function App() {
  return (
    <GameProvider>
      <BrowserRouter>
        <Navbar />
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/create" element={<CreateGame />} />
          <Route path="/join" element={<JoinGame />} />
          <Route path="/join/:roomCode" element={<JoinGame />} />
          <Route path="/room/:roomCode" element={<RoomLobby />} />
          <Route path="/game/:gameId" element={<BlindRanking />} />
          <Route path="/results/:gameId" element={<GameResults />} />
          <Route path="/explore" element={<Explore />} />
          <Route path="/leaderboard" element={<Leaderboard />} />
          <Route path="/auction" element={<AuctionHome />} />
          <Route path="/auction/:roomCode" element={<AuctionRoom />} />
          <Route path="*" element={
            <div className="min-h-screen bg-black flex items-center justify-center text-center px-4">
              <div>
                <div className="text-8xl mb-4">🎬</div>
                <h1 className="text-4xl font-black text-white mb-4">404</h1>
                <p className="text-gray-400 mb-6">Page not found</p>
                <a href="/" className="btn-primary">Go Home</a>
              </div>
            </div>
          } />
        </Routes>
      </BrowserRouter>
    </GameProvider>
  );
}

export default App;
