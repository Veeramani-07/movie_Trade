package com.tamilcinema.service;

import com.tamilcinema.dto.MovieResponse;
import com.tamilcinema.entity.*;
import com.tamilcinema.exception.ResourceNotFoundException;
import com.tamilcinema.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class AuctionService {

    private final AuctionRoomRepository auctionRoomRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final AuctionBidRepository auctionBidRepository;
    private final MovieService movieService;
    private final GenreRepository genreRepository;

    // In-memory auction state per roomCode
    private final Map<String, AuctionState> auctionStates = new ConcurrentHashMap<>();

    public AuctionService(AuctionRoomRepository auctionRoomRepository,
                          AuctionPlayerRepository auctionPlayerRepository,
                          AuctionBidRepository auctionBidRepository,
                          MovieService movieService,
                          GenreRepository genreRepository) {
        this.auctionRoomRepository = auctionRoomRepository;
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.auctionBidRepository = auctionBidRepository;
        this.movieService = movieService;
        this.genreRepository = genreRepository;
    }

    // ── DTOs ──────────────────────────────────────────────────────────────────

    public static class AuctionRoomResponse {
        public Long id; public String roomCode; public String roomName;
        public Long budgetPerPlayer; public Integer totalMovies;
        public Integer bidDurationSeconds; public String status;
        public String language; public Integer maxPlayers;
        public List<AuctionPlayerResponse> players;
        public String playerToken; public Boolean isHost;
    }

    public static class AuctionPlayerResponse {
        public Long id; public String username; public Long remainingBudget;
        public Boolean isHost; public List<WonMovieDto> wonMovies;
    }

    public static class WonMovieDto {
        public Long movieId; public String title; public String posterPath; public Long bidAmount;
    }

    public static class AuctionStateDto {
        public String roomCode; public String phase; // WAITING, BIDDING, SOLD, COMPLETED
        public MovieResponse currentMovie; public Integer currentSlot; public Integer totalSlots;
        public Long currentHighestBid; public String currentHighestBidder;
        public Long timeRemainingMs; public List<AuctionPlayerResponse> players;
        public List<SoldMovieDto> soldMovies;
    }

    public static class SoldMovieDto {
        public String title; public String posterPath; public String winner; public Long amount; public Integer slot;
    }

    public static class CreateAuctionRequest {
        public String username; public String roomName; public String language;
        public String genreIds; public Integer totalMovies; public Long budgetPerPlayer;
        public Integer bidDurationSeconds; public Integer maxPlayers;
    }

    public static class JoinAuctionRequest {
        public String username; public String roomCode;
    }

    // ── In-memory state ───────────────────────────────────────────────────────

    public static class AuctionState {
        public String phase = "WAITING"; // WAITING, BIDDING, SOLD, COMPLETED
        public List<MovieResponse> movies = new ArrayList<>();
        public int currentSlot = 0;
        public long currentHighestBid = 0;
        public String currentHighestBidder = null;
        public String currentHighestBidderToken = null;
        public long bidDeadlineMs = 0;
        public List<SoldMovieDto> soldMovies = new ArrayList<>();
        public int bidDurationSeconds = 30;
    }

    // ── Room management ───────────────────────────────────────────────────────

    @Transactional
    public AuctionRoomResponse createRoom(CreateAuctionRequest req) {
        AuctionRoom room = new AuctionRoom();
        room.setRoomCode(generateCode());
        room.setRoomName(req.roomName);
        room.setLanguage(req.language != null ? req.language : "ta");
        room.setGenreIds(req.genreIds);
        room.setTotalMovies(req.totalMovies != null ? req.totalMovies : 10);
        room.setBudgetPerPlayer(req.budgetPerPlayer != null ? req.budgetPerPlayer : 1000L);
        room.setBidDurationSeconds(req.bidDurationSeconds != null ? req.bidDurationSeconds : 30);
        room.setMaxPlayers(req.maxPlayers != null ? req.maxPlayers : 8);

        String hostToken = UUID.randomUUID().toString();
        room.setHostPlayerToken(hostToken);
        room = auctionRoomRepository.save(room);

        AuctionPlayer host = new AuctionPlayer();
        host.setUsername(req.username);
        host.setPlayerToken(hostToken);
        host.setAuctionRoom(room);
        host.setIsHost(true);
        host.setRemainingBudget(room.getBudgetPerPlayer());
        auctionPlayerRepository.save(host);

        return buildRoomResponse(room, hostToken, true);
    }

    @Transactional
    public AuctionRoomResponse joinRoom(JoinAuctionRequest req) {
        AuctionRoom room = auctionRoomRepository.findByRoomCode(req.roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Auction room not found"));
        if (room.getStatus() != AuctionRoom.AuctionStatus.WAITING)
            throw new IllegalStateException("Auction has already started");
        if (auctionPlayerRepository.countByAuctionRoomId(room.getId()) >= room.getMaxPlayers())
            throw new IllegalStateException("Room is full");

        String token = UUID.randomUUID().toString();
        AuctionPlayer player = new AuctionPlayer();
        player.setUsername(req.username);
        player.setPlayerToken(token);
        player.setAuctionRoom(room);
        player.setIsHost(false);
        player.setRemainingBudget(room.getBudgetPerPlayer());
        auctionPlayerRepository.save(player);

        return buildRoomResponse(room, token, false);
    }

    public AuctionRoomResponse getRoomByCode(String code) {
        AuctionRoom room = auctionRoomRepository.findByRoomCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Auction room not found"));
        return buildRoomResponse(room, null, false);
    }

    // ── Auction flow ──────────────────────────────────────────────────────────

    @Transactional
    public AuctionStateDto startAuction(String roomCode, String hostToken) {
        AuctionRoom room = auctionRoomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));

        AuctionPlayer host = auctionPlayerRepository.findByPlayerToken(hostToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!Boolean.TRUE.equals(host.getIsHost()))
            throw new IllegalStateException("Only host can start the auction");

        room.setStatus(AuctionRoom.AuctionStatus.ACTIVE);
        auctionRoomRepository.save(room);

        // Load movies
        Long genreId = null;
        if (room.getGenreIds() != null && !room.getGenreIds().isEmpty()) {
            try { genreId = Long.parseLong(room.getGenreIds().split(",")[0]); } catch (Exception ignored) {}
        }
        List<MovieResponse> movies = movieService.getMoviesForGame(room.getLanguage(), genreId, null, null, true);
        Collections.shuffle(movies, new Random(System.currentTimeMillis()));
        if (movies.size() > room.getTotalMovies()) movies = movies.subList(0, room.getTotalMovies());

        AuctionState state = new AuctionState();
        state.movies = movies;
        state.bidDurationSeconds = room.getBidDurationSeconds();
        state.phase = "BIDDING";
        state.currentSlot = 0;
        state.currentHighestBid = 0;
        state.bidDeadlineMs = System.currentTimeMillis() + (room.getBidDurationSeconds() * 1000L);
        auctionStates.put(roomCode, state);

        return buildStateDto(roomCode, room);
    }

    public AuctionStateDto placeBid(String roomCode, String playerToken, Long amount) {
        AuctionRoom room = auctionRoomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));
        AuctionState state = auctionStates.get(roomCode);
        if (state == null || !"BIDDING".equals(state.phase))
            throw new IllegalStateException("No active bidding round");

        AuctionPlayer player = auctionPlayerRepository.findByPlayerToken(playerToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));

        if (amount <= state.currentHighestBid)
            throw new IllegalStateException("Bid must be higher than current bid of " + state.currentHighestBid);
        if (amount > player.getRemainingBudget())
            throw new IllegalStateException("Insufficient budget");
        if (System.currentTimeMillis() > state.bidDeadlineMs)
            throw new IllegalStateException("Bidding time has expired");

        state.currentHighestBid = amount;
        state.currentHighestBidder = player.getUsername();
        state.currentHighestBidderToken = playerToken;
        // Extend timer by 5s on each bid (like real auctions)
        state.bidDeadlineMs = Math.max(state.bidDeadlineMs, System.currentTimeMillis() + 5000L);

        return buildStateDto(roomCode, room);
    }

    @Transactional
    public AuctionStateDto soldMovie(String roomCode) {
        AuctionRoom room = auctionRoomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));
        AuctionState state = auctionStates.get(roomCode);
        if (state == null) throw new IllegalStateException("No auction state found");

        MovieResponse currentMovie = state.movies.get(state.currentSlot);

        // Save winning bid if someone bid
        if (state.currentHighestBidder != null) {
            AuctionPlayer winner = auctionPlayerRepository.findByPlayerToken(state.currentHighestBidderToken)
                    .orElse(null);
            if (winner != null) {
                winner.setRemainingBudget(winner.getRemainingBudget() - state.currentHighestBid);
                auctionPlayerRepository.save(winner);

                Movie movie = null;
                if (currentMovie.getId() != null) {
                    movie = movieService.findById(currentMovie.getId()).orElse(null);
                }
                if (movie == null && currentMovie.getTmdbId() != null) {
                    movie = movieService.importMovieDetails(currentMovie.getTmdbId());
                }
                if (movie != null) {
                    AuctionBid bid = new AuctionBid();
                    bid.setAuctionRoom(room);
                    bid.setMovie(movie);
                    bid.setWinner(winner);
                    bid.setWinningBid(state.currentHighestBid);
                    bid.setMovieSlot(state.currentSlot + 1);
                    bid.setSoldAt(LocalDateTime.now());
                    auctionBidRepository.save(bid);
                }

                SoldMovieDto sold = new SoldMovieDto();
                sold.title = currentMovie.getTitle();
                sold.posterPath = currentMovie.getPosterPath();
                sold.winner = winner.getUsername();
                sold.amount = state.currentHighestBid;
                sold.slot = state.currentSlot + 1;
                state.soldMovies.add(sold);
            }
        } else {
            // Unsold
            SoldMovieDto unsold = new SoldMovieDto();
            unsold.title = currentMovie.getTitle();
            unsold.posterPath = currentMovie.getPosterPath();
            unsold.winner = "UNSOLD";
            unsold.amount = 0L;
            unsold.slot = state.currentSlot + 1;
            state.soldMovies.add(unsold);
        }

        // Move to next movie or complete
        state.currentSlot++;
        if (state.currentSlot >= state.movies.size()) {
            state.phase = "COMPLETED";
            room.setStatus(AuctionRoom.AuctionStatus.COMPLETED);
            auctionRoomRepository.save(room);
        } else {
            state.phase = "BIDDING";
            state.currentHighestBid = 0;
            state.currentHighestBidder = null;
            state.currentHighestBidderToken = null;
            state.bidDeadlineMs = System.currentTimeMillis() + (state.bidDurationSeconds * 1000L);
        }

        return buildStateDto(roomCode, room);
    }

    public AuctionStateDto getState(String roomCode) {
        AuctionRoom room = auctionRoomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));
        AuctionState state = auctionStates.get(roomCode);
        if (state == null) {
            AuctionStateDto dto = new AuctionStateDto();
            dto.roomCode = roomCode;
            dto.phase = room.getStatus().name();
            dto.players = getPlayerResponses(room.getId());
            dto.soldMovies = new ArrayList<>();
            return dto;
        }
        return buildStateDto(roomCode, room);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private AuctionStateDto buildStateDto(String roomCode, AuctionRoom room) {
        AuctionState state = auctionStates.get(roomCode);
        AuctionStateDto dto = new AuctionStateDto();
        dto.roomCode = roomCode;
        dto.players = getPlayerResponses(room.getId());
        dto.soldMovies = state != null ? state.soldMovies : new ArrayList<>();

        if (state == null) { dto.phase = "WAITING"; return dto; }

        dto.phase = state.phase;
        dto.totalSlots = state.movies.size();
        dto.currentSlot = state.currentSlot + 1;
        dto.currentHighestBid = state.currentHighestBid;
        dto.currentHighestBidder = state.currentHighestBidder;
        dto.timeRemainingMs = Math.max(0, state.bidDeadlineMs - System.currentTimeMillis());

        if (!"COMPLETED".equals(state.phase) && state.currentSlot < state.movies.size()) {
            dto.currentMovie = state.movies.get(state.currentSlot);
        }
        return dto;
    }

    private List<AuctionPlayerResponse> getPlayerResponses(Long roomId) {
        return auctionPlayerRepository.findByAuctionRoomId(roomId).stream().map(p -> {
            AuctionPlayerResponse r = new AuctionPlayerResponse();
            r.id = p.getId(); r.username = p.getUsername();
            r.remainingBudget = p.getRemainingBudget(); r.isHost = p.getIsHost();
            r.wonMovies = auctionBidRepository.findByWinnerId(p.getId()).stream().map(b -> {
                WonMovieDto w = new WonMovieDto();
                w.movieId = b.getMovie().getId();
                w.title = b.getMovie().getTitle();
                w.posterPath = b.getMovie().getPosterPath();
                w.bidAmount = b.getWinningBid();
                return w;
            }).collect(Collectors.toList());
            return r;
        }).collect(Collectors.toList());
    }

    private AuctionRoomResponse buildRoomResponse(AuctionRoom room, String playerToken, boolean isHost) {
        AuctionRoomResponse r = new AuctionRoomResponse();
        r.id = room.getId(); r.roomCode = room.getRoomCode(); r.roomName = room.getRoomName();
        r.budgetPerPlayer = room.getBudgetPerPlayer(); r.totalMovies = room.getTotalMovies();
        r.bidDurationSeconds = room.getBidDurationSeconds(); r.status = room.getStatus().name();
        r.language = room.getLanguage(); r.maxPlayers = room.getMaxPlayers();
        r.players = getPlayerResponses(room.getId());
        r.playerToken = playerToken; r.isHost = isHost;
        return r;
    }

    private String generateCode() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        Random random = new Random();
        String code;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(chars.charAt(random.nextInt(chars.length())));
            code = sb.toString();
        } while (auctionRoomRepository.existsByRoomCode(code));
        return code;
    }
}
