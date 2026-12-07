import React from 'react';

const IMAGE_BASE = 'https://image.tmdb.org/t/p/w500';

const MovieCard = ({ movie, onClick, selected, showRank, rank }) => {
  const poster = movie.posterPath
    ? (movie.posterPath.startsWith('http') ? movie.posterPath : `${IMAGE_BASE}${movie.posterPath}`)
    : null;

  return (
    <div
      onClick={() => onClick && onClick(movie)}
      className={`relative rounded-xl overflow-hidden cursor-pointer transition-all duration-300 group
        ${selected ? 'ring-2 ring-red-500 scale-105' : 'hover:scale-105 hover:ring-1 hover:ring-gray-600'}
        ${onClick ? 'cursor-pointer' : ''}`}
    >
      <div className="aspect-[2/3] bg-gray-800 relative">
        {poster ? (
          <img src={poster} alt={movie.title} className="w-full h-full object-cover" loading="lazy" />
        ) : (
          <div className="w-full h-full flex items-center justify-center bg-gray-800">
            <span className="text-4xl">🎬</span>
          </div>
        )}
        <div className="absolute inset-0 bg-gradient-to-t from-black/90 via-transparent to-transparent opacity-0 group-hover:opacity-100 transition-opacity" />
        {showRank && rank && (
          <div className="absolute top-2 left-2 bg-red-600 text-white text-xs font-bold w-7 h-7 rounded-full flex items-center justify-center">
            #{rank}
          </div>
        )}
        {selected && (
          <div className="absolute top-2 right-2 bg-green-500 text-white text-xs font-bold w-6 h-6 rounded-full flex items-center justify-center">✓</div>
        )}
        {movie.rating && (
          <div className="absolute bottom-2 right-2 bg-black/80 text-yellow-400 text-xs font-bold px-2 py-1 rounded-full flex items-center gap-1">
            ⭐ {movie.rating?.toFixed(1)}
          </div>
        )}
      </div>
      <div className="p-2 bg-gray-900">
        <p className="text-white text-xs font-semibold truncate">{movie.title}</p>
        <p className="text-gray-500 text-xs">{movie.releaseDate ? new Date(movie.releaseDate).getFullYear() : ''}</p>
      </div>
    </div>
  );
};

export default MovieCard;
