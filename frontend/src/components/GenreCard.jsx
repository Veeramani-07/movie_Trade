import React from 'react';

const GenreCard = ({ genre, selected, onClick }) => (
  <button
    onClick={() => onClick(genre)}
    className={`px-4 py-2 rounded-full text-sm font-semibold border transition-all duration-200
      ${selected
        ? 'bg-red-600 border-red-600 text-white'
        : 'bg-transparent border-gray-700 text-gray-400 hover:border-red-500 hover:text-white'}`}
  >
    {genre.name}
  </button>
);

export default GenreCard;
