package com.tamilcinema.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tamilcinema.dto.MovieResponse;
import com.tamilcinema.entity.*;
import com.tamilcinema.exception.ResourceNotFoundException;
import com.tamilcinema.repository.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Movie Auction (IPL style). The host picks a category (Best Hero, Best Movie, Best Director ...),
 * a release year range and a lot order. All bidding decisions are made here on the server.
 */
@Service
public class AuctionService {

    private static final long SOLD_DISPLAY_MS = 4000L;      // how long "SOLD" is shown
    private static final long EXTEND_ON_BID_MS = 5000L;     // every bid adds 5 seconds
    private static final long MAX_TIMER_MS = 30_000L;       // the clock never goes above 30s in total
    private static final int MAX_UNSOLD_PASSES = 3;         // stop if nobody bids for 3 full rounds
    private static final long KEEP_COMPLETED_MS = 60L * 60 * 1000;
    private static final long CACHE_TTL_MS = 5L * 60 * 1000;
    private static final long HUNDRED_CR_USD = 12_000_000L; // about 100 crore rupees
    private static final Set<String> SHUFFLES = Set.of(
            "RANDOM", "HIGH_TO_LOW", "LOW_TO_HIGH", "NEWEST_FIRST", "OLDEST_FIRST", "MIXED_TIERS");
    private static final Pattern SEQUEL = Pattern.compile(
            "(?i)(\\b[2-9]\\b|\\b(ii|iii|iv)\\b|part|returns|reloaded|chapter|rises|begins|rebirth)");

    private final AuctionRoomRepository auctionRoomRepository;
    private final AuctionPlayerRepository auctionPlayerRepository;
    private final AuctionBidRepository auctionBidRepository;
    private final MovieService movieService;
    private final ActorRepository actorRepository;
    private final DirectorRepository directorRepository;

