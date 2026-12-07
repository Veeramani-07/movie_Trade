import React, { useState } from 'react';

const RoomCode = ({ code }) => {
  const [copied, setCopied] = useState(false);
  const link = `${window.location.origin}/join/${code}`;

  const copyLink = () => {
    navigator.clipboard.writeText(link).then(() => {
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    });
  };

  return (
    <div className="bg-gray-900 border border-gray-700 rounded-xl p-4">
      <p className="text-gray-400 text-xs mb-2 uppercase tracking-wider">Room Code</p>
      <div className="flex items-center gap-3 mb-3">
        <span className="text-3xl font-black text-white tracking-widest">{code}</span>
      </div>
      <div className="flex gap-2">
        <input
          readOnly
          value={link}
          className="flex-1 bg-gray-800 text-gray-400 text-xs px-3 py-2 rounded-lg border border-gray-700 truncate"
        />
        <button
          onClick={copyLink}
          className={`px-4 py-2 rounded-lg text-xs font-bold transition-all ${copied ? 'bg-green-600 text-white' : 'bg-red-600 hover:bg-red-700 text-white'}`}
        >
          {copied ? '✓ Copied!' : 'Copy'}
        </button>
      </div>
    </div>
  );
};

export default RoomCode;
