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
import java.util.concurrent.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Movie Auction (IPL style). The host picks a category (Best Hero, Best Movie, Best Director ...),
 * a release year range and a lot order. All bidding decisions are made here on the server.
 */
@Service
public class AuctionService {

    private static final long SOLD_DISPLAY_MS = 4000L;      // how long "SOLD" is shown
    private static final int MAX_UNSOLD_PASSES = 3;         // stop if nobody bids for 3 full rounds
    private static final long KEEP_COMPLETED_MS = 60L * 60 * 1000;
    private static final long CACHE_TTL_MS = 5L * 60 * 1000;
    private static final long HUNDRED_CR_USD = 12_000_000L; // about 100 crore rupees
    private static final long LEVEL_BREAK_MS = 60_000L;     // pause between two levels (the host can start the next one earlier)
    private static final int MAX_LEVELS = 8;
    private static final int MIN_VOTES = 5;                 // movies with fewer reviews count as "rating n/a"
    private static final int MIN_RELEVANCE = 80;            // an item must be at least 80% like the category
    private static final double PRIOR_VOTES = 100.0;        // weight used to turn reviews into power
    private static final int WARM_PAGES = 3;                // TMDB pages fetched per background run
    private static final long WARM_COOLDOWN_MS = 30L * 60 * 1000;
    private static final String[] NOT_LIGHT = {"Comedy", "Family", "Animation", "Music"};
    private static final Map<String, String[]> GENRE_CONFLICTS = Map.ofEntries(
            Map.entry("movie_love", new String[]{"Horror", "War", "Crime"}),
            Map.entry("movie_action", new String[]{"Animation"}),
            Map.entry("movie_comedy", new String[]{"Horror", "War", "Crime"}),
            Map.entry("movie_thriller", new String[]{"Comedy", "Romance", "Animation"}),
            Map.entry("movie_horror", new String[]{"Comedy", "Romance", "Animation"}),
            Map.entry("movie_family", new String[]{"Horror", "Crime", "War", "Thriller", "Action"}),
            Map.entry("uniq_mind", NOT_LIGHT),
            Map.entry("uniq_goose", NOT_LIGHT),
            Map.entry("uniq_ending", new String[]{"Animation"}),
            Map.entry("uniq_dark", new String[]{"Comedy", "Family", "Animation", "Music", "Romance"}),
            Map.entry("uniq_psych", NOT_LIGHT),
            Map.entry("uniq_visual", new String[0]));

    /** The Unique categories: genres that fit, genres that must also be there, and the review power needed. */
    private static class Theme {
        final String[] any, all; final int minPower;
        Theme(String[] any, String[] all, int minPower) { this.any = any; this.all = all; this.minPower = minPower; }
    }
    private static final Map<String, Theme> THEMES = Map.of(
            "mind_blowing", new Theme(new String[]{"mystery", "science", "thriller", "fantasy"}, new String[0], 72),
            "goosebumps", new Theme(new String[]{"thriller", "horror", "action", "war", "mystery"}, new String[0], 70),
            "perfect_endings", new Theme(new String[]{"drama", "thriller", "mystery", "romance", "war"}, new String[0], 76),
            "dark_stories", new Theme(new String[]{"crime", "war", "horror", "mystery"}, new String[0], 66),
            "psychological", new Theme(new String[]{"mystery", "drama", "horror", "science"}, new String[]{"thriller"}, 66),
            "visual", new Theme(new String[]{"fantasy", "science", "adventure", "animation", "history", "war"}, new String[0], 68));
    // Indian languages and en = Hollywood (English). "all" (Mixed) means every one of them.
    private static final String[] ALL_LANGUAGES = {"ta", "te", "ml", "kn", "hi", "en"};
    private static final String[] INDIAN_LANGUAGES = {"ta", "te", "ml", "kn", "hi"};   // "indian": all Indian languages, no Hollywood
    private static final Set<String> SUPPORTED_LANGUAGES = Set.of(ALL_LANGUAGES);
    private static final String KEY_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // no 0/O/1/I to avoid mistakes
    private static final int MAX_WRONG_KEYS = 8;                                // then the player is locked for a while
    private static final long LOCK_MS = 10L * 60 * 1000;
    private final Map<String, long[]> wrongKeys = new ConcurrentHashMap<>();    // room|name -> {count, first failure time}
    private final java.security.SecureRandom secureRandom = new java.security.SecureRandom();

    // chat and reactions (kept in memory, the last messages of every room)
    private static final Map<String, String> REACTIONS = new LinkedHashMap<>();   // without the invisible selector -> shown emoji
    static {
        for (String e : new String[]{"🔥", "😂", "👏", "😮", "😡", "😢", "❤️", "🔨"}) REACTIONS.put(e.replace("\uFE0F", ""), e);
    }
    private static final int CHAT_MAX_CHARS = 200;
    // GIFs may come only from these sites (no tracking links, no unknown servers)
    private static final Set<String> GIF_HOSTS = Set.of("i.giphy.com", "media.giphy.com", "c.tenor.com", "media.tenor.com");
    private static final int CHAT_KEEP = 100;
    private final Map<String, Deque<SocialMessage>> chats = new ConcurrentHashMap<>();
    private final Map<String, Long> lastSocialAt = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong socialSeq = new java.util.concurrent.atomic.AtomicLong();

