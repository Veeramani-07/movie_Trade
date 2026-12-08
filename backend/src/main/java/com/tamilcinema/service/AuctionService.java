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

/**
 * Movie Auction (IPL style). Lots can be MOVIE, ACTOR or DIRECTOR.
 * All bidding decisions are made here on the server.
 */
@Service
public class AuctionService {

    private static final long SOLD_DISPLAY_MS = 4000L;      // how long "SOLD" is shown
    private static final long EXTEND_ON_BID_MS = 5000L;     // anti-sniping: timer never below 5s after a bid
    private static final long KEEP_COMPLETED_MS = 60L * 60 * 1000;

    private final AuctionRoomRepository auctionRoomRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final AuctionBidRepository auctionBidRepository;
    private final MovieService movieService;
    private final ActorRepository actorRepository;
    private final DirectorRepository directorRepository;

    private final Map<String, AuctionState> auctionStates = new ConcurrentHashMap<>();

    public AuctionService(AuctionRoomRepository auctionRoomRepository,
                          AuctionPlayerRepository auctionPlayerRepository,
                          AuctionBidRepository auctionBidRepository,
                          MovieService movieService,
                          ActorRepository actorRepository,
                          DirectorRepository directorRepository) {
        this.auctionRoomRepository = auctionRoomRepository;
        this.auctionPlayerRepository = auctionPlayerRepository;
        this.auctionBidRepository = auctionBidRepository;
        this.movieService = movieService;
        this.actorRepository = actorRepository;
        this.directorRepository = directorRepository;
    }

    // ── DTOs ──────────────────────────────────────────────────────────────────

    public static class AuctionRoomResponse {
        public Long id; public String roomCode; public String roomName;
        public Long budgetPerPlayer; public Integer totalMovies;   // totalMovies = total auction items
        public Integer bidDurationSeconds; public String status;
        public String language; public Integer maxPlayers;
        public List<AuctionPlayerResponse> players;
        public String playerToken; public Boolean isHost;
    }

    public static class AuctionPlayerResponse {
        public Long id; public String username; public Long remainingBudget;
        public Boolean isHost; public Integer totalPower;
        public List<WonItemDto> wonItems;
    }

    public static class WonItemDto {
        public String type; public String name; public String image;
        public Integer power; public Long bidAmount;
    }

    public static class AuctionLotDto {
        public String type; public String name; public String imagePath;
        public String subtitle; public Integer power; public Long basePrice;
    }

    public static class SoldItemDto {
        public Integer slot; public String type; public String name; public String imagePath;
        public Integer power; public String winner; public Long amount;
    }

    public static class AuctionStateDto {
        public String roomCode; public String phase;   // WAITING, BIDDING, SOLD, COMPLETED
        public AuctionLotDto currentLot; public Integer currentSlot; public Integer totalSlots;
        public Long currentHighestBid; public String currentHighestBidder;
        public Long timeRemainingMs;
        public SoldItemDto lastResult;
        public List<AuctionPlayerResponse> players;
        public List<SoldItemDto> soldItems;
    }

    public static class CreateAuctionRequest {
        public String username; public String roomName; public String language;
        public String genreIds; public Integer totalMovies; public Long budgetPerPlayer;
        public Integer bidDurationSeconds; public Integer maxPlayers;
    }

    public static class JoinAuctionRequest {
        public String username; public String roomCode;
    }

    // ── In-memory live state ──────────────────────────────────────────────────

    public static class AuctionState {
        public String phase = "WAITING";
        public List<AuctionLotDto> lots = new ArrayList<>();
        public int currentSlot = 0;
        public long currentHighestBid = 0;
        public String currentHighestBidder = null;
        public String currentHighestBidderToken = null;
        public long bidDeadlineMs = 0;
        public long nextLotAtMs = 0;
        public long completedAtMs = 0;
        public int bidDurationSeconds = 20;
        public SoldItemDto lastResult = null;
        public List<SoldItemDto> soldItems = new ArrayList<>();
    }

    // ── Room management ───────────────────────────────────────────────────────

