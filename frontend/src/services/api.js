import axios from 'axios';

const API_BASE = process.env.REACT_APP_API_URL || 'http://localhost:8080/api';

const api = axios.create({
  baseURL: API_BASE,
 timeout: 120000,
  headers: { 'Content-Type': 'application/json' },
});

api.interceptors.request.use(config => {
  const token = sessionStorage.getItem('playerToken');
  if (token) config.headers['X-Player-Token'] = token;
  return config;
});

api.interceptors.response.use(
  res => res,
  err => {
    console.error('API Error:', err.response?.data || err.message);
    return Promise.reject(err);
  }
);

export const movieAPI = {
  getAll: (page = 0, size = 20) => api.get(`/movies?page=${page}&size=${size}`),
  getById: (id) => api.get(`/movies/${id}`),
  search: (name) => api.get(`/movies/search?name=${encodeURIComponent(name)}`),
  filter: (params) => api.get('/movies/filter', { params }),
  forGame: (params) => api.get('/movies/for-game', { params }),
  getGenres: () => api.get('/movies/genres'),
  getActors: (params) => api.get('/movies/actors', { params }),
  getDirectors: (params) => api.get('/movies/directors', { params }),
  getStats: () => api.get('/movies/stats'),
};

export const tmdbAPI = {
  search: (query, language) => api.get(`/tmdb/search?query=${encodeURIComponent(query)}${language ? `&language=${language}` : ''}`),
  getMovie: (id) => api.get(`/tmdb/movie/${id}`),
  getPopular: (language = 'ta', page = 1) => api.get(`/tmdb/popular?language=${language}&page=${page}`),
  getGenres: () => api.get('/tmdb/genres'),
  importMovie: (tmdbId) => api.post(`/tmdb/import/${tmdbId}`),
};

export const roomAPI = {
  create: (data) => api.post('/rooms/create', data),
  join: (data) => api.post('/rooms/join', data),
  getByCode: (code) => api.get(`/rooms/code/${code}`),
  getById: (id) => api.get(`/rooms/${id}`),
  getPlayers: (id) => api.get(`/rooms/${id}/players`),
  leave: () => api.post('/rooms/leave'),
  setReady: (ready) => api.post(`/rooms/ready?ready=${ready}`),
};

export const gameAPI = {
  create: (roomId) => api.post(`/games/create/${roomId}`),
  get: (gameId) => api.get(`/games/${gameId}`),
  submitRanking: (gameId, data) => api.post(`/games/${gameId}/rank`, data),
  getResults: (gameId) => api.get(`/games/${gameId}/results`),
};

const auth = (token) => ({ headers: { 'X-Auction-Token': token } });

export const auctionAPI = {
  categories: () => api.get('/auction/categories'),
  create: (data) => api.post('/auction/create', data),
  join: (data) => api.post('/auction/join', data),
  get: (code) => api.get(`/auction/${code}`),
  getState: (code) => api.get(`/auction/${code}/state`),
  start: (code, token) => api.post(`/auction/${code}/start`, {}, auth(token)),
  bid: (code, token, amount) => api.post(`/auction/${code}/bid`, { amount }, auth(token)),
  pause: (code, token) => api.post(`/auction/${code}/pause`, {}, auth(token)),
  rejoin: (data) => api.post('/auction/rejoin', data),
  react: (code, token, emoji) => api.post(`/auction/${code}/react`, { emoji }, auth(token)),
  chat: (code, token, text, gif) => api.post(`/auction/${code}/chat`, { text, gif }, auth(token)),
  chatHistory: (code, token) => api.get(`/auction/${code}/chat`, auth(token)),
  // who bought what, no points. format = csv (Excel) or text
  results: (code, token, format) => api.get(`/auction/${code}/results`, {
    params: { format }, headers: { 'X-Auction-Token': token }, responseType: 'text', transformResponse: [d => d],
  }),
  nextLevel: (code, token) => api.post(`/auction/${code}/next-level`, {}, auth(token)),
};

export const leaderboardAPI = {
  getGlobal: () => api.get('/leaderboard'),
  getRoom: (roomId) => api.get(`/leaderboard/room/${roomId}`),
};

export default api;