    private final Map<String, AuctionState> auctionStates = new ConcurrentHashMap<>();
    private final Map<String, CachedPool> poolCache = new ConcurrentHashMap<>();
    private volatile People peopleCache;
    private final Map<String, List<String>> seed;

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
        this.seed = loadSeed();
    }

    // ── DTOs ──────────────────────────────────────────────────────────────────

    public static class AuctionRoomResponse {
        public Long id; public String roomCode; public String roomName;
        public Long budgetPerPlayer; public Integer totalMovies;   // totalMovies = total auction items
        public Integer bidDurationSeconds; public String status;
        public String language; public Integer maxPlayers;
        public String categoryId; public String categoryLabel; public String categoryNote;
        public Integer yearFrom; public Integer yearTo; public String shuffleMode;
        public Integer itemsPerPlayer;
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
        public String subtitle; public Integer power; public Long basePrice; public Integer year;
        public Integer round = 1;   // 2 or more = this item came back because it was unsold
    }

    public static class SoldItemDto {
        public Integer slot; public String type; public String name; public String imagePath;
        public Integer power; public String winner; public Long amount;
    }

    public static class AuctionStateDto {
        public String roomCode; public String phase;   // WAITING, BIDDING, SOLD, COMPLETED
        public AuctionLotDto currentLot; public Integer currentSlot; public Integer totalSlots;
        public Long currentHighestBid; public String currentHighestBidder;
        public Long timeRemainingMs; public Boolean paused; public String notice;
        public Integer quota; public Long maxBase; public Integer soldCount; public Integer totalToSell;
        public SoldItemDto lastResult;
        public List<AuctionPlayerResponse> players;
        public List<SoldItemDto> soldItems;
    }

    public static class CreateAuctionRequest {
        public String username; public String roomName; public String language;
        public String genreIds; public Integer totalMovies; public Long budgetPerPlayer;
        public Integer bidDurationSeconds; public Integer maxPlayers;
        public String categoryId; public Integer yearFrom; public Integer yearTo; public String shuffleMode;
        public Integer itemsPerPlayer;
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
        public int quota = 1000;          // items every player must buy
        public long maxBase = 8;          // highest base price in this auction
        public int totalToSell = 0;       // quota x players
        public int soldCount = 0;
        public int unsoldRun = 0;         // unsold items in a row
        public Map<String, Integer> wonCount = new HashMap<>();   // player token -> items bought
        public boolean paused = false;
        public long pausedRemainingMs = 0;
        public String notice = null;
        public SoldItemDto lastResult = null;
        public List<SoldItemDto> soldItems = new ArrayList<>();
    }

    private static class CachedPool {
        final long at = System.currentTimeMillis();
        final List<MovieResponse> movies;
        CachedPool(List<MovieResponse> movies) { this.movies = movies; }
    }

    private static class People {
        final long at = System.currentTimeMillis();
        List<Actor> actors = new ArrayList<>();
        List<Director> directors = new ArrayList<>();
        Map<String, String> imageByName = new HashMap<>();
    }

    private static class Person {
        String name; String image; Double popularity; Integer seedPower;
    }

    private static class LotsResult {
        List<AuctionLotDto> lots = new ArrayList<>();
        List<String> notices = new ArrayList<>();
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
        int perPlayer = clamp(req.itemsPerPlayer, 1, 15, 5);
        room.setItemsPerPlayer(perPlayer);
        room.setTotalMovies(Math.min(100, perPlayer * clamp(req.maxPlayers, 2, 20, 8)));
        room.setBudgetPerPlayer(req.budgetPerPlayer != null && req.budgetPerPlayer >= 20 ? req.budgetPerPlayer : 100L);
        if (room.getBudgetPerPlayer() < perPlayer * 8L)
            throw new IllegalStateException("Purse is too small for " + perPlayer + " items each. Pick a bigger purse or fewer items.");
        room.setBidDurationSeconds(clamp(req.bidDurationSeconds, 10, 30, 20));
        room.setMaxPlayers(clamp(req.maxPlayers, 2, 20, 8));
        room.setCategoryId(AuctionCategories.exists(req.categoryId) ? req.categoryId : "MIXED");
        Integer yf = validYear(req.yearFrom), yt = validYear(req.yearTo);
        if (yf != null && yt != null && yf > yt) { Integer t = yf; yf = yt; yt = t; }
        room.setYearFrom(yf);
        room.setYearTo(yt);
        room.setShuffleMode(req.shuffleMode != null && SHUFFLES.contains(req.shuffleMode) ? req.shuffleMode : "RANDOM");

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
        AuctionRoom room = findRoom(req.roomCode);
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
        return buildRoomResponse(findRoom(code), null, false);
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

        int players = (int) auctionPlayerRepository.countByAuctionRoomId(room.getId());
        int perPlayer = room.getItemsPerPlayer() == null ? 5 : room.getItemsPerPlayer();
        room.setTotalMovies(perPlayer * players);   // buildLots uses this as the number of items to pick

        LotsResult res = buildLots(room);
        if (res.lots.isEmpty())
            throw new IllegalStateException("No items found for these filters. Try another language, category or year range.");

        // every player buys the same number of items
        int quota = Math.min(perPlayer, res.lots.size() / players);
        if (quota < 1)
            throw new IllegalStateException("Not enough items for " + players + " players. Try another category, language or year range.");
        if (quota < perPlayer)
            res.notices.add("Only enough items for " + quota + " per player, so every player buys " + quota + ".");
        res.lots = new ArrayList<>(res.lots.subList(0, quota * players));
        long maxBase = res.lots.stream().mapToLong(l -> l.basePrice).max().orElse(8L);
        if (room.getBudgetPerPlayer() < quota * maxBase)
            throw new IllegalStateException("Purse is too small for " + quota + " items each. Create the auction with a bigger purse.");

        room.setStatus(AuctionRoom.AuctionStatus.ACTIVE);
        auctionRoomRepository.save(room);

        AuctionState state = new AuctionState();
        state.lots = res.lots;
        state.quota = quota;
        state.maxBase = maxBase;
        state.totalToSell = quota * players;
        state.notice = res.notices.isEmpty() ? null : String.join(" ", res.notices);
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
            if (state.paused) throw new IllegalStateException("The auction is paused");
            if (!"BIDDING".equals(state.phase) || now >= state.bidDeadlineMs)
                throw new IllegalStateException("Bidding is closed for this item");
            if (playerToken.equals(state.currentHighestBidderToken))
                throw new IllegalStateException("You already have the highest bid");
            int won = state.wonCount.getOrDefault(playerToken, 0);
            if (won >= state.quota)
                throw new IllegalStateException("You already bought all " + state.quota + " of your items");

            AuctionLotDto lot = state.lots.get(state.currentSlot);
            long min = state.currentHighestBidder == null ? lot.basePrice : state.currentHighestBid + 1;
            if (amount < min) throw new IllegalStateException("Minimum bid is " + min);
            if (amount > player.getRemainingBudget()) throw new IllegalStateException("Not enough purse left");
            // keep enough money to still buy the rest of your items
            long reserve = (long) Math.max(0, state.quota - won - 1) * state.maxBase;
            long maxBid = player.getRemainingBudget() - reserve;
            if (amount > maxBid)
                throw new IllegalStateException("Your max bid is " + Math.max(0, maxBid) + " (keep money for your other items)");

            state.currentHighestBid = amount;
            state.currentHighestBidder = player.getUsername();
            state.currentHighestBidderToken = playerToken;
            // every bid adds 5 seconds
            state.bidDeadlineMs = Math.min(state.bidDeadlineMs + EXTEND_ON_BID_MS, now + MAX_TIMER_MS);
            return buildStateDto(room.getRoomCode(), room, state);
        }
    }

    /** Host pauses or resumes the auction clock. */
    public AuctionStateDto togglePause(String roomCode, String hostToken) {
        AuctionRoom room = findRoom(roomCode);
        AuctionState state = auctionStates.get(room.getRoomCode());
        if (state == null) throw new IllegalStateException("Auction has not started");
        AuctionPlayer host = auctionPlayerRepository.findByPlayerToken(hostToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!Boolean.TRUE.equals(host.getIsHost()) || !host.getAuctionRoom().getId().equals(room.getId()))
            throw new IllegalStateException("Only the host can pause the auction");

        synchronized (state) {
            long now = System.currentTimeMillis();
            boolean bidding = "BIDDING".equals(state.phase);
            if (!bidding && !"SOLD".equals(state.phase))
                throw new IllegalStateException("Nothing to pause right now");
            if (!state.paused) {
                long target = bidding ? state.bidDeadlineMs : state.nextLotAtMs;
                state.pausedRemainingMs = Math.max(0, target - now);
                state.paused = true;
            } else {
                long target = now + state.pausedRemainingMs;
                if (bidding) state.bidDeadlineMs = target; else state.nextLotAtMs = target;
                state.paused = false;
            }
            return buildStateDto(room.getRoomCode(), room, state);
        }
    }

    /** Cheap check (no database): is the clock of this room due? */
    public boolean isDue(String roomCode) {
        AuctionState s = auctionStates.get(roomCode);
        if (s == null) return false;
        synchronized (s) {
            if (s.paused) return false;
            long now = System.currentTimeMillis();
            return ("BIDDING".equals(s.phase) && now >= s.bidDeadlineMs)
                    || ("SOLD".equals(s.phase) && now >= s.nextLotAtMs)
                    || ("COMPLETED".equals(s.phase) && now - s.completedAtMs > KEEP_COMPLETED_MS);
        }
    }

    /** Called by the scheduler when isDue is true. Returns a state only when something changed. */
    @Transactional
    public Optional<AuctionStateDto> tick(String roomCode) {
        AuctionState state = auctionStates.get(roomCode);
        if (state == null) return Optional.empty();
        AuctionRoom room = auctionRoomRepository.findByRoomCode(roomCode).orElse(null);
        if (room == null) { auctionStates.remove(roomCode); return Optional.empty(); }

        synchronized (state) {
            if (state.paused) return Optional.empty();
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
            dto.paused = false;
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
            state.wonCount.merge(state.currentHighestBidderToken, 1, Integer::sum);
            state.soldCount++;
            state.unsoldRun = 0;
        } else {
            res.winner = "UNSOLD";
            res.amount = 0L;
            // unsold items come back at the end, so every player can still reach the same count
            state.unsoldRun++;
            AuctionLotDto again = new AuctionLotDto();
            again.type = lot.type; again.name = lot.name; again.imagePath = lot.imagePath;
            again.subtitle = lot.subtitle; again.power = lot.power; again.basePrice = lot.basePrice;
            again.year = lot.year; again.round = (lot.round == null ? 1 : lot.round) + 1;
            state.lots.add(again);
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
        boolean allBought = state.soldCount >= state.totalToSell;
        boolean stalled = state.unsoldRun >= MAX_UNSOLD_PASSES * Math.max(1, state.totalToSell - state.soldCount);
        if (allBought || stalled || state.currentSlot >= state.lots.size()) {
            if (!allBought) state.notice = "The auction ended because nobody is bidding on the remaining items.";
            state.phase = "COMPLETED";
            state.completedAtMs = now;
            room.setStatus(AuctionRoom.AuctionStatus.COMPLETED);
            auctionRoomRepository.save(room);
        } else {
            state.phase = "BIDDING";
            state.bidDeadlineMs = now + state.bidDurationSeconds * 1000L;
        }
    }

    // ── Building the lots ─────────────────────────────────────────────────────

    private LotsResult buildLots(AuctionRoom room) {
        AuctionCategories.Cat cat = AuctionCategories.get(room.getCategoryId());
        int total = room.getTotalMovies();
        LotsResult out = new LotsResult();

        List<MovieResponse> pool = filterYears(moviePool(room.getLanguage(), parseGenre(room.getGenreIds())),
                room.getYearFrom(), room.getYearTo());
        boolean yearActive = room.getYearFrom() != null || room.getYearTo() != null;
        Map<String, double[]> stats = personStats(pool);
        People db = people();

        switch (cat.kind) {
            case "MIXED":
                out.lots = mixedLots(pool, stats, db, total);
                break;
            case "MOVIE_ALL":
                out.lots = movieLots(pool, total, false);
                break;
            case "MOVIE_GENRE": {
                List<MovieResponse> list = byGenre(pool, cat.arg);
                if (list.size() < Math.min(total, 5)) {
                    out.notices.add("Few movies match this genre, so top rated movies were added.");
                    list = pool;
                }
                out.lots = movieLots(list, total, false);
                break;
            }
            case "MOVIE_METRIC": {
                boolean[] keepOrder = new boolean[1];
                String[] notice = new String[1];
                List<MovieResponse> list = applyMetric(cat.arg, pool, keepOrder, notice);
                if (list.size() < Math.min(total, 5)) {
                    list = pool;
                    keepOrder[0] = false;
                    notice[0] = "Not enough data for this category in your database, so top rated movies are shown.";
                }
                if (notice[0] != null) out.notices.add(notice[0]);
                out.lots = movieLots(list, total, keepOrder[0]);
                break;
            }
            case "PEOPLE_SEED": {
                List<Person> persons = seedPersons(cat.arg, db);
                out.lots = personLots(persons, cat.itemType, baseFor(cat.itemType), stats, cat.label, total,
                        yearActive, out.notices);
                break;
            }
            case "DIRECTOR": {
                Map<String, Person> merged = new LinkedHashMap<>();
                for (Person p : seedPersons("director", db)) merged.putIfAbsent(p.name.toLowerCase(), p);
                for (Director d : db.directors) addDb(merged, d.getName(), d.getProfilePath(), d.getPopularity());
                out.lots = personLots(new ArrayList<>(merged.values()), "DIRECTOR", 6L, stats, cat.label, total,
                        yearActive, out.notices);
                break;
            }
            case "ACTOR_ONE_HIT": {
                List<Person> persons = new ArrayList<>();
                for (Actor a : db.actors) {
                    double[] s = stats.get(a.getName());
                    if (s != null && s[1] == 1) {
                        Person p = new Person();
                        p.name = a.getName(); p.image = a.getProfilePath(); p.popularity = a.getPopularity();
                        persons.add(p);
                    }
                }
                if (persons.size() >= 3) {
                    out.lots = personLots(persons, "ACTOR", 8L, stats, cat.label, total, false, out.notices);
                }
                break;
            }
            default:
                break;
        }

        // nothing usable for this category: fall back to top rated movies
        if (out.lots.isEmpty() && !pool.isEmpty()) {
            out.notices.add("No data for this category yet, so top rated movies are shown.");
            out.lots = movieLots(pool, total, false);
        }
        if (!out.lots.isEmpty() && out.lots.size() < total)
            out.notices.add("Only " + out.lots.size() + " items are available for this setup.");

        out.lots = orderLots(out.lots, room.getShuffleMode());
        return out;
    }

    private List<AuctionLotDto> mixedLots(List<MovieResponse> pool, Map<String, double[]> stats, People db, int total) {
        int nActors = (int) Math.round(total * 0.3);
        int nDirectors = (int) Math.round(total * 0.2);

        Map<String, Person> actors = new LinkedHashMap<>();
        for (String key : List.of("hero", "heroine", "villain", "comedian", "supporting_actor", "supporting_actress"))
            for (Person p : seedPersons(key, db)) actors.putIfAbsent(p.name.toLowerCase(), p);
        for (Actor a : db.actors) addDb(actors, a.getName(), a.getProfilePath(), a.getPopularity());

        Map<String, Person> directors = new LinkedHashMap<>();
        for (Person p : seedPersons("director", db)) directors.putIfAbsent(p.name.toLowerCase(), p);
        for (Director d : db.directors) addDb(directors, d.getName(), d.getProfilePath(), d.getPopularity());

        List<AuctionLotDto> lots = new ArrayList<>();
        lots.addAll(pickLots(toLots(new ArrayList<>(actors.values()), "ACTOR", 8L, stats, "Actor"), nActors));
        lots.addAll(pickLots(toLots(new ArrayList<>(directors.values()), "DIRECTOR", 6L, stats, "Director"), nDirectors));
        lots.addAll(movieLots(pool, total - lots.size(), false));
        return lots;
    }

    private List<AuctionLotDto> personLots(List<Person> persons, String type, long base,
                                           Map<String, double[]> stats, String label, int total,
                                           boolean yearActive, List<String> notices) {
        if (persons.isEmpty()) return new ArrayList<>();
        List<Person> use = persons;
        if (yearActive) {
            List<Person> active = persons.stream().filter(p -> stats.containsKey(p.name)).collect(Collectors.toList());
            if (active.size() >= 3) use = active;
            else notices.add("The year range only applies to movies for this category.");
        }
        return pickLots(toLots(use, type, base, stats, label), total);
    }

    private List<AuctionLotDto> toLots(List<Person> persons, String type, long base,
                                       Map<String, double[]> stats, String label) {
        List<AuctionLotDto> lots = new ArrayList<>();
        for (Person p : persons) {
            AuctionLotDto l = new AuctionLotDto();
            l.type = type; l.name = p.name; l.imagePath = p.image; l.basePrice = base;
            double[] s = stats.get(p.name);
            String statText = null;
            double avg = 0;
            if (s != null && s[1] > 0) {
                avg = s[0] / s[1];
                statText = (int) s[1] + " films • avg ⭐ " + String.format("%.1f", avg);
            }
            if (p.seedPower != null) {
                l.power = p.seedPower;
                l.subtitle = statText != null ? statText : label;
            } else if (statText != null) {
                l.power = (int) Math.min(99, Math.round(avg * 10 + Math.min(s[1], 5)));
                l.subtitle = statText;
            } else {
                double pop = p.popularity == null ? 10 : p.popularity;
                l.power = (int) Math.max(35, Math.min(95, Math.round(40 + pop * 2)));
                l.subtitle = "Popularity " + String.format("%.1f", pop);
            }
            lots.add(l);
        }
        return lots;
    }

    /** Best candidates first, a little randomness so every auction is different. */
    private List<AuctionLotDto> pickLots(List<AuctionLotDto> lots, int n) {
        if (n <= 0 || lots.isEmpty()) return new ArrayList<>();
        List<AuctionLotDto> sorted = new ArrayList<>(lots);
        sorted.sort((a, b) -> Integer.compare(b.power, a.power));
        List<AuctionLotDto> top = new ArrayList<>(sorted.subList(0, Math.min(sorted.size(), n * 3)));
        Collections.shuffle(top);
        return new ArrayList<>(top.subList(0, Math.min(n, top.size())));
    }

    private List<AuctionLotDto> movieLots(List<MovieResponse> candidates, int total, boolean keepOrder) {
        List<AuctionLotDto> lots = new ArrayList<>();
        if (total <= 0 || candidates.isEmpty()) return lots;
        List<MovieResponse> list = new ArrayList<>(candidates);
        if (!keepOrder) {
            list.sort((a, b) -> Double.compare(rating(b), rating(a)));
            list = new ArrayList<>(list.subList(0, Math.min(list.size(), total * 3)));
            Collections.shuffle(list);
        }
        for (MovieResponse m : list) {
            if (lots.size() >= total) break;
            if (m.getTitle() == null || m.getTitle().isEmpty()) continue;
            lots.add(movieLot(m));
        }
        return lots;
    }

    private AuctionLotDto movieLot(MovieResponse m) {
        AuctionLotDto l = new AuctionLotDto();
        l.type = "MOVIE"; l.name = m.getTitle(); l.imagePath = m.getPosterPath(); l.basePrice = 5L;
        double r = rating(m);
        l.power = r <= 0 ? 50 : (int) Math.round(r * 10);
        l.year = m.getReleaseDate() == null ? null : m.getReleaseDate().getYear();
        String y = l.year == null ? "" : l.year + " • ";
        l.subtitle = y + (r > 0 ? "⭐ " + String.format("%.1f", r) : "Rating n/a");
        return l;
    }

    // ── Movie filters ─────────────────────────────────────────────────────────

    private List<MovieResponse> byGenre(List<MovieResponse> pool, String keywords) {
        String[] keys = keywords.toLowerCase().split(",");
        return pool.stream().filter(m -> {
            if (m.getGenres() == null) return false;
            for (String g : m.getGenres())
                for (String k : keys)
                    if (g != null && g.toLowerCase().contains(k.trim())) return true;
            return false;
        }).collect(Collectors.toList());
    }

    private List<MovieResponse> applyMetric(String metric, List<MovieResponse> pool, boolean[] keepOrder, String[] notice) {
        int median = medianVotes(pool);
        int thisYear = LocalDateTime.now().getYear();
        switch (metric) {
            case "BLOCKBUSTER":
            case "HIGHEST_COLLECTION": {
                keepOrder[0] = true;
                return pool.stream().filter(m -> revenue(m) > 0)
                        .sorted((a, b) -> Long.compare(revenue(b), revenue(a))).collect(Collectors.toList());
            }
            case "HUNDRED_CR": {
                keepOrder[0] = false;
                return pool.stream().filter(m -> revenue(m) >= HUNDRED_CR_USD).collect(Collectors.toList());
            }
            case "CULT":
                return pool.stream().filter(m -> m.getReleaseDate() != null
                        && m.getReleaseDate().getYear() <= thisYear - 10
                        && rating(m) >= 7.0 && votes(m) >= median).collect(Collectors.toList());
            case "FEELGOOD":
                return byGenre(pool, "Comedy,Romance,Musical,Family,Animation").stream()
                        .filter(m -> rating(m) >= 6.5).collect(Collectors.toList());
            case "FLOP_GOOD":
                return pool.stream().filter(m -> m.getBudget() != null && m.getBudget() > 0
                        && revenue(m) > 0 && revenue(m) < m.getBudget() && rating(m) >= 7.0).collect(Collectors.toList());
            case "UNDERRATED":
                return pool.stream().filter(m -> rating(m) >= 7.0 && votes(m) > 0 && votes(m) <= median)
                        .collect(Collectors.toList());
            case "SEQUEL":
                notice[0] = "Sequels are found by looking at the title, so a few may be missing.";
                return pool.stream().filter(m -> m.getTitle() != null && SEQUEL.matcher(m.getTitle()).find())
                        .collect(Collectors.toList());
            case "REMAKE":
                notice[0] = "Remakes are found by looking at the description, so a few may be missing.";
                return pool.stream().filter(m -> ((m.getOverview() == null ? "" : m.getOverview()) + " "
                        + (m.getTitle() == null ? "" : m.getTitle())).toLowerCase().contains("remake"))
                        .collect(Collectors.toList());
            case "MULTISTAR":
                return pool.stream().filter(m -> m.getActors() != null && m.getActors().size() >= 3)
                        .collect(Collectors.toList());
            case "DEBUT": {
                Map<String, Integer> filmCount = new HashMap<>();
                for (MovieResponse m : pool)
                    if (m.getDirectors() != null)
                        for (String d : m.getDirectors()) filmCount.merge(d, 1, Integer::sum);
                return pool.stream().filter(m -> m.getDirectors() != null && !m.getDirectors().isEmpty()
                        && m.getDirectors().stream().allMatch(d -> filmCount.getOrDefault(d, 0) == 1))
                        .collect(Collectors.toList());
            }
            default:
                return pool;
        }
    }

    private int medianVotes(List<MovieResponse> pool) {
        List<Integer> v = pool.stream().map(MovieResponse::getVoteCount)
                .filter(Objects::nonNull).filter(x -> x > 0).sorted().collect(Collectors.toList());
        return v.isEmpty() ? 0 : v.get(v.size() / 2);
    }

    private double rating(MovieResponse m) { return m.getRating() == null ? 0 : m.getRating(); }
    private long revenue(MovieResponse m) { return m.getRevenue() == null ? 0 : m.getRevenue(); }
    private int votes(MovieResponse m) { return m.getVoteCount() == null ? 0 : m.getVoteCount(); }

    private List<MovieResponse> filterYears(List<MovieResponse> in, Integer from, Integer to) {
        if (from == null && to == null) return in;
        return in.stream().filter(m -> {
            if (m.getReleaseDate() == null) return false;
            int y = m.getReleaseDate().getYear();
            return (from == null || y >= from) && (to == null || y <= to);
        }).collect(Collectors.toList());
    }

    /** rating stats per actor / director name from the (year filtered) movie pool */
    private Map<String, double[]> personStats(List<MovieResponse> pool) {
        Map<String, double[]> stats = new HashMap<>();
        for (MovieResponse m : pool) {
            if (rating(m) <= 0) continue;
            if (m.getActors() != null) for (String a : m.getActors()) addStat(stats, a, rating(m));
            if (m.getDirectors() != null) for (String d : m.getDirectors()) addStat(stats, d, rating(m));
        }
        return stats;
    }

    private void addStat(Map<String, double[]> map, String name, double rating) {
        double[] s = map.computeIfAbsent(name, k -> new double[2]);
        s[0] += rating; s[1] += 1;
    }

    // ── Lot order ─────────────────────────────────────────────────────────────

    private List<AuctionLotDto> orderLots(List<AuctionLotDto> lots, String mode) {
        List<AuctionLotDto> list = new ArrayList<>(lots);
        String m = mode == null ? "RANDOM" : mode;
        switch (m) {
            case "HIGH_TO_LOW":
                list.sort((a, b) -> Integer.compare(b.power, a.power));
                break;
            case "LOW_TO_HIGH":
                list.sort((a, b) -> Integer.compare(a.power, b.power));
                break;
            case "NEWEST_FIRST":
                list.sort((a, b) -> compareYear(b, a));
                break;
            case "OLDEST_FIRST":
                list.sort((a, b) -> compareYear(a, b));
                break;
            case "MIXED_TIERS": {
                list.sort((a, b) -> Integer.compare(b.power, a.power));
                int half = list.size() / 2;
                List<AuctionLotDto> high = new ArrayList<>(list.subList(0, half));
                List<AuctionLotDto> low = new ArrayList<>(list.subList(half, list.size()));
                Collections.shuffle(high);
                Collections.shuffle(low);
                List<AuctionLotDto> mixed = new ArrayList<>();
                int i = 0, j = 0;
                while (i < high.size() || j < low.size()) {
                    if (i < high.size()) mixed.add(high.get(i++));
                    if (j < low.size()) mixed.add(low.get(j++));
                }
                return mixed;
            }
            default:
                Collections.shuffle(list);
        }
        return list;
    }

    /** a before b when a is older; items without a year (people) go to the end */
    private int compareYear(AuctionLotDto a, AuctionLotDto b) {
        if (a.year == null && b.year == null) return Integer.compare(b.power, a.power);
        if (a.year == null) return 1;
        if (b.year == null) return -1;
        int c = Integer.compare(a.year, b.year);
        return c != 0 ? c : Integer.compare(b.power, a.power);
    }

    // ── Cached data (keeps start and bids fast) ───────────────────────────────

    private List<MovieResponse> moviePool(String lang, Long genreId) {
        String key = lang + "|" + genreId;
        CachedPool c = poolCache.get(key);
        if (c != null && System.currentTimeMillis() - c.at < CACHE_TTL_MS) return c.movies;
        List<MovieResponse> list = new ArrayList<>(movieService.getMoviesForGame(lang, genreId, null, null, true));
        poolCache.put(key, new CachedPool(list));
        return list;
    }

    private People people() {
        People p = peopleCache;
        if (p != null && System.currentTimeMillis() - p.at < CACHE_TTL_MS) return p;
        People fresh = new People();
        try {
            fresh.actors = new ArrayList<>(actorRepository.findAll());
            fresh.directors = new ArrayList<>(directorRepository.findAll());
        } catch (Exception ignored) {}
        for (Actor a : fresh.actors)
            if (a.getName() != null && a.getProfilePath() != null) fresh.imageByName.putIfAbsent(a.getName().toLowerCase(), a.getProfilePath());
        for (Director d : fresh.directors)
            if (d.getName() != null && d.getProfilePath() != null) fresh.imageByName.putIfAbsent(d.getName().toLowerCase(), d.getProfilePath());
        peopleCache = fresh;
        return fresh;
    }

    private List<Person> seedPersons(String key, People db) {
        List<String> names = new ArrayList<>();
        if ("singer_all".equals(key)) {
            names.addAll(seed.getOrDefault("singer_male", List.of()));
            names.addAll(seed.getOrDefault("singer_female", List.of()));
        } else {
            names.addAll(seed.getOrDefault(key, List.of()));
        }
        List<Person> out = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            Person p = new Person();
            p.name = names.get(i);
            p.seedPower = Math.max(55, 96 - i * 3);   // the order in the seed list decides the power
            p.image = db.imageByName.get(p.name.toLowerCase());
            out.add(p);
        }
        return out;
    }

    private void addDb(Map<String, Person> map, String name, String image, Double popularity) {
        if (name == null || name.isEmpty()) return;
        map.computeIfAbsent(name.toLowerCase(), k -> {
            Person p = new Person();
            p.name = name; p.image = image; p.popularity = popularity;
            return p;
        });
    }

    private Map<String, List<String>> loadSeed() {
        try (InputStream in = new ClassPathResource("auction-seed.json").getInputStream()) {
            return new ObjectMapper().readValue(in, new TypeReference<Map<String, List<String>>>() {});
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private long baseFor(String type) {
        switch (type) {
            case "ACTOR": return 8L;
            case "MOVIE": return 5L;
            default: return 6L;
        }
    }

    private Long parseGenre(String genreIds) {
        if (genreIds == null || genreIds.isEmpty()) return null;
        try { return Long.parseLong(genreIds.split(",")[0]); } catch (Exception e) { return null; }
    }

    private Integer validYear(Integer y) {
        return y != null && y >= 1900 && y <= 2100 ? y : null;
    }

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
        dto.paused = state.paused;
        dto.notice = state.notice;
        dto.players = getPlayerResponses(room.getId());
        dto.soldItems = "COMPLETED".equals(state.phase) ? new ArrayList<>(state.soldItems) : new ArrayList<>();
        dto.lastResult = state.lastResult;
        dto.totalSlots = state.lots.size();
        dto.currentSlot = Math.min(state.currentSlot + 1, state.lots.size());
        dto.currentHighestBid = state.currentHighestBid;
        dto.currentHighestBidder = state.currentHighestBidder;
        dto.quota = state.quota; dto.maxBase = state.maxBase;
        dto.soldCount = state.soldCount; dto.totalToSell = state.totalToSell;
        long now = System.currentTimeMillis();
        if ("BIDDING".equals(state.phase))
            dto.timeRemainingMs = state.paused ? state.pausedRemainingMs : Math.max(0, state.bidDeadlineMs - now);
        else
            dto.timeRemainingMs = 0L;
        if (!"COMPLETED".equals(state.phase) && state.currentSlot < state.lots.size())
            dto.currentLot = state.lots.get(state.currentSlot);
        return dto;
    }

    private List<AuctionPlayerResponse> getPlayerResponses(Long roomId) {
        // two queries for the whole room, not one per player
        Map<Long, List<AuctionBid>> bidsByWinner = auctionBidRepository.findByRoomWithWinner(roomId).stream()
                .collect(Collectors.groupingBy(b -> b.getWinner().getId()));
        return auctionPlayerRepository.findByAuctionRoomId(roomId).stream().map(p -> {
            AuctionPlayerResponse r = new AuctionPlayerResponse();
            r.id = p.getId(); r.username = p.getUsername();
            r.remainingBudget = p.getRemainingBudget(); r.isHost = p.getIsHost();
            r.wonItems = bidsByWinner.getOrDefault(p.getId(), new ArrayList<>()).stream().map(b -> {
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
        AuctionCategories.Cat cat = AuctionCategories.get(room.getCategoryId());
        r.categoryId = cat.id; r.categoryLabel = cat.label; r.categoryNote = cat.note;
        r.yearFrom = room.getYearFrom(); r.yearTo = room.getYearTo();
        r.itemsPerPlayer = room.getItemsPerPlayer() == null ? 5 : room.getItemsPerPlayer();
        r.shuffleMode = room.getShuffleMode() == null ? "RANDOM" : room.getShuffleMode();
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
