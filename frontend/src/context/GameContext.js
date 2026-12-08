import React, { createContext, useContext, useState, useCallback } from 'react';

const GameContext = createContext(null);

export const GameProvider = ({ children }) => {
  const [playerToken, setPlayerToken] = useState(() => sessionStorage.getItem('playerToken') || null);
  const [username, setUsername] = useState(() => sessionStorage.getItem('username') || null);
  const [currentRoom, setCurrentRoom] = useState(null);
  const [currentGame, setCurrentGame] = useState(null);
  const [isHost, setIsHost] = useState(() => sessionStorage.getItem('isHost') === 'true');

  const savePlayer = useCallback((token, name, host = false) => {
    sessionStorage.setItem('playerToken', token);
    sessionStorage.setItem('username', name);
    sessionStorage.setItem('isHost', String(host));
    setPlayerToken(token);
    setUsername(name);
    setIsHost(host);
  }, []);

  const clearPlayer = useCallback(() => {
    sessionStorage.removeItem('playerToken');
    sessionStorage.removeItem('username');
    sessionStorage.removeItem('isHost');
    setPlayerToken(null);
    setUsername(null);
    setCurrentRoom(null);
    setCurrentGame(null);
    setIsHost(false);
  }, []);

  return (
    <GameContext.Provider value={{
      playerToken, username, currentRoom, currentGame, isHost,
      setCurrentRoom, setCurrentGame, savePlayer, clearPlayer
    }}>
      {children}
    </GameContext.Provider>
  );
};

export const useGame = () => {
  const ctx = useContext(GameContext);
  if (!ctx) throw new Error('useGame must be used within GameProvider');
  return ctx;
};