    @Transactional
    public AuctionRoomResponse createRoom(CreateAuctionRequest req) {
        if (req.username == null || req.username.trim().isEmpty())
            throw new IllegalStateException("Username is required");

        AuctionRoom room = new AuctionRoom();
        room.setRoomCode(generateCode());
        room.setRoomName(req.roomName == null || req.roomName.trim().isEmpty() ? "Movie Auction" : req.roomName.trim());
        room.setLanguage(req.language != null ? req.language : "ta");
        room.setGenreIds(req.genreIds);
        room.setTotalMovies(clamp(req.totalMovies, 5, 30, 10));
        room.setBudgetPerPlayer(req.budgetPerPlayer != null && req.budgetPerPlayer >= 20 ? req.budgetPerPlayer : 100L);
        room.setBidDurationSeconds(clamp(req.bidDurationSeconds, 10, 60, 20));
        room.setMaxPlayers(clamp(req.maxPlayers, 2, 20, 8));

        String hostToken = UUID.randomUUID().toString();
        room.setHostPlayerToken(hostToken);
        room = auctionRoomRepository.save(room);

        AuctionPlayer host = new AuctionPlayer();
        host.setUsername(req.username.trim());
        host.setPlayerToken(hostToken);
        host.setAuctionRoom(room);
        host.setIsHost(true);
        host.setRemainingBudget(room.getBudgetPerPlayer());
        auctionPlayerRepository.save(host);

        return buildRoomResponse(room, hostToken, true);
    }

    @Transactional
    public AuctionRoomResponse joinRoom(JoinAuctionRequest req) {
        if (req.username == null || req.username.trim().isEmpty())
            throw new IllegalStateException("Username is required");
        String code = req.roomCode == null ? "" : req.roomCode.trim().toUpperCase();
        AuctionRoom room = auctionRoomRepository.findByRoomCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Auction room not found"));
        if (room.getStatus() != AuctionRoom.AuctionStatus.WAITING)
            throw new IllegalStateException("Auction has already started");
        if (auctionPlayerRepository.countByAuctionRoomId(room.getId()) >= room.getMaxPlayers())
            throw new IllegalStateException("Room is full");

        String name = req.username.trim();
        boolean taken = auctionPlayerRepository.findByAuctionRoomId(room.getId()).stream()
                .anyMatch(p -> p.getUsername().equalsIgnoreCase(name));
        if (taken) throw new IllegalStateException("That name is already taken in this room");

        String token = UUID.randomUUID().toString();
        AuctionPlayer player = new AuctionPlayer();
        player.setUsername(name);
        player.setPlayerToken(token);
        player.setAuctionRoom(room);
        player.setIsHost(false);
        player.setRemainingBudget(room.getBudgetPerPlayer());
        auctionPlayerRepository.save(player);

        return buildRoomResponse(room, token, false);
    }

    public AuctionRoomResponse getRoomByCode(String code) {
        AuctionRoom room = findRoom(code);
        return buildRoomResponse(room, null, false);
    }

    // ── Auction flow ──────────────────────────────────────────────────────────

    @Transactional
    public AuctionStateDto startAuction(String roomCode, String hostToken) {
        AuctionRoom room = findRoom(roomCode);
        AuctionPlayer host = auctionPlayerRepository.findByPlayerToken(hostToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!Boolean.TRUE.equals(host.getIsHost()) || !host.getAuctionRoom().getId().equals(room.getId()))
            throw new IllegalStateException("Only the host can start the auction");
        if (room.getStatus() != AuctionRoom.AuctionStatus.WAITING)
            throw new IllegalStateException("Auction has already started");

        List<AuctionLotDto> lots = buildLots(room);
        if (lots.isEmpty())
            throw new IllegalStateException("No movies found for this language. Try another language.");

        room.setStatus(AuctionRoom.AuctionStatus.ACTIVE);
        auctionRoomRepository.save(room);

        AuctionState state = new AuctionState();
        state.lots = lots;
        state.bidDurationSeconds = room.getBidDurationSeconds();
        state.phase = "BIDDING";
        state.bidDeadlineMs = System.currentTimeMillis() + state.bidDurationSeconds * 1000L;
        auctionStates.put(room.getRoomCode(), state);

        return buildStateDto(room.getRoomCode(), room, state);
    }

