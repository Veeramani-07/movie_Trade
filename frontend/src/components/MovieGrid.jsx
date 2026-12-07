import React from 'react';
import MovieCard from './MovieCard';

const MovieGrid = ({ movies, onMovieClick, selectedMovieId }) => {
  if (!movies || movies.length === 0) {
    return (
      <div className="text-center py-16 text-gray-500">
        <div className="text-5xl mb-4">🎬</div>
        <p className="text-lg">No movies found</p>
        <p className="text-sm mt-2">Try adjusting your filters</p>
      </div>
    );
  }

  return (
    <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
      {movies.map(movie => (
        <MovieCard
          key={movie.id || movie.tmdbId}
          movie={movie}
          onClick={onMovieClick}
          selected={selectedMovieId === (movie.id || movie.tmdbId)}
        />
      ))}
    </div>
  );
};

export default MovieGrid;