    /** Related genres, with how similar they are to the category (percent). Only used when exact movies run out. */
    private static final Map<String, String[][]> RELATED_GENRES = Map.ofEntries(
            Map.entry("movie_love", new String[][]{{"Drama", "80"}, {"Comedy", "75"}}),
            Map.entry("movie_action", new String[][]{{"Thriller", "80"}, {"Adventure", "80"}, {"Crime", "75"}}),
            Map.entry("movie_comedy", new String[][]{{"Family", "80"}, {"Romance", "75"}}),
            Map.entry("movie_thriller", new String[][]{{"Crime", "85"}, {"Mystery", "85"}, {"Action", "75"}}),
            Map.entry("movie_horror", new String[][]{{"Thriller", "80"}, {"Mystery", "75"}}),
            Map.entry("movie_family", new String[][]{{"Comedy", "75"}}),
            Map.entry("uniq_mind", new String[][]{{"Adventure", "75"}, {"Crime", "75"}}),
            Map.entry("uniq_goose", new String[][]{{"Crime", "75"}, {"Adventure", "75"}}),
            Map.entry("uniq_ending", new String[][]{{"Crime", "75"}, {"Comedy", "75"}}),
            Map.entry("uniq_dark", new String[][]{{"Thriller", "80"}, {"Drama", "75"}}),
            Map.entry("uniq_psych", new String[][]{{"Crime", "80"}, {"Horror", "75"}}),
            Map.entry("uniq_visual", new String[][]{{"Action", "75"}, {"Music", "75"}}));
    private static final int MIN_RELATED = 75;              // related genre movies must be at least 75% like the category
    private static final Map<String, String> TMDB_GENRE_IDS = Map.of(
            "romance", "10749", "action", "28", "comedy", "35", "thriller", "53", "horror", "27",
            "family", "10751", "drama", "18", "animation", "16");
    // the same shuffle types as the Blind Ranking game, plus a few auction orders
    private static final Set<String> SHUFFLES = Set.of(
            "NORMAL", "SMART", "COMPLETELY_RANDOM", "CLASSIC_BLIND", "REVERSE", "DIFFICULTY", "ERA", "BUDGET", "ACTOR", "DIRECTOR",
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
    // name lists by source: tamil, other (Telugu / Malayalam / Kannada ...), bollywood, hollywood
    private final Map<String, Map<String, List<String>>> seedBySource;
    private final Map<String, String> personImages = new ConcurrentHashMap<>();   // name -> TMDB photo ("" = none found)

    // background fetching of more movies (one thread, so TMDB is never hit in parallel)
    private final ExecutorService feeder = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "auction-feeder");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, Future<?>> warming = new ConcurrentHashMap<>();   // room code -> running fetch
    private final Map<String, Long> warmedAt = new ConcurrentHashMap<>();
    private final Map<String, Integer> nextPage = new ConcurrentHashMap<>();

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
        this.seedBySource = loadSeed();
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
        public Long startPrice; public Integer bidStep; public Integer extendSeconds;
        public List<AuctionPlayerResponse> players;
        public String playerToken; public Boolean isHost;
        public String rejoinKey;   // only sent to the player it belongs to
        public List<LevelInfo> levels;
    }

    public static class AuctionPlayerResponse {
        public Long id; public String username; public Long remainingBudget;
        public Boolean isHost; public Integer totalPower;
        public List<WonItemDto> wonItems;
    }

    public static class WonItemDto {
        public String type; public String name; public String image;
        public Integer power; public Long bidAmount; public Integer level;
    }

    public static class AuctionLotDto {
        public String type; public String name; public volatile String imagePath;
        public String subtitle; public Integer power; public Long basePrice; public Integer year;
        public Integer round = 1;   // 2 or more = this item came back because it was unsold
        public String key;          // m:<movie id> or p:<name>, used so the next auction is different
        public transient String mainActor, mainDirector;   // used by the Actor / Director shuffle only
        public transient Long budget;                      // used by the Budget shuffle only
    }

    public static class SoldItemDto {
        public Integer slot; public String type; public String name; public String imagePath;
        public Integer power; public String winner; public Long amount; public Integer level;
    }

    public static class AuctionStateDto {
        public String roomCode; public String phase;   // WAITING, BIDDING, SOLD, COMPLETED
        public AuctionLotDto currentLot; public Integer currentSlot; public Integer totalSlots;
        public Long currentHighestBid; public String currentHighestBidder;
        public Long timeRemainingMs; public Boolean paused; public String notice;
        public Integer quota; public Long maxBase; public Integer soldCount; public Integer totalToSell;
        public Integer levelNumber; public Integer levelCount; public String levelLabel; public String nextLevelLabel;
        public Long futureReserve;   // money a player must keep for the items of the next levels
        public SoldItemDto lastResult;
        public List<AuctionPlayerResponse> players;
        public List<SoldItemDto> soldItems;
    }

    public static class CreateAuctionRequest {
        public String username; public String roomName; public String language;
        public String genreIds; public Integer totalMovies; public Long budgetPerPlayer;
        public Integer bidDurationSeconds; public Integer maxPlayers;
        public String categoryId; public Integer yearFrom; public Integer yearTo; public String shuffleMode;
        public List<LevelConfig> levels;   // one entry per level (if empty, the fields above are the only level)
        public Integer itemsPerPlayer;
        public Long startPrice; public Integer bidStep; public Integer extendSeconds;
    }

    /** One level of an auction: its own category, language, items per player, years and order. */
    public static class LevelConfig {
        public String categoryId; public String language; public Integer itemsPerPlayer;
        public Integer yearFrom; public Integer yearTo; public String shuffleMode;
    }

    public static class LevelInfo {
        public Integer number; public String categoryId; public String categoryLabel; public String language;
        public Integer itemsPerPlayer; public Integer yearFrom; public Integer yearTo; public String shuffleMode;
    }

    static class LevelPlan {
        LevelConfig config; String label; List<AuctionLotDto> lots = new ArrayList<>();
        int quota; long maxBase; int totalToSell; String notice;
    }

    private static class PlansResult {
        List<LevelPlan> plans = new ArrayList<>(); String problem;
    }

    /** A chat line or an emoji reaction, sent to everyone in the room. */
    public static class SocialMessage {
        public String id; public String type;   // CHAT or REACTION
        public String username; public String text; public String emoji; public Long at;
        public String gif;                       // a Giphy or Tenor GIF link, checked by the server
    }

    /** A downloadable results file. It never contains the power points. */
    public static class ResultFile {
        public String filename; public String contentType; public byte[] bytes;
    }

    public static class RejoinRequest {
        public String username; public String roomCode; public String rejoinKey;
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
        public int bidDurationSeconds = 15;
        public long extendMs = 5000L;     // added by every bid
        public long maxTimerMs = 15000L;  // the clock never shows more than the bid timer
        public long bidStep = 1;          // smallest raise
        public int quota = 1000;          // items every player must buy
        public long maxBase = 8;          // highest base price in this auction
        public int totalToSell = 0;       // quota x players
        public int soldCount = 0;
        public int unsoldRun = 0;         // unsold items in a row
        public Map<String, Integer> wonCount = new HashMap<>();   // player token -> items bought
        public boolean paused = false;
        public long pausedRemainingMs = 0;
        public String notice = null;
        public List<LevelPlan> plans = new ArrayList<>();   // every level, built when the auction starts
        public int levelIndex = 0;
        public long breakUntilMs = 0;                       // end of the break between two levels
        public long futureReserve = 0;                      // money to keep for the items of later levels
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
        room.setGenreIds(req.genreIds);
        List<LevelConfig> levels = cleanLevels(req);
        LevelConfig first = levels.get(0);
        room.setLanguage(first.language);
        room.setCategoryId(first.categoryId);
        room.setYearFrom(first.yearFrom);
        room.setYearTo(first.yearTo);
        room.setShuffleMode(first.shuffleMode);
        room.setItemsPerPlayer(first.itemsPerPlayer);
        room.setLevels(encodeLevels(levels));
        int perPlayer = levels.stream().mapToInt(l -> l.itemsPerPlayer).sum();   // items one player buys in all levels
        room.setTotalMovies(Math.min(100, perPlayer * clamp(req.maxPlayers, 2, 20, 8)));
        // purse, starting price, timer, extra seconds and bid step are all typed by the host
        long purse = req.budgetPerPlayer != null && req.budgetPerPlayer >= 1 ? Math.min(req.budgetPerPlayer, 1_000_000L) : 100L;
        room.setBudgetPerPlayer(purse);
        Long startPrice = req.startPrice != null && req.startPrice >= 1 ? Math.min(req.startPrice, 100_000L) : null;
        room.setStartPrice(startPrice);
        long minPrice = startPrice != null ? startPrice : 8L;
        if (purse < perPlayer * minPrice)
            throw new IllegalStateException("Purse is too small: it must be at least " + (perPlayer * minPrice)
                    + " (" + perPlayer + " items each in all levels x starting price " + minPrice + "). Raise the purse or lower the starting price.");
        room.setBidDurationSeconds(clamp(req.bidDurationSeconds, 5, 120, 15));
        room.setExtendSeconds(clamp(req.extendSeconds, 0, 30, 5));
        room.setBidStep(clamp(req.bidStep, 1, 1000, 1));
        room.setMaxPlayers(clamp(req.maxPlayers, 2, 20, 8));

        String hostToken = UUID.randomUUID().toString();
        room.setHostPlayerToken(hostToken);
        room = auctionRoomRepository.save(room);

        AuctionPlayer host = new AuctionPlayer();
        host.setUsername(req.username.trim());
        host.setPlayerToken(hostToken);
        host.setAuctionRoom(room);
        host.setIsHost(true);
        String hostKey = newRejoinKey();
        host.setRejoinKey(hostKey);
        host.setRemainingBudget(room.getBudgetPerPlayer());
        auctionPlayerRepository.save(host);

        // fetch more movies for this category and year range in the background, so the auction has fresh ones
        for (LevelConfig lc : levels)
            warmUp(room.getRoomCode(), lc.language, lc.categoryId, lc.yearFrom, lc.yearTo, false);

        AuctionRoomResponse created = buildRoomResponse(room, hostToken, true);
        created.rejoinKey = hostKey;
        return created;
    }

    @Transactional
    public AuctionRoomResponse joinRoom(JoinAuctionRequest req) {
        if (req.username == null || req.username.trim().isEmpty())
            throw new IllegalStateException("Username is required");
        AuctionRoom room = findRoom(req.roomCode);
        if (room.getStatus() != AuctionRoom.AuctionStatus.WAITING)
            throw new IllegalStateException("Auction has already started. If you were already in it, use \"Rejoin with your secret key\".");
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
        String key = newRejoinKey();
        player.setRejoinKey(key);
        player.setRemainingBudget(room.getBudgetPerPlayer());
        auctionPlayerRepository.save(player);

        AuctionRoomResponse joined = buildRoomResponse(room, token, false);
        joined.rejoinKey = key;
        return joined;
    }

    /**
     * A player who left (closed the tab, lost the connection, changed phone) comes back with the room code,
     * the name and the secret key shown to them when they joined. Works at any time, also during the auction.
     */
    public AuctionRoomResponse rejoin(RejoinRequest req) {
        if (req.username == null || req.username.trim().isEmpty() || req.rejoinKey == null || req.rejoinKey.trim().isEmpty())
            throw new IllegalStateException("Enter your name and your secret key");
        AuctionRoom room = findRoom(req.roomCode);
        String name = req.username.trim();
        String lockKey = room.getRoomCode() + "|" + name.toLowerCase();

        long now = System.currentTimeMillis();
        long[] fails = wrongKeys.get(lockKey);
        if (fails != null && fails[0] >= MAX_WRONG_KEYS && now - fails[1] < LOCK_MS)
            throw new IllegalStateException("Too many wrong keys. Try again in a few minutes.");

        AuctionPlayer player = auctionPlayerRepository.findByAuctionRoomId(room.getId()).stream()
                .filter(p -> p.getUsername().equalsIgnoreCase(name)).findFirst().orElse(null);
        String given = req.rejoinKey.trim().toUpperCase().replaceAll("[^A-Z0-9]", "");
        boolean ok = player != null && player.getRejoinKey() != null
                && java.security.MessageDigest.isEqual(given.getBytes(), player.getRejoinKey().getBytes());
        if (!ok) {
            long[] f = (fails == null || now - fails[1] >= LOCK_MS) ? new long[]{0, now} : fails;
            f[0]++;
            wrongKeys.put(lockKey, f);
            throw new IllegalStateException("Wrong name or secret key");
        }
        wrongKeys.remove(lockKey);

        AuctionRoomResponse back = buildRoomResponse(room, player.getPlayerToken(), Boolean.TRUE.equals(player.getIsHost()));
        back.rejoinKey = player.getRejoinKey();
        return back;
    }

    private String newRejoinKey() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(KEY_CHARS.charAt(secureRandom.nextInt(KEY_CHARS.length())));
        return sb.toString();
    }

    public AuctionRoomResponse getRoomByCode(String code) {
        return buildRoomResponse(findRoom(code), null, false);
    }

    // ── Auction flow ──────────────────────────────────────────────────────────

    public AuctionStateDto startAuction(String roomCode, String hostToken) {
        AuctionRoom room = findRoom(roomCode);
        AuctionPlayer host = auctionPlayerRepository.findByPlayerToken(hostToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!Boolean.TRUE.equals(host.getIsHost()) || !host.getAuctionRoom().getId().equals(room.getId()))
            throw new IllegalStateException("Only the host can start the auction");
        if (room.getStatus() != AuctionRoom.AuctionStatus.WAITING)
            throw new IllegalStateException("Auction has already started");

        int players = (int) auctionPlayerRepository.countByAuctionRoomId(room.getId());
        List<LevelConfig> levels = decodeLevels(room);

        PlansResult built = buildPlans(room, levels, players);
        if (built.problem != null) {
            // not enough matching items yet: wait a little for the background fetch from TMDB, then try again once
            for (LevelConfig lc : levels)
                warmUp(room.getRoomCode(), lc.language, lc.categoryId, lc.yearFrom, lc.yearTo, true);
            waitFor(warming.get(room.getRoomCode()), 8000);
            poolCache.clear();
            built = buildPlans(room, levels, players);
        }
        if (built.problem != null) throw new IllegalStateException(built.problem);
        List<LevelPlan> plans = built.plans;

        // the purse must be enough to buy every player's items in all levels
        long need = plans.stream().mapToLong(p -> p.quota * p.maxBase).sum();
        if (room.getBudgetPerPlayer() < need)
            throw new IllegalStateException("Purse is too small for all levels: every player needs at least " + need
                    + " to buy the items. Create the auction with a bigger purse.");

        // remember these items, so the next auction gets different ones
        String keys = plans.stream().flatMap(p -> p.lots.stream()).map(l -> l.key).filter(Objects::nonNull)
                .collect(Collectors.joining(","));
        room.setLotKeys(keys.length() > 3900 ? keys.substring(0, keys.lastIndexOf(',', 3900)) : keys);
        room.setTotalMovies(plans.stream().mapToInt(p -> p.totalToSell).sum());

        room.setStatus(AuctionRoom.AuctionStatus.ACTIVE);
        auctionRoomRepository.save(room);

        AuctionState state = new AuctionState();
        state.plans = plans;
        state.bidDurationSeconds = room.getBidDurationSeconds();
        state.extendMs = (room.getExtendSeconds() == null ? 5 : room.getExtendSeconds()) * 1000L;
        state.maxTimerMs = state.bidDurationSeconds * 1000L;
        state.bidStep = room.getBidStep() == null ? 1 : room.getBidStep();
        beginLevel(state, 0, System.currentTimeMillis());
        auctionStates.put(room.getRoomCode(), state);
        lookUpPhotos(plans);   // photos of actors, directors ... appear a few seconds later

        return buildStateDto(room.getRoomCode(), room, state);
    }

    /** Builds the items of every level. Items used by an earlier level are not used again. */
    private PlansResult buildPlans(AuctionRoom room, List<LevelConfig> levels, int players) {
        PlansResult out = new PlansResult();
        Set<String> blocked = new HashSet<>();
        for (int i = 0; i < levels.size(); i++) {
            LevelConfig lc = levels.get(i);
            AuctionCategories.Cat cat = AuctionCategories.get(lc.categoryId);
            String where = levels.size() > 1 ? "Level " + (i + 1) + " (" + cat.label + "): " : "";
            LotsResult res = buildLots(lc, room.getGenreIds(), lc.itemsPerPlayer * players, blocked);
            if (res.lots.isEmpty()) {
                out.problem = where + "No \"" + cat.label + "\" items found for these settings yet. We are fetching more from TMDB: "
                        + "wait about 30 seconds and press Start again, or widen the year range.";
                return out;
            }
            int quota = Math.min(lc.itemsPerPlayer, res.lots.size() / players);   // every player buys the same number
            if (quota < 1) {
                out.problem = where + "Not enough items for " + players + " players. Try another category, language or year range.";
                return out;
            }
            if (quota < lc.itemsPerPlayer)
                res.notices.add("Only enough items for " + quota + " per player, so every player buys " + quota + ".");
            LevelPlan plan = new LevelPlan();
            plan.config = lc;
            plan.label = cat.label;
            plan.lots = new ArrayList<>(res.lots.subList(0, quota * players));
            if (room.getStartPrice() != null)
                for (AuctionLotDto l : plan.lots) l.basePrice = room.getStartPrice();
            plan.quota = quota;
            plan.totalToSell = quota * players;
            plan.maxBase = plan.lots.stream().mapToLong(l -> l.basePrice).max().orElse(8L);
            plan.notice = res.notices.isEmpty() ? null : (where + String.join(" ", res.notices));
            for (AuctionLotDto l : plan.lots) if (l.key != null) blocked.add(l.key);
            out.plans.add(plan);
        }
        return out;
    }

    /** Starts a level: its items, its quota, and the money players must keep for the later levels. */
    private void beginLevel(AuctionState state, int index, long now) {
        LevelPlan plan = state.plans.get(index);
        state.levelIndex = index;
        state.lots = plan.lots;
        state.quota = plan.quota;
        state.maxBase = plan.maxBase;
        state.totalToSell = plan.totalToSell;
        state.soldCount = 0;
        state.unsoldRun = 0;
        state.wonCount = new HashMap<>();
        state.currentSlot = 0;
        state.currentHighestBid = 0;
        state.currentHighestBidder = null;
        state.currentHighestBidderToken = null;
        state.lastResult = null;
        state.notice = plan.notice;
        long reserve = 0;
        for (int j = index + 1; j < state.plans.size(); j++) reserve += state.plans.get(j).quota * state.plans.get(j).maxBase;
        state.futureReserve = reserve;
        state.phase = "BIDDING";
        state.bidDeadlineMs = now + state.bidDurationSeconds * 1000L;
    }

    /** The host starts the next level without waiting for the break to end. */
    public AuctionStateDto startNextLevel(String roomCode, String hostToken) {
        AuctionRoom room = findRoom(roomCode);
        AuctionState state = auctionStates.get(room.getRoomCode());
        if (state == null) throw new IllegalStateException("Auction has not started");
        AuctionPlayer host = auctionPlayerRepository.findByPlayerToken(hostToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!Boolean.TRUE.equals(host.getIsHost()) || !host.getAuctionRoom().getId().equals(room.getId()))
            throw new IllegalStateException("Only the host can start the next level");
        synchronized (state) {
            if (!"LEVEL_BREAK".equals(state.phase)) throw new IllegalStateException("No level is waiting to start");
            beginLevel(state, state.levelIndex + 1, System.currentTimeMillis());
            return buildStateDto(room.getRoomCode(), room, state);
        }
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
            long min = state.currentHighestBidder == null ? lot.basePrice : state.currentHighestBid + state.bidStep;
            if (amount < min) throw new IllegalStateException("Minimum bid is " + min);
            if (amount > player.getRemainingBudget()) throw new IllegalStateException("Not enough purse left");
            // keep enough money to still buy the rest of your items
            long reserve = (long) Math.max(0, state.quota - won - 1) * state.maxBase + state.futureReserve;
            long maxBid = player.getRemainingBudget() - reserve;
            if (amount > maxBid)
                throw new IllegalStateException("Your max bid is " + Math.max(0, maxBid) + " (keep money for your other items)");

            state.currentHighestBid = amount;
            state.currentHighestBidder = player.getUsername();
            state.currentHighestBidderToken = playerToken;
            // every bid adds the extra seconds the host set, but the clock never shows more than the bid timer
            state.bidDeadlineMs = Math.min(state.bidDeadlineMs + state.extendMs, now + state.maxTimerMs);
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
                    || ("LEVEL_BREAK".equals(s.phase) && now >= s.breakUntilMs)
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
                case "LEVEL_BREAK":
                    if (now >= state.breakUntilMs) {
                        beginLevel(state, state.levelIndex + 1, now);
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
            dto.players = getPlayerResponses(room.getId(), room.getStatus() == AuctionRoom.AuctionStatus.COMPLETED);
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
        res.imagePath = lot.imagePath; res.power = lot.power; res.level = state.levelIndex + 1;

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
            bid.setLevel(res.level);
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
            again.key = lot.key; again.year = lot.year; again.round = (lot.round == null ? 1 : lot.round) + 1;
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
            boolean lastLevel = state.levelIndex + 1 >= state.plans.size();
            if (!allBought) state.notice = lastLevel
                    ? "The auction ended because nobody is bidding on the remaining items."
                    : "Level " + (state.levelIndex + 1) + " ended because nobody is bidding on the remaining items.";
            if (!lastLevel) {
                state.phase = "LEVEL_BREAK";
                state.breakUntilMs = now + LEVEL_BREAK_MS;
                return;
            }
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

    private LotsResult buildLots(LevelConfig lc, String genreIds, int total, Set<String> blocked) {
        AuctionCategories.Cat cat = AuctionCategories.get(lc.categoryId);
        LotsResult out = new LotsResult();

        // only movies that have a real rating from enough reviews (no "rating n/a" movies)
        List<MovieResponse> all = rated(moviePool(lc.language, parseGenre(genreIds)));
        double mean = meanRating(all);
        List<MovieResponse> inYears = filterYears(all, lc.yearFrom, lc.yearTo);
        // movies already used by an earlier level of this auction are not used again
        final List<MovieResponse> pool = blocked.isEmpty() ? inYears
                : inYears.stream().filter(m -> !blocked.contains(movieKey(m))).collect(Collectors.toList());
        boolean yearActive = lc.yearFrom != null || lc.yearTo != null;
        Map<String, double[]> stats = personStats(pool);
        Map<String, Integer> recency = recentKeys(lc.language);
        for (String k : blocked) recency.put(k, -1);
        People db = people();

        switch (cat.kind) {
            case "MIXED":
                out.lots = mixedLots(pool, stats, db, total, recency, mean, lc.language);
                break;
            case "MOVIE_ALL":
                out.lots = movieLots(pool, total, false, recency, mean);
                break;
            case "MOVIE_GENRE":
                out.lots = lotsWithRelated(cat, byGenre(pool, cat.arg, cat.id), pool, total, recency, mean, out.notices, 0);
                break;
            case "MOVIE_THEME": {
                Theme t = THEMES.get(cat.arg);
                out.lots = lotsWithRelated(cat, applyTheme(t, pool, mean), pool, total, recency, mean, out.notices, t.minPower - 5);
                break;
            }
            case "MOVIE_METRIC": {
                boolean[] keepOrder = new boolean[1];
                String[] notice = new String[1];
                List<MovieResponse> list = applyMetric(cat.arg, pool, keepOrder, notice, mean);
                if (notice[0] != null && !list.isEmpty()) out.notices.add(notice[0]);
                out.lots = movieLots(list, total, keepOrder[0], recency, mean);
                break;
            }
            case "PEOPLE_SEED": {
                List<Person> persons = seedPersons(cat.arg, db, lc.language);
                out.lots = personLots(persons, cat.itemType, baseFor(cat.itemType), stats, cat.label, total,
                        yearActive, out.notices, recency);
                break;
            }
            case "DIRECTOR": {
                Map<String, Person> merged = new LinkedHashMap<>();
                for (Person p : seedPersons("director", db, lc.language)) merged.putIfAbsent(p.name.toLowerCase(), p);
                for (Director d : db.directors) addDb(merged, d.getName(), d.getProfilePath(), d.getPopularity());
                out.lots = personLots(new ArrayList<>(merged.values()), "DIRECTOR", 6L, stats, cat.label, total,
                        yearActive, out.notices, recency);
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
                    out.lots = personLots(persons, "ACTOR", 8L, stats, cat.label, total, false, out.notices, recency);
                }
                break;
            }
            default:
                break;
        }

        // No fallback to unrelated items: if fewer items match, the auction simply has fewer items.
        if (!out.lots.isEmpty() && out.lots.size() < total)
            out.notices.add("Only " + out.lots.size() + " items match \"" + cat.label
                    + "\" for these settings, so no unrelated items were added.");

        out.lots = orderLots(out.lots, lc.shuffleMode);
        return out;
    }

    /**
     * Exact genre movies first. If there are not enough, movies from a related genre (at least 75% similar)
     * are added, and the notice says which genre was used. Unrelated movies are never added.
     */
    private List<AuctionLotDto> lotsWithRelated(AuctionCategories.Cat cat, List<MovieResponse> exact, List<MovieResponse> pool,
                                                int total, Map<String, Integer> recency, double mean,
                                                List<String> notices, int relatedMinPower) {
        List<MovieResponse> exactFresh = new ArrayList<>(), exactUsed = new ArrayList<>();
        for (MovieResponse m : exact) (recency.containsKey(movieKey(m)) ? exactUsed : exactFresh).add(m);

        List<AuctionLotDto> lots = new ArrayList<>(movieLots(exactFresh, total, false, recency, mean));
        Set<String> taken = new HashSet<>();
        for (AuctionLotDto l : lots) taken.add(l.key);
        List<String> added = new ArrayList<>();

        // 1) fresh movies of related genres, closest genre first
        addRelated(cat, pool, total, recency, mean, lots, taken, added, false, relatedMinPower);
        // 2) exact movies seen in earlier auctions (longest ago first)
        if (lots.size() < total) {
            List<AuctionLotDto> more = movieLots(exactUsed, total - lots.size(), false, recency, mean);
            for (AuctionLotDto l : more) if (taken.add(l.key)) lots.add(l);
        }
        // 3) related movies seen in earlier auctions
        addRelated(cat, pool, total, recency, mean, lots, taken, added, true, relatedMinPower);

        if (!added.isEmpty())
            notices.add("Only " + exact.size() + " exact \"" + cat.label + "\" movies were found, so "
                    + String.join(", ", added) + " movies were added.");
        return lots;
    }

    private void addRelated(AuctionCategories.Cat cat, List<MovieResponse> pool, int total, Map<String, Integer> recency,
                            double mean, List<AuctionLotDto> lots, Set<String> taken, List<String> added, boolean allowUsed, int minPower) {
        String[][] related = RELATED_GENRES.get(cat.id);
        if (related == null) return;
        String[] conflicts = GENRE_CONFLICTS.getOrDefault(cat.id, new String[0]);
        for (String[] rel : related) {
            if (lots.size() >= total) return;
            int similarity = Integer.parseInt(rel[1]);
            String[] keys = {rel[0].toLowerCase()};
            List<MovieResponse> candidates = new ArrayList<>();
            for (MovieResponse m : pool) {
                if (taken.contains(movieKey(m))) continue;
                if (recency.containsKey(movieKey(m)) != allowUsed) continue;
                if (moviePower(m, mean) < minPower) continue;
                // similarity of the genre x how close the movie is to that genre (fewer genres = closer)
                int score = similarity * genreRelevance(m, keys, conflicts) / 100;
                if (score >= MIN_RELATED) candidates.add(m);
            }
            List<AuctionLotDto> more = movieLots(candidates, total - lots.size(), false, recency, mean);
            int count = 0;
            for (AuctionLotDto l : more) {
                if (!taken.add(l.key)) continue;
                l.subtitle = l.subtitle + " • related genre";
                lots.add(l);
                count++;
            }
            if (count > 0) added.add(count + " " + rel[0] + " (about " + similarity + "% related)");
        }
    }

    private List<AuctionLotDto> mixedLots(List<MovieResponse> pool, Map<String, double[]> stats, People db, int total,
                                          Map<String, Integer> recency, double mean, String language) {
        int nActors = (int) Math.round(total * 0.3);
        int nDirectors = (int) Math.round(total * 0.2);

        Map<String, Person> actors = new LinkedHashMap<>();
        for (String key : List.of("hero", "heroine", "villain", "comedian", "supporting_actor", "supporting_actress"))
            for (Person p : seedPersons(key, db, language)) actors.putIfAbsent(p.name.toLowerCase(), p);
        for (Actor a : db.actors) addDb(actors, a.getName(), a.getProfilePath(), a.getPopularity());

        Map<String, Person> directors = new LinkedHashMap<>();
        for (Person p : seedPersons("director", db, language)) directors.putIfAbsent(p.name.toLowerCase(), p);
        for (Director d : db.directors) addDb(directors, d.getName(), d.getProfilePath(), d.getPopularity());

        List<AuctionLotDto> lots = new ArrayList<>();
        lots.addAll(pickLots(toLots(new ArrayList<>(actors.values()), "ACTOR", 8L, stats, "Actor"), nActors, recency));
        lots.addAll(pickLots(toLots(new ArrayList<>(directors.values()), "DIRECTOR", 6L, stats, "Director"), nDirectors, recency));
        lots.addAll(movieLots(pool, total - lots.size(), false, recency, mean));
        return lots;
    }

    private List<AuctionLotDto> personLots(List<Person> persons, String type, long base,
                                           Map<String, double[]> stats, String label, int total,
                                           boolean yearActive, List<String> notices, Map<String, Integer> recency) {
        if (persons.isEmpty()) return new ArrayList<>();
        List<Person> use = persons;
        if (yearActive) {
            List<Person> active = persons.stream().filter(p -> stats.containsKey(p.name)).collect(Collectors.toList());
            if (active.size() >= 3) use = active;
            else notices.add("The year range only applies to movies for this category.");
        }
        return pickLots(toLots(use, type, base, stats, label), total, recency);
    }

    /** People lots. Ratings are never shown during the auction, so the subtitle has no rating. */
    private List<AuctionLotDto> toLots(List<Person> persons, String type, long base,
                                       Map<String, double[]> stats, String label) {
        List<AuctionLotDto> lots = new ArrayList<>();
        for (Person p : persons) {
            AuctionLotDto l = new AuctionLotDto();
            l.type = type; l.name = p.name; l.imagePath = p.image; l.basePrice = base;
            l.key = "p:" + p.name.toLowerCase();
            double[] s = stats.get(p.name);
            boolean hasStats = s != null && s[1] > 0;
            double avg = hasStats ? s[0] / s[1] : 0;
            l.subtitle = hasStats ? (int) s[1] + (s[1] == 1 ? " film" : " films") : label;
            if (p.seedPower != null) {
                l.power = p.seedPower;
            } else if (hasStats) {
                l.power = (int) Math.min(99, Math.round(avg * 10 + Math.min(s[1], 5)));
            } else {
                double pop = p.popularity == null ? 10 : p.popularity;
                l.power = (int) Math.max(35, Math.min(95, Math.round(40 + pop * 2)));
            }
            lots.add(l);
        }
        return lots;
    }

    /** Picks n lots: items not used in the last auctions first, then the ones used longest ago. */
    private List<AuctionLotDto> pickLots(List<AuctionLotDto> lots, int n, Map<String, Integer> recency) {
        if (n <= 0 || lots.isEmpty()) return new ArrayList<>();
        List<AuctionLotDto> fresh = new ArrayList<>();
        List<AuctionLotDto> used = new ArrayList<>();
        for (AuctionLotDto l : lots) {
            Integer r = recency.get(l.key);
            if (r != null && r < 0) continue;      // used by an earlier level of this auction
            (r != null ? used : fresh).add(l);
        }

        List<AuctionLotDto> sorted = new ArrayList<>(fresh);
        sorted.sort((a, b) -> Integer.compare(b.power, a.power));
        List<AuctionLotDto> top = new ArrayList<>(sorted.subList(0, Math.min(sorted.size(), n * 3)));
        Collections.shuffle(top);
        List<AuctionLotDto> out = new ArrayList<>(top.subList(0, Math.min(n, top.size())));

        if (out.size() < n) {
            used.sort((a, b) -> Integer.compare(recency.get(b.key), recency.get(a.key)));
            for (AuctionLotDto l : used) { if (out.size() >= n) break; out.add(l); }
        }
        return out;
    }

    private List<AuctionLotDto> movieLots(List<MovieResponse> candidates, int total, boolean keepOrder,
                                          Map<String, Integer> recency, double mean) {
        List<AuctionLotDto> lots = new ArrayList<>();
        if (total <= 0) return lots;
        List<MovieResponse> fresh = new ArrayList<>();
        List<MovieResponse> used = new ArrayList<>();
        for (MovieResponse m : candidates) {
            if (m.getTitle() == null || m.getTitle().isEmpty()) continue;
            (recency.containsKey(movieKey(m)) ? used : fresh).add(m);
        }

        List<MovieResponse> chosen;
        if (keepOrder) {
            chosen = new ArrayList<>(fresh.subList(0, Math.min(fresh.size(), total)));   // already in metric order
        } else {
            fresh.sort((a, b) -> Integer.compare(moviePower(b, mean), moviePower(a, mean)));
            List<MovieResponse> top = new ArrayList<>(fresh.subList(0, Math.min(fresh.size(), total * 3)));
            Collections.shuffle(top);
            chosen = new ArrayList<>(top.subList(0, Math.min(total, top.size())));
        }
        if (chosen.size() < total) {
            used.sort((a, b) -> Integer.compare(recency.get(movieKey(b)), recency.get(movieKey(a))));
            for (MovieResponse m : used) { if (chosen.size() >= total) break; chosen.add(m); }
        }
        for (MovieResponse m : chosen) lots.add(movieLot(m, mean));
        return lots;
    }

    private AuctionLotDto movieLot(MovieResponse m, double mean) {
        AuctionLotDto l = new AuctionLotDto();
        l.type = "MOVIE"; l.name = m.getTitle(); l.imagePath = m.getPosterPath(); l.basePrice = 5L;
        l.power = moviePower(m, mean);
        l.year = m.getReleaseDate() == null ? null : m.getReleaseDate().getYear();
        l.key = movieKey(m);
        l.mainActor = m.getActors() == null || m.getActors().isEmpty() ? null : m.getActors().get(0);
        l.mainDirector = m.getDirectors() == null || m.getDirectors().isEmpty() ? null : m.getDirectors().get(0);
        l.budget = m.getBudget();
        String genres = m.getGenres() == null ? "" : m.getGenres().stream().filter(Objects::nonNull)
                .sorted().limit(2).collect(Collectors.joining(" / "));
        String year = l.year == null ? "" : String.valueOf(l.year);
        l.subtitle = year + (!year.isEmpty() && !genres.isEmpty() ? " • " : "") + genres;
        if (l.subtitle.isEmpty()) l.subtitle = "Movie";
        return l;
    }

    private String movieKey(MovieResponse m) { return "m:" + m.getId(); }

    /**
     * Power comes from the reviews: the rating weighted by how many people reviewed it.
     * A 9.0 from 12 reviews counts for less than an 8.2 from 3000 reviews.
     */
    private int moviePower(MovieResponse m, double mean) {
        double v = votes(m), r = rating(m);
        double weighted = (v / (v + PRIOR_VOTES)) * r + (PRIOR_VOTES / (v + PRIOR_VOTES)) * mean;
        return (int) Math.round(weighted * 10);
    }

    /** items used in the last auctions of this language: key -> 0 (latest auction), 1, 2 ... */
    private Map<String, Integer> recentKeys(String language) {
        Map<String, Integer> map = new HashMap<>();
        try {
            int idx = 0;
            List<AuctionRoom> recentRooms = ("all".equals(language) || "indian".equals(language))
                    ? auctionRoomRepository.findTop10ByLotKeysIsNotNullOrderByCreatedAtDesc()
                    : auctionRoomRepository.findTop10ByLanguageInAndLotKeysIsNotNullOrderByCreatedAtDesc(List.of(language, "all", "indian"));
            for (AuctionRoom r : recentRooms) {
                if (r.getLotKeys() != null)
                    for (String k : r.getLotKeys().split(",")) if (!k.isEmpty()) map.putIfAbsent(k, idx);
                idx++;
            }
        } catch (Exception ignored) {}
        return map;
    }

    // ── Movie filters (strict: an item must really match the category) ───────

    private List<MovieResponse> rated(List<MovieResponse> in) {
        return in.stream().filter(m -> rating(m) > 0 && votes(m) >= MIN_VOTES).collect(Collectors.toList());
    }

    private double meanRating(List<MovieResponse> in) {
        return in.stream().mapToDouble(this::rating).average().orElse(6.0);
    }

    private List<MovieResponse> byGenre(List<MovieResponse> pool, String keywords, String categoryId) {
        String[] keys = keywords.toLowerCase().split(",");
        String[] conflicts = GENRE_CONFLICTS.getOrDefault(categoryId, new String[0]);
        return pool.stream().filter(m -> genreRelevance(m, keys, conflicts) >= MIN_RELEVANCE).collect(Collectors.toList());
    }

    /** 0 to 100: how close the movie is to the genre. Movies with a conflicting genre get 0. */
    private int genreRelevance(MovieResponse m, String[] keys, String[] conflicts) {
        List<String> gs = m.getGenres();
        if (gs == null || gs.isEmpty()) return 0;
        boolean match = false;
        for (String g : gs) {
            if (g == null) continue;
            String low = g.toLowerCase();
            for (String c : conflicts) if (low.contains(c.toLowerCase())) return 0;
            for (String k : keys) if (low.contains(k.trim())) match = true;
        }
        if (!match) return 0;
        return gs.size() <= 2 ? 100 : gs.size() == 3 ? 85 : 60;   // fewer genres = closer to the category
    }

    /** A Unique category: the movie fits the theme genres (at least 80% close), has the needed genres and enough review power. */
    private List<MovieResponse> applyTheme(Theme t, List<MovieResponse> pool, double mean) {
        return pool.stream().filter(m -> genreRelevance(m, t.any, conflictsFor(t)) >= MIN_RELEVANCE
                && hasAllGenres(m, t.all) && moviePower(m, mean) >= t.minPower).collect(Collectors.toList());
    }

    private String[] conflictsFor(Theme t) {
        for (Map.Entry<String, Theme> e : THEMES.entrySet())
            if (e.getValue() == t) return GENRE_CONFLICTS.getOrDefault(themeCategoryId(e.getKey()), new String[0]);
        return new String[0];
    }

    private String themeCategoryId(String themeKey) {
        switch (themeKey) {
            case "mind_blowing": return "uniq_mind";
            case "goosebumps": return "uniq_goose";
            case "perfect_endings": return "uniq_ending";
            case "dark_stories": return "uniq_dark";
            case "psychological": return "uniq_psych";
            default: return "uniq_visual";
        }
    }

    private boolean hasAllGenres(MovieResponse m, String[] needed) {
        for (String need : needed) {
            boolean found = false;
            if (m.getGenres() != null)
                for (String g : m.getGenres()) if (g != null && g.toLowerCase().contains(need)) found = true;
            if (!found) return false;
        }
        return true;
    }

    private List<MovieResponse> applyMetric(String metric, List<MovieResponse> pool, boolean[] keepOrder, String[] notice, double mean) {
        int median = Math.max(30, medianVotes(pool));
        int thisYear = LocalDateTime.now().getYear();
        switch (metric) {
            case "BLOCKBUSTER":
            case "HIGHEST_COLLECTION": {
                keepOrder[0] = true;
                return pool.stream().filter(m -> revenue(m) > 0)
                        .sorted((a, b) -> Long.compare(revenue(b), revenue(a))).collect(Collectors.toList());
            }
            case "HUNDRED_CR":
                return pool.stream().filter(m -> revenue(m) >= HUNDRED_CR_USD).collect(Collectors.toList());
            case "CULT":
                // old (10+ years), loved by reviewers (review weighted power 72+) and well voted
                return pool.stream().filter(m -> m.getReleaseDate() != null
                        && m.getReleaseDate().getYear() <= thisYear - 10
                        && moviePower(m, mean) >= 72 && votes(m) >= median).collect(Collectors.toList());
            case "FEELGOOD": {
                String[] keys = {"comedy", "romance", "musical", "family", "animation"};
                String[] conflicts = {"Horror", "Crime", "War", "Thriller"};
                return pool.stream().filter(m -> rating(m) >= 6.5
                        && genreRelevance(m, keys, conflicts) >= MIN_RELEVANCE).collect(Collectors.toList());
            }
            case "FLOP_GOOD":
                return pool.stream().filter(m -> m.getBudget() != null && m.getBudget() > 0
                        && revenue(m) > 0 && revenue(m) < m.getBudget() && rating(m) >= 7.0).collect(Collectors.toList());
            case "UNDERRATED":
                return pool.stream().filter(m -> rating(m) >= 7.0 && votes(m) <= median)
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
                return new ArrayList<>();
        }
    }

    // ── Fetching more movies from TMDB in the background ─────────────────────

    /** Starts (once in a while per setup) a background fetch of more movies that match the category. */
    private void warmUp(String roomCode, String language, String categoryId, Integer yf, Integer yt, boolean force) {
        if ("all".equals(language)) {   // Mixed: fetch for every language, Hollywood included
            for (String lg : ALL_LANGUAGES) warmUp(roomCode, lg, categoryId, yf, yt, force, 10);
        } else if ("indian".equals(language)) {   // Indian movies: every Indian language, no Hollywood
            for (String lg : INDIAN_LANGUAGES) warmUp(roomCode, lg, categoryId, yf, yt, force, 10);
        } else {
            warmUp(roomCode, language, categoryId, yf, yt, force, 25);
        }
    }

    private void warmUp(String roomCode, String language, String categoryId, Integer yf, Integer yt, boolean force, int enrichLimit) {
        try {
            AuctionCategories.Cat cat = AuctionCategories.get(categoryId);
            Map<String, String> params = discoverParams(language, cat, yf, yt);
            if (params == null) return;   // people categories do not need more movies
            String key = language + "|" + cat.id + "|" + yf + "|" + yt;
            long now = System.currentTimeMillis();
            Long last = warmedAt.get(key);
            if (!force && last != null && now - last < WARM_COOLDOWN_MS) return;
            warmedAt.put(key, now);

            int start = nextPage.getOrDefault(key, 1);   // every run goes a few pages deeper
            if (start > 40) start = 1;
            nextPage.put(key, start + WARM_PAGES);
            final int startPage = start;
            final int enrich = needsDetails(cat) ? enrichLimit : 0;

            warming.values().removeIf(Future::isDone);
            warming.put(roomCode, feeder.submit(() -> {
                try {
                    int changed = movieService.growFromDiscover(params, startPage, WARM_PAGES, enrich);
                    if (changed > 0) poolCache.clear();
                } catch (Exception ignored) { }
            }));
        } catch (Exception ignored) { }
    }

    private void waitFor(Future<?> f, long ms) {
        if (f == null) return;
        try { f.get(ms, TimeUnit.MILLISECONDS); } catch (Exception ignored) { }
    }

    private boolean needsDetails(AuctionCategories.Cat cat) {
        return "MOVIE_METRIC".equals(cat.kind) && Set.of("BLOCKBUSTER", "HIGHEST_COLLECTION", "HUNDRED_CR",
                "FLOP_GOOD", "MULTISTAR", "DEBUT").contains(cat.arg);
    }

    /** TMDB discover filters that match the category, language and year range. */
    private Map<String, String> discoverParams(String language, AuctionCategories.Cat cat, Integer yf, Integer yt) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("with_original_language", language);
        p.put("include_adult", "false");
        p.put("vote_count.gte", "10");
        p.put("sort_by", "vote_count.desc");
        String genres = null;
        Integer upper = yt;

        switch (cat.kind) {
            case "MIXED":
            case "MOVIE_ALL":
                p.put("vote_average.gte", "6");
                break;
            case "MOVIE_GENRE":
                genres = tmdbGenres(cat.arg);
                break;
            case "MOVIE_THEME":
                switch (cat.arg) {
                    case "mind_blowing": genres = "9648|878|53|14"; p.put("vote_average.gte", "7"); break;
                    case "goosebumps": genres = "53|27|28|10752|9648"; p.put("vote_average.gte", "7"); break;
                    case "perfect_endings": genres = "18|53|9648|10749|10752"; p.put("vote_average.gte", "7.5"); break;
                    case "dark_stories": genres = "80|10752|27|9648"; p.put("vote_average.gte", "6.8"); break;
                    case "psychological": genres = "53"; p.put("vote_average.gte", "7"); break;
                    default: genres = "14|878|12|16|36|10752"; p.put("vote_average.gte", "7"); break;
                }
                break;
            case "MOVIE_METRIC":
                switch (cat.arg) {
                    case "BLOCKBUSTER": case "HIGHEST_COLLECTION": case "HUNDRED_CR":
                        p.put("sort_by", "revenue.desc");
                        break;
                    case "CULT": {
                        p.put("vote_average.gte", "7");
                        int cap = LocalDateTime.now().getYear() - 10;
                        upper = upper == null ? cap : Math.min(upper, cap);
                        break;
                    }
                    case "FEELGOOD":
                        genres = "35|10749|10402|16|10751";
                        p.put("vote_average.gte", "6.5");
                        break;
                    case "UNDERRATED":
                        p.put("vote_average.gte", "7");
                        p.put("vote_count.lte", "300");
                        p.put("sort_by", "vote_average.desc");
                        break;
                    case "FLOP_GOOD":
                        p.put("vote_average.gte", "7");
                        break;
                    default: break;
                }
                break;
            default:
                return null;
        }
        if (genres != null) p.put("with_genres", genres);
        if (yf != null) p.put("primary_release_date.gte", yf + "-01-01");
        if (upper != null) p.put("primary_release_date.lte", upper + "-12-31");
        return p;
    }

    private String tmdbGenres(String keywords) {
        List<String> ids = new ArrayList<>();
        for (String k : keywords.toLowerCase().split(",")) {
            String id = TMDB_GENRE_IDS.get(k.trim());
            if (id != null && !ids.contains(id)) ids.add(id);
        }
        return ids.isEmpty() ? null : String.join("|", ids);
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

    /**
     * The order of the items. The names are the Blind Ranking shuffle types:
     * NORMAL / COMPLETELY_RANDOM / CLASSIC_BLIND: random.
     * SMART: strong and lesser known items in turn. REVERSE: the same, but starts with the lesser known.
     * DIFFICULTY: well known, medium and little known items in turn. ERA: one item from each decade in turn.
     * BUDGET: small budgets first, big budgets last. ACTOR / DIRECTOR: items of the same lead actor / director together.
     * Plus the auction orders: HIGH_TO_LOW, LOW_TO_HIGH, NEWEST_FIRST, OLDEST_FIRST.
     */
    private List<AuctionLotDto> orderLots(List<AuctionLotDto> lots, String mode) {
        List<AuctionLotDto> list = new ArrayList<>(lots);
        String m = mode == null ? "NORMAL" : mode;
        switch (m) {
            case "HIGH_TO_LOW":
                list.sort((a, b) -> Integer.compare(b.power, a.power));
                return list;
            case "LOW_TO_HIGH":
                list.sort((a, b) -> Integer.compare(a.power, b.power));
                return list;
            case "NEWEST_FIRST":
                list.sort((a, b) -> compareYear(b, a));
                return list;
            case "OLDEST_FIRST":
                list.sort((a, b) -> compareYear(a, b));
                return list;
            case "SMART":
            case "MIXED_TIERS":
                return tierMix(list, false);
            case "REVERSE":
                return tierMix(list, true);
            case "DIFFICULTY": {
                list.sort((a, b) -> Integer.compare(b.power, a.power));
                int third = Math.max(1, (int) Math.ceil(list.size() / 3.0));
                List<List<AuctionLotDto>> parts = new ArrayList<>();
                for (int i = 0; i < list.size(); i += third) {
                    List<AuctionLotDto> part = new ArrayList<>(list.subList(i, Math.min(list.size(), i + third)));
                    Collections.shuffle(part);
                    parts.add(part);
                }
                List<AuctionLotDto> out = new ArrayList<>();
                for (int i = 0; i < third; i++)
                    for (List<AuctionLotDto> part : parts) if (i < part.size()) out.add(part.get(i));
                return out;
            }
            case "ERA": {
                Map<Integer, List<AuctionLotDto>> byDecade = new TreeMap<>();
                for (AuctionLotDto l : list)
                    byDecade.computeIfAbsent(l.year != null ? (l.year / 10) * 10 : 2000, k -> new ArrayList<>()).add(l);
                List<List<AuctionLotDto>> decades = new ArrayList<>(byDecade.values());
                decades.forEach(Collections::shuffle);
                Collections.shuffle(decades);
                List<AuctionLotDto> out = new ArrayList<>();
                int most = decades.stream().mapToInt(List::size).max().orElse(0);
                for (int i = 0; i < most; i++)
                    for (List<AuctionLotDto> d : decades) if (i < d.size()) out.add(d.get(i));
                return out;
            }
            case "BUDGET": {
                List<AuctionLotDto> with = new ArrayList<>(), without = new ArrayList<>();
                for (AuctionLotDto l : list) (l.budget != null && l.budget > 0 ? with : without).add(l);
                with.sort(Comparator.comparingLong(l -> l.budget));
                Collections.shuffle(without);
                List<AuctionLotDto> out = new ArrayList<>(with);
                out.addAll(without);
                return out;
            }
            case "ACTOR":
                return groupedShuffle(list, true);
            case "DIRECTOR":
                return groupedShuffle(list, false);
            default:   // NORMAL, COMPLETELY_RANDOM, CLASSIC_BLIND, RANDOM
                Collections.shuffle(list);
                return list;
        }
    }

    /** Strong half and lesser known half, each shuffled, then taken in turn. */
    private List<AuctionLotDto> tierMix(List<AuctionLotDto> list, boolean lesserFirst) {
        list.sort((a, b) -> Integer.compare(b.power, a.power));
        int half = list.size() / 2;
        List<AuctionLotDto> strong = new ArrayList<>(list.subList(0, half));
        List<AuctionLotDto> lesser = new ArrayList<>(list.subList(half, list.size()));
        Collections.shuffle(strong);
        Collections.shuffle(lesser);
        List<AuctionLotDto> first = lesserFirst ? lesser : strong, second = lesserFirst ? strong : lesser;
        List<AuctionLotDto> out = new ArrayList<>();
        int i = 0, j = 0;
        while (i < first.size() || j < second.size()) {
            if (i < first.size()) out.add(first.get(i++));
            if (j < second.size()) out.add(second.get(j++));
        }
        return out;
    }

    /** Items of the same lead actor (or director) come one after another. Groups and items inside are shuffled. */
    private List<AuctionLotDto> groupedShuffle(List<AuctionLotDto> list, boolean byActor) {
        Map<String, List<AuctionLotDto>> groups = new LinkedHashMap<>();
        List<AuctionLotDto> unknown = new ArrayList<>();
        for (AuctionLotDto l : list) {
            String k = byActor ? l.mainActor : l.mainDirector;
            if (k == null || k.isEmpty()) unknown.add(l);
            else groups.computeIfAbsent(k, x -> new ArrayList<>()).add(l);
        }
        List<List<AuctionLotDto>> ordered = new ArrayList<>(groups.values());
        Collections.shuffle(ordered);
        List<AuctionLotDto> out = new ArrayList<>();
        for (List<AuctionLotDto> g : ordered) { Collections.shuffle(g); out.addAll(g); }
        Collections.shuffle(unknown);
        out.addAll(unknown);
        return out;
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
        List<MovieResponse> list;
        if ("all".equals(lang) || "indian".equals(lang)) {
            // Mixed = every language we support (Hollywood too). Indian = the Indian languages only.
            Set<String> allowed = "all".equals(lang) ? SUPPORTED_LANGUAGES : Set.of(INDIAN_LANGUAGES);
            list = new ArrayList<>();
            for (MovieResponse m : movieService.getMoviesForGame(null, genreId, null, null, true))
                if (m.getLanguage() != null && allowed.contains(m.getLanguage())) list.add(m);
        } else {
            list = new ArrayList<>(movieService.getMoviesForGame(lang, genreId, null, null, true));
        }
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

    /** Which name lists belong to a language: Tamil gets Tamil names, Hindi gets Bollywood names, English gets Hollywood names ... */
    private List<String> seedSources(String language) {
        List<String> wanted;
        switch (language == null ? "" : language) {
            case "ta": wanted = List.of("tamil"); break;
            case "te": wanted = List.of("telugu", "other"); break;
            case "ml": wanted = List.of("malayalam", "other"); break;
            case "kn": wanted = List.of("other"); break;
            case "hi": wanted = List.of("bollywood"); break;
            case "en": wanted = List.of("hollywood"); break;
            case "indian": wanted = List.of("tamil", "telugu", "malayalam", "other", "bollywood"); break;
            default: wanted = List.of("tamil", "telugu", "malayalam", "other", "bollywood", "hollywood"); break;   // Mixed
        }
        List<String> have = new ArrayList<>();
        for (String w : wanted) if (seedBySource.containsKey(w)) have.add(w);
        return have;
    }

    /**
     * The names for a category and language. When several sources are used (Indian, Mixed), one name is taken from
     * each source in turn, so no cinema takes over the list.
     */
    private List<Person> seedPersons(String key, People db, String language) {
        List<List<String>> lists = new ArrayList<>();
        for (String src : seedSources(language)) {
            Map<String, List<String>> m = seedBySource.get(src);
            List<String> names = new ArrayList<>();
            if ("singer_all".equals(key)) {   // men and women singers in turn
                List<String> male = m.getOrDefault("singer_male", List.of()), female = m.getOrDefault("singer_female", List.of());
                for (int i = 0; i < Math.max(male.size(), female.size()); i++) {
                    if (i < male.size()) names.add(male.get(i));
                    if (i < female.size()) names.add(female.get(i));
                }
            } else {
                names.addAll(m.getOrDefault(key, List.of()));
            }
            if (!names.isEmpty()) lists.add(names);
        }
        List<Person> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int most = lists.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < most; i++) {
            for (List<String> names : lists) {
                if (i >= names.size() || !seen.add(names.get(i).toLowerCase())) continue;
                Person p = new Person();
                p.name = names.get(i);
                p.seedPower = Math.max(55, 96 - i * 3);   // the place in its list decides the power
                p.image = imageFor(p.name, db);
                out.add(p);
            }
        }
        return out;
    }

    private String imageFor(String name, People db) {
        String k = name.toLowerCase();
        String img = db.imageByName.get(k);
        if (img == null) {
            String c = personImages.get(k);
            if (c != null && !c.isEmpty()) img = c;
        }
        return img;
    }

    /** Looks up photos of the people in this auction on TMDB in the background (a few seconds after the start). */
    private void lookUpPhotos(List<LevelPlan> plans) {
        List<AuctionLotDto> todo = new ArrayList<>();
        for (LevelPlan plan : plans)
            for (AuctionLotDto l : plan.lots)
                if (l.imagePath == null && l.name != null && !"MOVIE".equals(l.type) && !"PAIR".equals(l.type)) todo.add(l);
        if (todo.isEmpty()) return;
        feeder.submit(() -> {
            int looked = 0;
            for (AuctionLotDto l : todo) {
                String k = l.name.toLowerCase();
                String cached = personImages.get(k);
                if (cached == null) {
                    if (looked++ >= 60) break;   // never more than 60 lookups for one auction
                    String path = null;
                    try { path = movieService.findPersonProfile(l.name); } catch (Exception ignored) { }
                    cached = path == null ? "" : path;
                    personImages.put(k, cached);
                }
                if (!cached.isEmpty()) l.imagePath = cached;
            }
        });
    }

    private void addDb(Map<String, Person> map, String name, String image, Double popularity) {
        if (name == null || name.isEmpty()) return;
        map.computeIfAbsent(name.toLowerCase(), k -> {
            Person p = new Person();
            p.name = name; p.image = image; p.popularity = popularity;
            return p;
        });
    }

    private Map<String, Map<String, List<String>>> loadSeed() {
        Map<String, Map<String, List<String>>> out = new HashMap<>();
        Map<String, Map<String, List<String>>> structured = readSeed("auction-seed-structured.json");
        if (structured.containsKey("tamil")) {
            out.put("tamil", structured.get("tamil"));
            if (structured.containsKey("other_industries")) out.put("other", structured.get("other_industries"));
        } else {   // the older single list file is Tamil
            try (InputStream in = new ClassPathResource("auction-seed.json").getInputStream()) {
                out.put("tamil", new ObjectMapper().readValue(in, new TypeReference<Map<String, List<String>>>() {}));
            } catch (Exception ignored) { }
        }
        out.putAll(readSeed("auction-seed-world.json"));   // bollywood, hollywood
        // Telugu and Malayalam have their own hero / heroine / villain lists; every other category falls back to "other"
        Map<String, Map<String, List<String>>> industries = readSeed("auction-seed-industries.json");
        for (String lang : new String[]{"telugu", "malayalam"}) {
            if (!industries.containsKey(lang)) continue;
            Map<String, List<String>> merged = new HashMap<>();
            if (out.containsKey("other")) merged.putAll(out.get("other"));
            merged.putAll(industries.get(lang));
            out.put(lang, merged);
        }
        return out;
    }

    private Map<String, Map<String, List<String>>> readSeed(String file) {
        try (InputStream in = new ClassPathResource(file).getInputStream()) {
            return new ObjectMapper().readValue(in, new TypeReference<Map<String, Map<String, List<String>>>>() {});
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    // ── Reactions, chat and the results file ──────────────────────────────────

    private AuctionPlayer memberOf(AuctionRoom room, String token) {
        AuctionPlayer p = auctionPlayerRepository.findByPlayerToken(token == null ? "" : token)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        if (!p.getAuctionRoom().getId().equals(room.getId())) throw new IllegalStateException("You are not in this auction");
        return p;
    }

    private void throttle(String key, long minGapMs) {
        long now = System.currentTimeMillis();
        Long last = lastSocialAt.get(key);
        if (last != null && now - last < minGapMs) throw new IllegalStateException("Slow down a little");
        if (lastSocialAt.size() > 5000) lastSocialAt.clear();
        lastSocialAt.put(key, now);
    }

    private SocialMessage newSocial(String type, AuctionPlayer p) {
        SocialMessage m = new SocialMessage();
        m.id = System.currentTimeMillis() + "-" + socialSeq.incrementAndGet();
        m.type = type; m.username = p.getUsername(); m.at = System.currentTimeMillis();
        return m;
    }

    /** An emoji reaction. The caller sends it to everyone in the room. */
    public SocialMessage react(String roomCode, String token, String emoji) {
        AuctionRoom room = findRoom(roomCode);
        AuctionPlayer p = memberOf(room, token);
        String shown = emoji == null ? null : REACTIONS.get(emoji.replace("\uFE0F", ""));
        if (shown == null) throw new IllegalStateException("That reaction is not allowed");
        throttle(token + "|react", 350);
        SocialMessage m = newSocial("REACTION", p);
        m.emoji = shown;
        return m;
    }

    public SocialMessage chat(String roomCode, String token, String text) {
        return chat(roomCode, token, text, null);
    }

    /** A chat message, with an optional GIF. The caller sends it to everyone in the room. */
    public SocialMessage chat(String roomCode, String token, String text, String gif) {
        AuctionRoom room = findRoom(roomCode);
        AuctionPlayer p = memberOf(room, token);
        String clean = text == null ? "" : text.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();

        String gifUrl = null;
        if (gif != null && !gif.trim().isEmpty()) {
            gifUrl = cleanGifUrl(gif);
            if (gifUrl == null) throw new IllegalStateException("That GIF link is not allowed. Use a GIF from Giphy or Tenor.");
        } else if (!clean.isEmpty() && clean.indexOf(' ') < 0) {   // the whole message is one GIF link
            String asGif = cleanGifUrl(clean);
            if (asGif != null) { gifUrl = asGif; clean = ""; }
        }
        if (clean.isEmpty() && gifUrl == null) throw new IllegalStateException("Type a message first");
        if (clean.codePointCount(0, clean.length()) > CHAT_MAX_CHARS)
            clean = clean.substring(0, clean.offsetByCodePoints(0, CHAT_MAX_CHARS));
        throttle(token + "|chat", 800);
        SocialMessage m = newSocial("CHAT", p);
        m.text = clean;
        m.gif = gifUrl;

        if (chats.size() > 300) {   // forget rooms that have been quiet for 6 hours
            long limit = System.currentTimeMillis() - 6L * 60 * 60 * 1000;
            chats.values().removeIf(d -> d.isEmpty() || d.peekLast().at < limit);
        }
        Deque<SocialMessage> d = chats.computeIfAbsent(room.getRoomCode(), k -> new ConcurrentLinkedDeque<>());
        d.addLast(m);
        while (d.size() > CHAT_KEEP) d.pollFirst();
        return m;
    }

    /** The GIF link if it is a real https GIF/WebP on Giphy or Tenor, else null. */
    private String cleanGifUrl(String raw) {
        if (raw == null) return null;
        String u = raw.trim();
        if (u.isEmpty() || u.length() > 400) return null;
        try {
            java.net.URI uri = new java.net.URI(u);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null || uri.getPort() != -1) return null;
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
            boolean hostOk = GIF_HOSTS.contains(host) || host.matches("media[0-9]*\\.giphy\\.com") || host.matches("media[0-9]*\\.tenor\\.com");
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase();
            if (!hostOk || !(path.endsWith(".gif") || path.endsWith(".webp"))) return null;
            return new java.net.URI("https", host, uri.getPath(), uri.getQuery(), null).toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** The last chat messages, for a player who just opened the page. */
    public List<SocialMessage> recentChat(String roomCode, String token) {
        AuctionRoom room = findRoom(roomCode);
        memberOf(room, token);
        Deque<SocialMessage> d = chats.get(room.getRoomCode());
        if (d == null) return new ArrayList<>();
        List<SocialMessage> all = new ArrayList<>(d);
        return all.subList(Math.max(0, all.size() - 50), all.size());
    }

    private static final Map<String, String> TYPE_ICONS = Map.of(
            "MOVIE", "🎬", "ACTOR", "🌟", "DIRECTOR", "🎥", "MUSIC", "🎵", "CREW", "🎞️", "PAIR", "💞");

    /**
     * Who bought what and for how much, built from the saved data, so it works at any time:
     * during the auction, after it ends, and after a server restart. There are no power points in it.
     */
    public ResultFile results(String roomCode, String token, String format) {
        AuctionRoom room = findRoom(roomCode);
        memberOf(room, token);
        List<AuctionPlayer> ps = new ArrayList<>(auctionPlayerRepository.findByAuctionRoomId(room.getId()));
        ps.sort(Comparator.comparing((AuctionPlayer p) -> !Boolean.TRUE.equals(p.getIsHost())).thenComparing(AuctionPlayer::getUsername, String.CASE_INSENSITIVE_ORDER));
        List<AuctionBid> bids = new ArrayList<>(auctionBidRepository.findByRoomWithWinner(room.getId()));
        bids.sort(Comparator.comparingInt((AuctionBid b) -> b.getLevel() == null ? 1 : b.getLevel())
                .thenComparingInt(b -> b.getMovieSlot() == null ? 0 : b.getMovieSlot()));
        List<LevelConfig> levels = decodeLevels(room);
        String status = room.getStatus() == AuctionRoom.AuctionStatus.COMPLETED ? "Finished"
                : room.getStatus() == AuctionRoom.AuctionStatus.ACTIVE ? "In progress" : "Not started";
        String when = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        ResultFile f = new ResultFile();
        String text = "text".equalsIgnoreCase(format)
                ? resultsText(room, ps, bids, levels, status)
                : resultsCsv(room, ps, bids, levels, status, when);
        boolean csv = !"text".equalsIgnoreCase(format);
        f.filename = "auction-" + room.getRoomCode() + "-results." + (csv ? "csv" : "txt");
        f.contentType = csv ? "text/csv; charset=UTF-8" : "text/plain; charset=UTF-8";
        f.bytes = (csv ? "\uFEFF" + text : text).getBytes(java.nio.charset.StandardCharsets.UTF_8);   // BOM so Excel reads Tamil letters
        return f;
    }

    private String levelName(List<LevelConfig> levels, Integer level) {
        int i = (level == null ? 1 : level) - 1;
        return i >= 0 && i < levels.size() ? AuctionCategories.get(levels.get(i).categoryId).label : "Level " + level;
    }

    private String resultsCsv(AuctionRoom room, List<AuctionPlayer> ps, List<AuctionBid> bids, List<LevelConfig> levels,
                              String status, String when) {
        StringBuilder sb = new StringBuilder();
        sb.append(csv("Movie Auction")).append(',').append(csv(room.getRoomName())).append('\n');
        sb.append(csv("Room code")).append(',').append(csv(room.getRoomCode())).append('\n');
        sb.append(csv("Status")).append(',').append(csv(status)).append('\n');
        sb.append(csv("Downloaded")).append(',').append(csv(when)).append("\n\n");
        sb.append("Level,Level name,Player,Item type,Item,Price (Cr)\n");
        for (AuctionBid b : bids) {
            sb.append(b.getLevel() == null ? 1 : b.getLevel()).append(',')
              .append(csv(levelName(levels, b.getLevel()))).append(',')
              .append(csv(b.getWinner().getUsername())).append(',')
              .append(csv(b.getItemType() == null ? "MOVIE" : b.getItemType())).append(',')
              .append(csv(b.getItemName())).append(',')
              .append(b.getWinningBid() == null ? 0 : b.getWinningBid()).append('\n');
        }
        sb.append("\nPlayer,Items bought,Total spent (Cr),Purse left (Cr)\n");
        for (AuctionPlayer p : ps) {
            long count = bids.stream().filter(b -> b.getWinner().getId().equals(p.getId())).count();
            long spent = bids.stream().filter(b -> b.getWinner().getId().equals(p.getId()))
                    .mapToLong(b -> b.getWinningBid() == null ? 0 : b.getWinningBid()).sum();
            sb.append(csv(p.getUsername())).append(',').append(count).append(',').append(spent).append(',')
              .append(p.getRemainingBudget() == null ? 0 : p.getRemainingBudget()).append('\n');
        }
        return sb.toString();
    }

    private String resultsText(AuctionRoom room, List<AuctionPlayer> ps, List<AuctionBid> bids, List<LevelConfig> levels,
                               String status) {
        StringBuilder sb = new StringBuilder();
        sb.append("🔨 ").append(room.getRoomName()).append(" (").append(room.getRoomCode()).append(")\n").append(status).append("\n");
        for (AuctionPlayer p : ps) {
            List<AuctionBid> mine = new ArrayList<>();
            for (AuctionBid b : bids) if (b.getWinner().getId().equals(p.getId())) mine.add(b);
            long spent = mine.stream().mapToLong(b -> b.getWinningBid() == null ? 0 : b.getWinningBid()).sum();
            sb.append("\n👤 ").append(p.getUsername()).append("  (spent ₹").append(spent).append(" Cr, left ₹")
              .append(p.getRemainingBudget() == null ? 0 : p.getRemainingBudget()).append(" Cr)\n");
            if (mine.isEmpty()) sb.append("  nothing bought yet\n");
            for (AuctionBid b : mine) {
                sb.append("  ").append(levels.size() > 1 ? "L" + (b.getLevel() == null ? 1 : b.getLevel()) + " " : "")
                  .append(TYPE_ICONS.getOrDefault(b.getItemType() == null ? "MOVIE" : b.getItemType(), "🎬")).append(' ')
                  .append(b.getItemName()).append(" - ₹").append(b.getWinningBid() == null ? 0 : b.getWinningBid()).append(" Cr\n");
            }
        }
        return sb.toString();
    }

    /** One CSV cell. A cell that starts like a formula gets a ' in front, so names typed by players cannot run in Excel. */
    private String csv(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) v = "\"" + v.replace("\"", "\"\"") + "\"";
        return v;
    }

    /** The levels typed by the host, cleaned. Without levels, the old single fields make one level. */
    private List<LevelConfig> cleanLevels(CreateAuctionRequest req) {
        List<LevelConfig> src = new ArrayList<>();
        if (req.levels != null && !req.levels.isEmpty()) {
            src.addAll(req.levels);
        } else {
            LevelConfig one = new LevelConfig();
            one.categoryId = req.categoryId; one.language = req.language; one.itemsPerPlayer = req.itemsPerPlayer;
            one.yearFrom = req.yearFrom; one.yearTo = req.yearTo; one.shuffleMode = req.shuffleMode;
            src.add(one);
        }
        if (src.size() > MAX_LEVELS) throw new IllegalStateException("You can add at most " + MAX_LEVELS + " levels");
        List<LevelConfig> out = new ArrayList<>();
        for (LevelConfig in : src) {
            LevelConfig lc = new LevelConfig();
            lc.categoryId = AuctionCategories.exists(in.categoryId) ? in.categoryId : "MIXED";
            lc.language = in.language != null && (in.language.equals("all") || in.language.equals("indian") || SUPPORTED_LANGUAGES.contains(in.language)) ? in.language : "ta";
            lc.itemsPerPlayer = clamp(in.itemsPerPlayer, 1, 15, 5);
            Integer yf = validYear(in.yearFrom), yt = validYear(in.yearTo);
            if (yf != null && yt != null && yf > yt) { Integer t = yf; yf = yt; yt = t; }
            lc.yearFrom = yf; lc.yearTo = yt;
            lc.shuffleMode = in.shuffleMode != null && SHUFFLES.contains(in.shuffleMode) ? in.shuffleMode : "RANDOM";
            out.add(lc);
        }
        return out;
    }

    private String encodeLevels(List<LevelConfig> levels) {
        return levels.stream().map(l -> String.join(",", l.categoryId, l.language, String.valueOf(l.itemsPerPlayer),
                l.yearFrom == null ? "" : String.valueOf(l.yearFrom), l.yearTo == null ? "" : String.valueOf(l.yearTo),
                l.shuffleMode)).collect(Collectors.joining(";"));
    }

    private List<LevelConfig> decodeLevels(AuctionRoom room) {
        List<LevelConfig> out = new ArrayList<>();
        if (room.getLevels() != null && !room.getLevels().isEmpty()) {
            for (String part : room.getLevels().split(";")) {
                String[] f = part.split(",", -1);
                if (f.length < 6) continue;
                LevelConfig lc = new LevelConfig();
                lc.categoryId = f[0]; lc.language = f[1]; lc.itemsPerPlayer = Integer.parseInt(f[2]);
                lc.yearFrom = f[3].isEmpty() ? null : Integer.valueOf(f[3]);
                lc.yearTo = f[4].isEmpty() ? null : Integer.valueOf(f[4]);
                lc.shuffleMode = f[5];
                out.add(lc);
            }
        }
        if (out.isEmpty()) {   // rooms made before levels existed
            LevelConfig lc = new LevelConfig();
            lc.categoryId = room.getCategoryId(); lc.language = room.getLanguage();
            lc.itemsPerPlayer = room.getItemsPerPlayer() == null ? 5 : room.getItemsPerPlayer();
            lc.yearFrom = room.getYearFrom(); lc.yearTo = room.getYearTo(); lc.shuffleMode = room.getShuffleMode();
            out.add(lc);
        }
        return out;
    }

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
        // rating and power stay secret until the auction is finished
        boolean reveal = "COMPLETED".equals(state.phase);
        AuctionStateDto dto = new AuctionStateDto();
        dto.roomCode = roomCode;
        dto.phase = state.phase;
        dto.paused = state.paused;
        dto.notice = state.notice;
        dto.players = getPlayerResponses(room.getId(), reveal);
        dto.soldItems = reveal ? new ArrayList<>(state.soldItems) : new ArrayList<>();
        dto.lastResult = hidePower(state.lastResult, reveal);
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
        if (!reveal && state.currentSlot < state.lots.size())
            dto.currentLot = publicLot(state.lots.get(state.currentSlot));
        if (!state.plans.isEmpty()) {
            dto.levelNumber = state.levelIndex + 1;
            dto.levelCount = state.plans.size();
            dto.levelLabel = state.plans.get(state.levelIndex).label;
            dto.futureReserve = state.futureReserve;
            if ("LEVEL_BREAK".equals(state.phase)) {
                dto.timeRemainingMs = Math.max(0, state.breakUntilMs - now);
                dto.currentLot = null;
                if (state.levelIndex + 1 < state.plans.size()) dto.nextLevelLabel = state.plans.get(state.levelIndex + 1).label;
            }
        }
        return dto;
    }

    /** the lot as players see it: no power */
    private AuctionLotDto publicLot(AuctionLotDto l) {
        AuctionLotDto c = new AuctionLotDto();
        c.type = l.type; c.name = l.name; c.imagePath = l.imagePath; c.subtitle = l.subtitle;
        c.basePrice = l.basePrice; c.year = l.year; c.round = l.round; c.key = l.key;
        c.power = null;
        return c;
    }

    private SoldItemDto hidePower(SoldItemDto s, boolean reveal) {
        if (s == null || reveal) return s;
        SoldItemDto c = new SoldItemDto();
        c.slot = s.slot; c.type = s.type; c.name = s.name; c.imagePath = s.imagePath;
        c.winner = s.winner; c.amount = s.amount; c.level = s.level;
        c.power = null;
        return c;
    }

    private List<AuctionPlayerResponse> getPlayerResponses(Long roomId, boolean reveal) {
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
                w.power = reveal ? (b.getItemPower() == null ? 0 : b.getItemPower()) : null;
                w.bidAmount = b.getWinningBid();
                w.level = b.getLevel() == null ? 1 : b.getLevel();
                return w;
            }).collect(Collectors.toList());
            r.totalPower = reveal ? r.wonItems.stream().mapToInt(w -> w.power).sum() : null;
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
        r.levels = new ArrayList<>();
        int totalPerPlayer = 0;
        List<LevelConfig> lv = decodeLevels(room);
        for (int i = 0; i < lv.size(); i++) {
            LevelConfig lc = lv.get(i);
            LevelInfo li = new LevelInfo();
            li.number = i + 1; li.categoryId = lc.categoryId; li.categoryLabel = AuctionCategories.get(lc.categoryId).label;
            li.language = lc.language; li.itemsPerPlayer = lc.itemsPerPlayer;
            li.yearFrom = lc.yearFrom; li.yearTo = lc.yearTo; li.shuffleMode = lc.shuffleMode;
            r.levels.add(li);
            totalPerPlayer += lc.itemsPerPlayer;
        }
        r.itemsPerPlayer = totalPerPlayer;
        r.startPrice = room.getStartPrice();
        r.bidStep = room.getBidStep() == null ? 1 : room.getBidStep();
        r.extendSeconds = room.getExtendSeconds() == null ? 5 : room.getExtendSeconds();
        r.shuffleMode = room.getShuffleMode() == null ? "RANDOM" : room.getShuffleMode();
        r.players = getPlayerResponses(room.getId(), room.getStatus() == AuctionRoom.AuctionStatus.COMPLETED);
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
