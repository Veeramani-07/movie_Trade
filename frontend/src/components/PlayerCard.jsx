import React from 'react';

const PlayerCard = ({ player, isCurrentPlayer }) => (
  <div className={`flex items-center gap-3 p-3 rounded-lg border transition-all
    ${isCurrentPlayer ? 'border-red-500 bg-red-900/20' : 'border-gray-800 bg-gray-900'}`}>
    <div className={`w-10 h-10 rounded-full flex items-center justify-center font-bold text-sm
      ${player.isHost ? 'bg-yellow-500 text-black' : 'bg-gray-700 text-white'}`}>
      {player.username?.charAt(0).toUpperCase()}
    </div>
    <div className="flex-1 min-w-0">
      <div className="flex items-center gap-2">
        <span className="text-white font-semibold text-sm truncate">{player.username}</span>
        {player.isHost && <span className="text-yellow-400 text-xs">👑 Host</span>}
        {isCurrentPlayer && <span className="text-blue-400 text-xs">(You)</span>}
      </div>
      <div className="flex items-center gap-2 mt-1">
        <span className={`text-xs font-medium ${player.isReady ? 'text-green-400' : 'text-gray-500'}`}>
          {player.isReady ? '✓ Ready' : '○ Not Ready'}
        </span>
        {player.completionStatus === 'COMPLETED' && (
          <span className="text-xs text-yellow-400">🏆 Done</span>
        )}
        {!player.isConnected && <span className="text-xs text-red-400">Disconnected</span>}
      </div>
    </div>
    {player.score > 0 && (
      <span className="text-yellow-400 font-bold text-sm">{player.score}pts</span>
    )}
  </div>
);

export default PlayerCard;
