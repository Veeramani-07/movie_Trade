# 🎬 Tamil Cinema Battle

A full-stack multiplayer Tamil cinema movie ranking and battle platform.

**Stack:** React.js + Spring Boot + MySQL + TMDB API + WebSocket

---

## 🚀 Quick Start

### Prerequisites
- Java 17+
- Node.js 18+
- MySQL 8+
- Maven 3.8+
- TMDB API credentials (https://www.themoviedb.org/settings/api)

---

## ⚙️ Step 1 — MySQL Setup

Open MySQL and run:
```sql
CREATE DATABASE tamil_cinema_battle CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

---

## ⚙️ Step 2 — Backend Setup

### Set Environment Variables (Windows CMD)
```cmd
set TMDB_API_KEY=your_v3_api_key
set TMDB_ACCESS_TOKEN=your_v4_access_token
set DB_USERNAME=root
set DB_PASSWORD=your_mysql_password
```

### Or edit `backend/start.bat` with your credentials, then run:
```cmd
cd backend
start.bat
```

### Or run directly with Maven:
```cmd
cd backend
mvn spring-boot:run -DTMDB_API_KEY=your_key -DTMDB_ACCESS_TOKEN=your_token -DDB_USERNAME=root -DDB_PASSWORD=yourpass
```

Backend starts at: **http://localhost:8080**

---

## ⚙️ Step 3 — Frontend Setup

```cmd
cd frontend
npm install
npm start
```

Frontend starts at: **http://localhost:3000**

---

## 🔑 TMDB API Credentials

1. Go to https://www.themoviedb.org/settings/api
2. Create an account and request API access
3. Copy your **API Key (v3)** → set as `TMDB_API_KEY`
4. Copy your **Read Access Token (v4)** → set as `TMDB_ACCESS_TOKEN`

---

## 📁 Project Structure

```
movie_Trade/
├── backend/                    # Spring Boot application
│   ├── src/main/java/com/tamilcinema/
│   │   ├── config/             # Security, WebSocket, CORS, DataInitializer
│   │   ├── controller/         # REST API controllers
│   │   ├── service/            # Business logic
│   │   ├── repository/         # JPA repositories
│   │   ├── entity/             # JPA entities
│   │   ├── dto/                # Request/Response DTOs
│   │   ├── websocket/          # WebSocket STOMP controller
│   │   └── exception/          # Global exception handler
│   ├── src/main/resources/
│   │   └── application.properties
│   └── pom.xml
│
└── frontend/                   # React application
    ├── src/
    │   ├── pages/              # Home, CreateGame, JoinGame, RoomLobby, BlindRanking, GameResults, Explore, Leaderboard
    │   ├── components/         # Navbar, MovieCard, MovieGrid, GenreCard, PlayerCard, RoomCode, LoadingSpinner, ErrorMessage
    │   ├── services/           # api.js (Axios), websocket.js (STOMP)
    │   └── context/            # GameContext (player state)
    └── .env
```

---

## 🎮 Features

| Feature | Status |
|---|---|
| 50 Genres | ✅ |
| 6 Cinema Languages | ✅ |
| 10 Actor Categories | ✅ |
| 10 Director Categories | ✅ |
| 10 Technical Categories | ✅ |
| Budget Filter (₹) | ✅ |
| 10 Shuffle Modes | ✅ |
| Multiplayer Rooms | ✅ |
| Shareable Room Links | ✅ |
| Real-time WebSocket | ✅ |
| Blind Ranking Game | ✅ |
| TMDB API Integration | ✅ |
| Admin Panel API | ✅ |
| MySQL Persistence | ✅ |
| Responsive UI | ✅ |

---

## 🌐 API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | /api/movies | List movies |
| GET | /api/movies/search?name= | Search movies |
| GET | /api/movies/genres | All 50 genres |
| GET | /api/tmdb/popular?language=ta | Popular Tamil movies |
| POST | /api/rooms/create | Create room |
| POST | /api/rooms/join | Join room |
| GET | /api/rooms/code/{code} | Get room by code |
| POST | /api/games/create/{roomId} | Start game |
| POST | /api/games/{gameId}/rank | Submit ranking |
| GET | /api/games/{gameId}/results | Get results |
| GET | /api/leaderboard | Global stats |

---

## 🔌 WebSocket Events

Connect to: `ws://localhost:8080/ws`

| Event | Topic |
|---|---|
| PLAYER_JOINED | /topic/room/{roomCode} |
| PLAYER_READY | /topic/room/{roomCode} |
| PLAYER_LEFT | /topic/room/{roomCode} |
| GAME_STARTED | /topic/game/{gameId} |
| RANKING_SUBMITTED | /topic/game/{gameId} |
| GAME_COMPLETED | /topic/game/{gameId} |

---

## 🛡️ Security Notes

- TMDB credentials are **never** exposed in frontend code
- All credentials loaded from environment variables
- Player tokens are UUID-based session tokens
- CORS configured for localhost:3000 and localhost:5173
- Input validation on all API endpoints

---

## 🔧 Admin API

```
POST /api/admin/movies/import/{tmdbId}   - Import movie from TMDB
PUT  /api/admin/movies/{id}/budget       - Update movie budget (verified)
POST /api/admin/actors                   - Add actor
POST /api/admin/directors                - Add director
POST /api/admin/movies/fetch-tamil       - Bulk fetch Tamil movies from TMDB
```

---

## 📝 Notes

- On first startup, 50 genres and 10 technical categories are auto-seeded
- Tamil movies are fetched from TMDB on demand when filters are applied
- Budget data for Tamil movies can be manually verified via Admin API
- All multiplayer game sessions use server-side random seed for consistent movie order