    public AuctionStateDto placeBid(String roomCode, String playerToken, Long amount) {
        if (amount == null) throw new IllegalStateException("Bid amount is required");
        AuctionRoom room = findRoom(roomCode);
        AuctionState state = auctionStates.get(room.getRoomCode());
        if (state == null) throw new IllegalStateException("Auction has not started");

        AuctionPlayer player = auctionPlayerRepository.findByPlayerToken(playerToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!player.getAuctionRoom().getId().equals(room.getId()))
            throw new IllegalStateException("You are not in this auction");

        synchronized (state) {   // two people bidding at the same moment: only one goes first
            long now = System.currentTimeMillis();
            if (!"BIDDING".equals(state.phase) || now >= state.bidDeadlineMs)
                throw new IllegalStateException("Bidding is closed for this item");
            if (playerToken.equals(state.currentHighestBidderToken))
                throw new IllegalStateException("You already have the highest bid");

            AuctionLotDto lot = state.lots.get(state.currentSlot);
            long min = state.currentHighestBidder == null ? lot.basePrice : state.currentHighestBid + 1;
            if (amount < min) throw new IllegalStateException("Minimum bid is " + min);
            if (amount > player.getRemainingBudget()) throw new IllegalStateException("Not enough purse left");

            state.currentHighestBid = amount;
            state.currentHighestBidder = player.getUsername();
            state.currentHighestBidderToken = playerToken;
            state.bidDeadlineMs = Math.max(state.bidDeadlineMs, now + EXTEND_ON_BID_MS);
            return buildStateDto(room.getRoomCode(), room, state);
        }
    }

    /** Called every 500ms by the scheduler. Returns a state only when something changed. */
    @Transactional
    public Optional<AuctionStateDto> tick(String roomCode) {
        AuctionState state = auctionStates.get(roomCode);
        if (state == null) return Optional.empty();
        AuctionRoom room = auctionRoomRepository.findByRoomCode(roomCode).orElse(null);
        if (room == null) { auctionStates.remove(roomCode); return Optional.empty(); }

        synchronized (state) {
            long now = System.currentTimeMillis();
            switch (state.phase) {
                case "BIDDING":
                    if (now >= state.bidDeadlineMs) {
                        resolveLot(room, state, now);
                        return Optional.of(buildStateDto(roomCode, room, state));
                    }
                    break;
                case "SOLD":
                    if (now >= state.nextLotAtMs) {
                        advance(room, state, now);
                        return Optional.of(buildStateDto(roomCode, room, state));
                    }
                    break;
                case "COMPLETED":
                    if (now - state.completedAtMs > KEEP_COMPLETED_MS) auctionStates.remove(roomCode);
                    break;
                default: break;
            }
        }
        return Optional.empty();
    }

    public Set<String> activeRoomCodes() { return new HashSet<>(auctionStates.keySet()); }

    public AuctionStateDto getState(String roomCode) {
        AuctionRoom room = findRoom(roomCode);
        AuctionState state = auctionStates.get(room.getRoomCode());
        if (state == null) {
            AuctionStateDto dto = new AuctionStateDto();
            dto.roomCode = room.getRoomCode();
            dto.phase = room.getStatus().name();
            dto.players = getPlayerResponses(room.getId());
            dto.soldItems = new ArrayList<>();
            dto.totalSlots = room.getTotalMovies();
            return dto;
        }
        synchronized (state) { return buildStateDto(room.getRoomCode(), room, state); }
    }

    // ── Lot resolution ────────────────────────────────────────────────────────

    private void resolveLot(AuctionRoom room, AuctionState state, long now) {
        AuctionLotDto lot = state.lots.get(state.currentSlot);
        SoldItemDto res = new SoldItemDto();
        res.slot = state.currentSlot + 1; res.type = lot.type; res.name = lot.name;
        res.imagePath = lot.imagePath; res.power = lot.power;

        AuctionPlayer winner = state.currentHighestBidderToken == null ? null
                : auctionPlayerRepository.findByPlayerToken(state.currentHighestBidderToken).orElse(null);

        if (winner != null) {
            winner.setRemainingBudget(winner.getRemainingBudget() - state.currentHighestBid);
            auctionPlayerRepository.save(winner);

            AuctionBid bid = new AuctionBid();
            bid.setAuctionRoom(room);
            bid.setWinner(winner);
            bid.setWinningBid(state.currentHighestBid);
            bid.setMovieSlot(res.slot);
            bid.setSoldAt(LocalDateTime.now());
            bid.setItemType(lot.type);
            bid.setItemName(lot.name);
            bid.setItemImage(lot.imagePath);
            bid.setItemPower(lot.power);
            auctionBidRepository.save(bid);

            res.winner = winner.getUsername();
            res.amount = state.currentHighestBid;
        } else {
            res.winner = "UNSOLD";
            res.amount = 0L;
        }
        state.soldItems.add(res);
        state.lastResult = res;
        state.phase = "SOLD";
        state.nextLotAtMs = now + SOLD_DISPLAY_MS;
    }

