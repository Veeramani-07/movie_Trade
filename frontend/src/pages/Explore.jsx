import React, { useState, useEffect } from 'react';
import { movieAPI } from '../services/api';
import MovieGrid from '../components/MovieGrid';
import GenreCard from '../components/GenreCard';
import LoadingSpinner from '../components/LoadingSpinner';

const LANGUAGES = [
  { code: 'ta', label: 'Tamil' }, { code: 'te', label: 'Telugu' },
  { code: 'ml', label: 'Malayalam' }, { code: 'kn', label: 'Kannada' },
  { code: 'hi', label: 'Hindi' },
];

const PAGE_SIZE = 24;

const Explore = () => {
  const [movies, setMovies] = useState([]);
  const [genres, setGenres] = useState([]);
  const [loading, setLoading] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedLanguage, setSelectedLanguage] = useState('ta');
  const [selectedGenre, setSelectedGenre] = useState(null);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(true);

  useEffect(() => {
    movieAPI.getGenres().then(r => setGenres(r.data)).catch(() => {});
    fetchMovies(true);
  }, [selectedLanguage, selectedGenre]); // eslint-disable-line react-hooks/exhaustive-deps

  const fetchMovies = async (reset = false) => {
    setLoading(true);
    try {
      const currentPage = reset ? 0 : page;
      const r = await movieAPI.filter({
        language: selectedLanguage,
        genreId: selectedGenre?.id,
        page: currentPage,
        size: PAGE_SIZE,
      });
      const newMovies = r.data.content || r.data || [];
      setMovies(reset ? newMovies : prev => [...prev, ...newMovies]);

      // Spring Page 'last' flag irundha adha use pannu.
      // Illana, movies vandha varaikkum Load More kaattu.
      const isLast = r.data.last !== undefined ? r.data.last : newMovies.length === 0;
      setHasMore(!isLast && newMovies.length > 0);

      if (reset) setPage(1); else setPage(p => p + 1);
    } catch {
      if (reset) setMovies([]);
      setHasMore(false);
    } finally {
      setLoading(false);
    }
  };

  const handleSearch = async () => {
    if (!searchQuery.trim()) { fetchMovies(true); return; }
    setLoading(true);
    try {
      const r = await movieAPI.search(searchQuery);
      setMovies(r.data);
      setHasMore(false);
    } catch { setMovies([]); }
    finally { setLoading(false); }
  };

  return (
    <div className="min-h-screen bg-black pt-20 pb-10 px-4">
      <div className="max-w-7xl mx-auto">
        <h1 className="text-3xl font-black text-white mb-2">Explore Movies</h1>
        <p className="text-gray-500 mb-6">Browse Tamil and Indian cinema</p>

        {/* Search */}
        <div className="flex gap-3 mb-6">
          <input
            className="input-field flex-1"
            placeholder="Search movies..."
            value={searchQuery}
            onChange={e => setSearchQuery(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && handleSearch()}
          />
          <button onClick={handleSearch} className="btn-primary px-6">Search</button>
          {searchQuery && (
            <button onClick={() => { setSearchQuery(''); fetchMovies(true); }} className="btn-secondary px-4">
              Clear
            </button>
          )}
        </div>

        {/* Language Filter */}
        <div className="flex gap-2 mb-4 overflow-x-auto pb-2">
          {LANGUAGES.map(lang => (
            <button key={lang.code} onClick={() => { setSelectedLanguage(lang.code); setPage(0); }}
              className={`px-4 py-2 rounded-full text-sm font-semibold whitespace-nowrap transition-all
                ${selectedLanguage === lang.code ? 'bg-red-600 text-white' : 'bg-gray-800 text-gray-400 hover:bg-gray-700'}`}>
              {lang.label}
            </button>
          ))}
        </div>

        {/* Genre Filter */}
        <div className="flex flex-wrap gap-2 mb-6">
          <button onClick={() => setSelectedGenre(null)}
            className={`px-3 py-1 rounded-full text-xs font-semibold transition-all
              ${!selectedGenre ? 'bg-red-600 text-white' : 'bg-gray-800 text-gray-400 hover:bg-gray-700'}`}>
            All Genres
          </button>
          {genres.slice(0, 20).map(genre => (
            <GenreCard key={genre.id} genre={genre}
              selected={selectedGenre?.id === genre.id}
              onClick={g => setSelectedGenre(selectedGenre?.id === g.id ? null : g)} />
          ))}
        </div>

        {loading && movies.length === 0 ? (
          <LoadingSpinner message="Loading movies..." />
        ) : (
          <>
            <MovieGrid movies={movies} />
            {hasMore && !loading && (
              <div className="text-center mt-8">
                <button onClick={() => fetchMovies(false)} className="btn-secondary px-8">Load More</button>
              </div>
            )}
            {loading && movies.length > 0 && (
              <div className="text-center mt-4"><LoadingSpinner message="Loading more..." /></div>
            )}
          </>
        )}
      </div>
    </div>
  );
};

export default Explore;