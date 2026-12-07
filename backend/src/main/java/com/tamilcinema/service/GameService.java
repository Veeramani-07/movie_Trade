package com.tamilcinema.service;

import com.tamilcinema.dto.*;
import com.tamilcinema.entity.*;
import com.tamilcinema.exception.ResourceNotFoundException;
import com.tamilcinema.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class GameService {

    private final GameRepository gameRepository;
    private final RoomRepository roomRepository;
    private final MovieRepository movieRepository;
    private final RankingRepository rankingRepository;
    private final GameResultRepository gameResultRepository;
    private final PlayerRepository playerRepository;
    private final MovieService movieService;
    private final ShuffleService shuffleService;

    public GameService(GameRepository gameRepository, RoomRepository roomRepository,
                       MovieRepository movieRepository, RankingRepository rankingRepository,
                       GameResultRepository gameResultRepository, PlayerRepository playerRepository,
                       MovieService movieService, ShuffleService shuffleService) {
        this.gameRepository = gameRepository; this.roomRepository = roomRepository;
        this.movieRepository = movieRepository; this.rankingRepository = rankingRepository;
        this.gameResultRepository = gameResultRepository; this.playerRepository = playerRepository;
        this.movieService = movieService; this.shuffleService = shuffleService;
    }

    @Transactional
    public GameResponse createGame(Long roomId, String hostToken) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));

        Player host = playerRepository.findByPlayerToken(hostToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));

        if (!Boolean.TRUE.equals(host.getIsHost())) {
            throw new IllegalStateException("Only host can start the game");
        }

        room.setRoomStatus(Room.RoomStatus.PLAYING);
        roomRepository.save(room);

        Game game = new Game();
        game.setRoom(room);
        game.setGameType(Game.GameType.valueOf(room.getGameType()));
        game.setLanguage(room.getLanguage());
        game.setGenreIds(room.getGenreIds());
        game.setMinBudget(room.getMinBudget());
        game.setMaxBudget(room.getMaxBudget());
        game.setTotalMovies(room.getTotalMovies());
        game.setShuffleMode(room.getShuffleMode());
        game.setRandomSeed(System.currentTimeMillis());
        game.setGameStatus(Game.GameStatus.ACTIVE);
        game.setStartedAt(LocalDateTime.now());
        game = gameRepository.save(game);

        Long genreId = null;
        if (room.getGenreIds() != null && !room.getGenreIds().isEmpty()) {
            try { genreId = Long.parseLong(room.getGenreIds().split(",")[0]); } catch (Exception ignored) {}
        }

        List<MovieResponse> movies = movieService.getMoviesForGame(
                room.getLanguage(), genreId, room.getMinBudget(), room.getMaxBudget(),
                Boolean.TRUE.equals(room.getIncludeUnknownBudget()));

        List<MovieResponse> shuffled = shuffleService.shuffle(movies, room.getShuffleMode(),
                game.getRandomSeed(), room.getTotalMovies());

        final Game savedGame = game;
        List<GameMovie> gameMovies = new ArrayList<>();
        for (int i = 0; i < shuffled.size(); i++) {
            MovieResponse mr = shuffled.get(i);
            Movie movie = movieRepository.findById(mr.getId() != null ? mr.getId() : 0L)
                    .orElseGet(() -> {
                        if (mr.getTmdbId() != null) return movieService.importMovieDetails(mr.getTmdbId());
                        return null;
                    });
            if (movie != null) {
                GameMovie gm = new GameMovie();
                gm.setGame(savedGame);
                gm.setMovie(movie);
                gm.setSequenceOrder(i + 1);
                gameMovies.add(gm);
            }
        }
        game.setGameMovies(gameMovies);
        gameRepository.save(game);

        return buildGameResponse(game, shuffled);
    }

    public GameResponse getGame(Long gameId) {
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new ResourceNotFoundException("Game not found"));
        List<MovieResponse> movies = game.getGameMovies().stream()
                .sorted(Comparator.comparingInt(GameMovie::getSequenceOrder))
                .map(gm -> movieService.toResponse(gm.getMovie()))
                .collect(Collectors.toList());
        return buildGameResponse(game, movies);
    }

    @Transactional
    public void submitRanking(Long gameId, RankingRequest request) {
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new ResourceNotFoundException("Game not found"));

        Player player = playerRepository.findByPlayerToken(request.getPlayerToken())
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));

        Movie movie = movieRepository.findById(request.getMovieId())
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found"));

        if (rankingRepository.existsByGameIdAndPlayerIdAndRankPosition(gameId, player.getId(), request.getRankPosition())) {
            throw new IllegalStateException("Rank position " + request.getRankPosition() + " already taken");
        }

        if (rankingRepository.existsByGameIdAndPlayerIdAndMovieId(gameId, player.getId(), movie.getId())) {
            throw new IllegalStateException("Movie already ranked");
        }

        Ranking ranking = new Ranking();
        ranking.setGame(game);
        ranking.setPlayer(player);
        ranking.setMovie(movie);
        ranking.setRankPosition(request.getRankPosition());
        rankingRepository.save(ranking);

        long ranked = rankingRepository.countByGameIdAndPlayerId(gameId, player.getId());
        if (ranked >= game.getTotalMovies()) {
            player.setCompletionStatus(Player.CompletionStatus.COMPLETED);
            playerRepository.save(player);
        } else {
            player.setCompletionStatus(Player.CompletionStatus.IN_PROGRESS);
            playerRepository.save(player);
        }
    }

    @Transactional
    public List<GameResultResponse> getResults(Long gameId) {
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new ResourceNotFoundException("Game not found"));

        List<Player> players = playerRepository.findByRoomId(game.getRoom().getId());
        List<GameResultResponse> results = new ArrayList<>();

        for (Player player : players) {
            List<Ranking> rankings = rankingRepository.findByGameIdAndPlayerId(gameId, player.getId());
            if (rankings.isEmpty()) continue;

            List<GameResultResponse.RankingDetail> details = rankings.stream()
                    .sorted(Comparator.comparingInt(Ranking::getRankPosition))
                    .map(r -> new GameResultResponse.RankingDetail(
                            r.getRankPosition(), r.getMovie().getTitle(),
                            r.getMovie().getPosterPath(), r.getMovie().getId()))
                    .collect(Collectors.toList());

            int score = calculateScore(rankings, game.getTotalMovies());
            GameResultResponse result = new GameResultResponse();
            result.setPlayerId(player.getId());
            result.setUsername(player.getUsername());
            result.setFinalScore(score);
            result.setCompletionTimeMs(player.getCompletionTimeMs());
            result.setRankings(details);
            results.add(result);
        }

        results.sort(Comparator.comparingInt(GameResultResponse::getFinalScore).reversed());
        for (int i = 0; i < results.size(); i++) {
            results.get(i).setRank(i + 1);
            results.get(i).setIsWinner(i == 0);
        }

        return results;
    }

    private int calculateScore(List<Ranking> rankings, int totalMovies) {
        return rankings.size() * 10;
    }

    private GameResponse buildGameResponse(Game game, List<MovieResponse> movies) {
        GameResponse response = new GameResponse();
        response.setId(game.getId());
        response.setGameType(game.getGameType().name());
        response.setGameStatus(game.getGameStatus().name());
        response.setTotalMovies(game.getTotalMovies());
        response.setShuffleMode(game.getShuffleMode());
        response.setMovies(movies);
        response.setRoomId(game.getRoom().getId());
        response.setRoomCode(game.getRoom().getRoomCode());
        return response;
    }

    public long getTotalGamesPlayed() {
        return gameRepository.count();
    }

    public Long getLatestGameIdForRoom(Long roomId) {
        return gameRepository.findByRoomId(roomId).stream()
                .max(Comparator.comparingLong(Game::getId))
                .map(Game::getId)
                .orElseThrow(() -> new ResourceNotFoundException("No game found for room"));
    }
}