    private void advance(AuctionRoom room, AuctionState state, long now) {
        state.currentSlot++;
        state.currentHighestBid = 0;
        state.currentHighestBidder = null;
        state.currentHighestBidderToken = null;
        if (state.currentSlot >= state.lots.size()) {
            state.phase = "COMPLETED";
            state.completedAtMs = now;
            room.setStatus(AuctionRoom.AuctionStatus.COMPLETED);
            auctionRoomRepository.save(room);
        } else {
            state.phase = "BIDDING";
            state.bidDeadlineMs = now + state.bidDurationSeconds * 1000L;
        }
    }

    // ── Building the lots (movies + actors + directors) ───────────────────────

    private List<AuctionLotDto> buildLots(AuctionRoom room) {
        int total = room.getTotalMovies();
        int nActors = (int) Math.round(total * 0.3);
        int nDirectors = (int) Math.round(total * 0.2);
        String lang = room.getLanguage();

        Long genreId = null;
        if (room.getGenreIds() != null && !room.getGenreIds().isEmpty()) {
            try { genreId = Long.parseLong(room.getGenreIds().split(",")[0]); } catch (Exception ignored) {}
        }

        List<MovieResponse> pool = new ArrayList<>(movieService.getMoviesForGame(lang, genreId, null, null, true));
        List<Actor> actors = candidateActors(lang);
        List<Director> directors = candidateDirectors(lang);

        // Cast/crew is only stored when a movie's details were imported. Import a few if we lack people.
        if ((actors.size() < nActors || directors.size() < nDirectors) && !pool.isEmpty()) {
            Collections.shuffle(pool);
            int tries = 0;
            for (MovieResponse m : pool) {
                if (tries >= 6) break;
                if (m.getTmdbId() == null) continue;
                try { movieService.importMovieDetails(m.getTmdbId()); } catch (Exception ignored) {}
                tries++;
            }
            pool = new ArrayList<>(movieService.getMoviesForGame(lang, genreId, null, null, true));
            actors = candidateActors(lang);
            directors = candidateDirectors(lang);
        }

        // rating stats per person name, taken from the movie pool
        Map<String, double[]> actorStats = new HashMap<>();
        Map<String, double[]> directorStats = new HashMap<>();
        for (MovieResponse m : pool) {
            if (m.getRating() == null || m.getRating() <= 0) continue;
            if (m.getActors() != null) for (String a : m.getActors()) addStat(actorStats, a, m.getRating());
            if (m.getDirectors() != null) for (String d : m.getDirectors()) addStat(directorStats, d, m.getRating());
        }

        List<AuctionLotDto> lots = new ArrayList<>();

        for (Actor a : pickTop(actors, nActors, Actor::getPopularity))
            lots.add(personLot("ACTOR", a.getName(), a.getProfilePath(), a.getPopularity(), actorStats, 8L));
        for (Director d : pickTop(directors, nDirectors, Director::getPopularity))
            lots.add(personLot("DIRECTOR", d.getName(), d.getProfilePath(), d.getPopularity(), directorStats, 6L));

        // fill the rest with movies
        Collections.shuffle(pool);
        int movieCount = total - lots.size();
        for (MovieResponse m : pool) {
            if (movieCount <= 0) break;
            AuctionLotDto l = new AuctionLotDto();
            l.type = "MOVIE"; l.name = m.getTitle(); l.imagePath = m.getPosterPath(); l.basePrice = 5L;
            double r = m.getRating() == null ? 0 : m.getRating();
            l.power = r <= 0 ? 50 : (int) Math.round(r * 10);
            String year = m.getReleaseDate() == null ? "" : m.getReleaseDate().getYear() + " • ";
            l.subtitle = year + (r > 0 ? "⭐ " + String.format("%.1f", r) : "Rating n/a");
            lots.add(l);
            movieCount--;
        }
        Collections.shuffle(lots);
        return lots;
    }

    private AuctionLotDto personLot(String type, String name, String image, Double popularity,
                                    Map<String, double[]> stats, long base) {
        AuctionLotDto l = new AuctionLotDto();
        l.type = type; l.name = name; l.imagePath = image; l.basePrice = base;
        double[] s = stats.get(name);
        if (s != null && s[1] > 0) {
            double avg = s[0] / s[1];
            l.power = (int) Math.min(99, Math.round(avg * 10 + Math.min(s[1], 5)));
            l.subtitle = (int) s[1] + " films • avg ⭐ " + String.format("%.1f", avg);
        } else {
            double pop = popularity == null ? 10 : popularity;
            l.power = (int) Math.max(35, Math.min(95, Math.round(40 + pop * 2)));
            l.subtitle = "Popularity " + String.format("%.1f", pop);
        }
        return l;
    }

    private void addStat(Map<String, double[]> map, String name, double rating) {
        double[] s = map.computeIfAbsent(name, k -> new double[2]);
        s[0] += rating; s[1] += 1;
    }

    private <T> List<T> pickTop(List<T> list, int n, java.util.function.Function<T, Double> popularity) {
        if (n <= 0 || list.isEmpty()) return new ArrayList<>();
        List<T> sorted = new ArrayList<>(list);
        sorted.sort((x, y) -> Double.compare(
                popularity.apply(y) == null ? 0 : popularity.apply(y),
                popularity.apply(x) == null ? 0 : popularity.apply(x)));
        List<T> top = new ArrayList<>(sorted.subList(0, Math.min(sorted.size(), n * 3)));
        Collections.shuffle(top);
        return top.subList(0, Math.min(n, top.size()));
    }

    private List<Actor> candidateActors(String lang) {
        List<Actor> list = actorRepository.findByPrimaryLanguage(lang);
        return list.isEmpty() ? actorRepository.findAll() : list;
    }

    private List<Director> candidateDirectors(String lang) {
        List<Director> list = directorRepository.findByPrimaryLanguage(lang);
        return list.isEmpty() ? directorRepository.findAll() : list;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private AuctionRoom findRoom(String code) {
        String c = code == null ? "" : code.trim().toUpperCase();
        return auctionRoomRepository.findByRoomCode(c)
                .orElseThrow(() -> new ResourceNotFoundException("Auction room not found"));
    }

    private int clamp(Integer v, int min, int max, int def) {
        if (v == null) return def;
        return Math.max(min, Math.min(max, v));
    }

    private AuctionStateDto buildStateDto(String roomCode, AuctionRoom room, AuctionState state) {
        AuctionStateDto dto = new AuctionStateDto();
        dto.roomCode = roomCode;
        dto.phase = state.phase;
        dto.players = getPlayerResponses(room.getId());
        dto.soldItems = new ArrayList<>(state.soldItems);
        dto.lastResult = state.lastResult;
        dto.totalSlots = state.lots.size();
        dto.currentSlot = Math.min(state.currentSlot + 1, state.lots.size());
        dto.currentHighestBid = state.currentHighestBid;
        dto.currentHighestBidder = state.currentHighestBidder;
        long now = System.currentTimeMillis();
        dto.timeRemainingMs = "BIDDING".equals(state.phase) ? Math.max(0, state.bidDeadlineMs - now) : 0L;
        if (!"COMPLETED".equals(state.phase) && state.currentSlot < state.lots.size())
            dto.currentLot = state.lots.get(state.currentSlot);
        return dto;
    }

    private List<AuctionPlayerResponse> getPlayerResponses(Long roomId) {
        return auctionPlayerRepository.findByAuctionRoomId(roomId).stream().map(p -> {
            AuctionPlayerResponse r = new AuctionPlayerResponse();
            r.id = p.getId(); r.username = p.getUsername();
            r.remainingBudget = p.getRemainingBudget(); r.isHost = p.getIsHost();
            r.wonItems = auctionBidRepository.findByWinnerId(p.getId()).stream().map(b -> {
                WonItemDto w = new WonItemDto();
                w.type = b.getItemType() == null ? "MOVIE" : b.getItemType();
                w.name = b.getItemName(); w.image = b.getItemImage();
                w.power = b.getItemPower() == null ? 0 : b.getItemPower();
                w.bidAmount = b.getWinningBid();
                return w;
            }).collect(Collectors.toList());
            r.totalPower = r.wonItems.stream().mapToInt(w -> w.power).sum();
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
