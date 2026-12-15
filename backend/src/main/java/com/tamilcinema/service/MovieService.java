package com.tamilcinema.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tamilcinema.dto.MovieResponse;
import com.tamilcinema.entity.*;
import com.tamilcinema.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MovieService {

    private final MovieRepository movieRepository;
    private final GenreRepository genreRepository;
    private final ActorRepository actorRepository;
    private final DirectorRepository directorRepository;
    private final TmdbService tmdbService;

    public MovieService(MovieRepository movieRepository, GenreRepository genreRepository,
                        ActorRepository actorRepository, DirectorRepository directorRepository,
                        TmdbService tmdbService) {
        this.movieRepository = movieRepository; this.genreRepository = genreRepository;
        this.actorRepository = actorRepository; this.directorRepository = directorRepository;
        this.tmdbService = tmdbService;
    }

    public List<MovieResponse> searchMovies(String query) {
        List<Movie> local = movieRepository.searchByTitle(query);
        if (!local.isEmpty()) return local.stream().map(this::toResponse).collect(Collectors.toList());

        JsonNode tmdbResult = tmdbService.searchMovies(query, null);
        List<MovieResponse> responses = new ArrayList<>();
        if (tmdbResult.has("results")) {
            for (JsonNode node : tmdbResult.get("results")) {
                responses.add(tmdbNodeToResponse(node));
            }
        }
        return responses;
    }

    public Page<MovieResponse> getMoviesByFilters(String language, Long genreId,
                                                   Long minBudget, Long maxBudget, int page, int size) {
        return movieRepository.findByFilters(language, genreId, minBudget, maxBudget,
                PageRequest.of(page, size)).map(this::toResponse);
    }

    public List<MovieResponse> getMoviesForGame(String language, Long genreId,
                                                 Long minBudget, Long maxBudget, boolean includeUnknown) {
        List<Movie> movies = movieRepository.findByFiltersForGame(language, genreId, minBudget, maxBudget, includeUnknown);
        if (movies.size() < 5) {
            fetchAndSaveTmdbMovies(language, genreId != null ? getGenreTmdbId(genreId) : null);
            movies = movieRepository.findByFiltersForGame(language, genreId, minBudget, maxBudget, includeUnknown);
        }
        return movies.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional
    public void fetchAndSaveTmdbMovies(String language, Integer tmdbGenreId) {
        for (int page = 1; page <= 3; page++) {
            JsonNode result = tmdbService.discoverMovies(language, tmdbGenreId, page);
            if (!result.has("results")) break;
            for (JsonNode node : result.get("results")) {
                Long tmdbId = node.path("id").asLong();
                if (!movieRepository.existsByTmdbId(tmdbId)) {
                    saveMovieFromTmdb(node);
                }
            }
        }
    }

    @Transactional
    public Movie saveMovieFromTmdb(JsonNode node) {
        Movie movie = new Movie();
        movie.setTmdbId(node.path("id").asLong());
        movie.setTitle(node.path("title").asText());
        movie.setOriginalTitle(node.path("original_title").asText());
        movie.setLanguage(node.path("original_language").asText());
        movie.setOverview(node.path("overview").asText());
        movie.setPosterPath(node.path("poster_path").asText(null));
        movie.setRating(node.path("vote_average").asDouble());
        movie.setVoteCount(node.path("vote_count").asInt());
        movie.setTmdbImported(true);

        String releaseDateStr = node.path("release_date").asText(null);
        if (releaseDateStr != null && !releaseDateStr.isEmpty()) {
            try { movie.setReleaseDate(LocalDate.parse(releaseDateStr)); } catch (Exception ignored) {}
        }

        if (node.has("genre_ids")) {
            Set<Genre> genres = new HashSet<>();
            for (JsonNode gId : node.get("genre_ids")) {
                genreRepository.findByTmdbId(gId.asInt()).ifPresent(genres::add);
            }
            movie.setGenres(genres);
        }

        return movieRepository.save(movie);
    }

    @Transactional
    public Movie importMovieDetails(Long tmdbId) {
        return movieRepository.findByTmdbId(tmdbId).orElseGet(() -> {
            JsonNode details = tmdbService.getMovieDetails(tmdbId);
            Movie movie = new Movie();
            movie.setTmdbId(tmdbId);
            movie.setTitle(details.path("title").asText());
            movie.setOriginalTitle(details.path("original_title").asText());
            movie.setLanguage(details.path("original_language").asText());
            movie.setOverview(details.path("overview").asText());
            movie.setPosterPath(details.path("poster_path").asText(null));
            movie.setRating(details.path("vote_average").asDouble());
            movie.setVoteCount(details.path("vote_count").asInt());
            movie.setBudget(details.path("budget").asLong(0) > 0 ? details.path("budget").asLong() : null);
            movie.setRevenue(details.path("revenue").asLong(0) > 0 ? details.path("revenue").asLong() : null);
            movie.setTmdbImported(true);
            movie.setBudgetSource("TMDB");

            String releaseDateStr = details.path("release_date").asText(null);
            if (releaseDateStr != null && !releaseDateStr.isEmpty()) {
                try { movie.setReleaseDate(LocalDate.parse(releaseDateStr)); } catch (Exception ignored) {}
            }

            if (details.has("genres")) {
                Set<Genre> genres = new HashSet<>();
                for (JsonNode g : details.get("genres")) {
                    genreRepository.findByTmdbId(g.path("id").asInt()).ifPresent(genres::add);
                }
                movie.setGenres(genres);
            }

            if (details.has("credits")) {
                JsonNode credits = details.get("credits");
                if (credits.has("cast")) {
                    Set<Actor> actors = new HashSet<>();
                    int count = 0;
                    for (JsonNode cast : credits.get("cast")) {
                        if (count++ >= 5) break;
                        Long actorTmdbId = cast.path("id").asLong();
                        Actor actor = actorRepository.findByTmdbId(actorTmdbId).orElseGet(() -> {
                            Actor a = new Actor();
                            a.setTmdbId(actorTmdbId);
                            a.setName(cast.path("name").asText());
                            a.setProfilePath(cast.path("profile_path").asText(null));
                            return actorRepository.save(a);
                        });
                        actors.add(actor);
                    }
                    movie.setActors(actors);
                }
                if (credits.has("crew")) {
                    Set<Director> directors = new HashSet<>();
                    for (JsonNode crew : credits.get("crew")) {
                        if ("Director".equals(crew.path("job").asText())) {
                            Long dirTmdbId = crew.path("id").asLong();
                            Director director = directorRepository.findByTmdbId(dirTmdbId).orElseGet(() -> {
                                Director d = new Director();
                                d.setTmdbId(dirTmdbId);
                                d.setName(crew.path("name").asText());
                                d.setProfilePath(crew.path("profile_path").asText(null));
                                return directorRepository.save(d);
                            });
                            directors.add(director);
                        }
                    }
                    movie.setDirectors(directors);
                }
            }
            return movieRepository.save(movie);
        });
    }

    public MovieResponse toResponse(Movie movie) {
        MovieResponse r = new MovieResponse();
        r.setId(movie.getId());
        r.setTmdbId(movie.getTmdbId());
        r.setTitle(movie.getTitle());
        r.setOriginalTitle(movie.getOriginalTitle());
        r.setLanguage(movie.getLanguage());
        r.setReleaseDate(movie.getReleaseDate());
        r.setOverview(movie.getOverview());
        r.setPosterPath(movie.getPosterPath());
        r.setBudget(movie.getBudget());
        r.setRevenue(movie.getRevenue());
        r.setRating(movie.getRating());
        r.setVoteCount(movie.getVoteCount());
        r.setBudgetSource(movie.getBudgetSource());
        r.setBudgetVerified(movie.getBudgetVerified());
        r.setGenres(movie.getGenres().stream().map(Genre::getName).collect(Collectors.toList()));
        r.setActors(movie.getActors().stream().map(Actor::getName).collect(Collectors.toList()));
        r.setDirectors(movie.getDirectors().stream().map(Director::getName).collect(Collectors.toList()));
        return r;
    }

    private MovieResponse tmdbNodeToResponse(JsonNode node) {
        MovieResponse r = new MovieResponse();
        r.setTmdbId(node.path("id").asLong());
        r.setTitle(node.path("title").asText());
        r.setOriginalTitle(node.path("original_title").asText());
        r.setLanguage(node.path("original_language").asText());
        r.setOverview(node.path("overview").asText());
        r.setPosterPath(node.path("poster_path").asText(null));
        r.setRating(node.path("vote_average").asDouble());
        r.setVoteCount(node.path("vote_count").asInt());
        return r;
    }

    /**
     * Grows the movie database from TMDB discover results (used by the auction so it never runs out
     * of fresh movies). New movies are saved; up to enrichLimit movies also get budget, revenue and cast.
     * Returns how many movies were added or enriched.
     */
    @Transactional
    public int growFromDiscover(Map<String, String> base, int startPage, int pages, int enrichLimit) {
        ensureFamilyGenre();
        int changed = 0, enriched = 0;
        for (int page = startPage; page < startPage + pages; page++) {
            Map<String, String> params = new LinkedHashMap<>(base);
            params.put("page", String.valueOf(page));
            JsonNode result = tmdbService.discover(params);
            if (!result.has("results") || result.get("results").size() == 0) break;
            for (JsonNode node : result.get("results")) {
                Long tmdbId = node.path("id").asLong();
                Movie movie = movieRepository.findByTmdbId(tmdbId).orElse(null);
                if (movie == null) { movie = saveMovieFromTmdb(node); changed++; }
                if (enriched < enrichLimit && movie.getBudgetSource() == null) {
                    if (enrichMovie(movie)) { enriched++; changed++; }
                }
            }
        }
        return changed;
    }

    /** The TMDB photo path of a person (actor, director, composer ...), or null when there is no clear match. */
    public String findPersonProfile(String name) {
        try {
            JsonNode res = tmdbService.searchPerson(name);
            if (res == null || !res.has("results")) return null;
            String wanted = name.toLowerCase();
            String close = null;
            for (JsonNode r : res.get("results")) {
                if (!r.has("profile_path") || r.get("profile_path").isNull()) continue;
                String profile = r.get("profile_path").asText();
                if (profile == null || profile.isEmpty()) continue;
                String found = r.path("name").asText("").toLowerCase();
                if (found.equals(wanted)) return profile;   // exact name
                if (close == null && (found.contains(wanted) || wanted.contains(found))) close = profile;
            }
            return close;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean enrichMovie(Movie movie) {
        try {
            JsonNode details = tmdbService.getMovieDetails(movie.getTmdbId());
            if (details == null || !details.has("id")) return false;
            long budget = details.path("budget").asLong(0);
            long revenue = details.path("revenue").asLong(0);
            if (budget > 0) movie.setBudget(budget);
            if (revenue > 0) movie.setRevenue(revenue);
            movie.setBudgetSource("TMDB");

            JsonNode credits = details.get("credits");
            if (credits != null && credits.has("cast")) {
                Set<Actor> actors = new HashSet<>();
                int count = 0;
                for (JsonNode cast : credits.get("cast")) {
                    if (count++ >= 5) break;
                    Long actorTmdbId = cast.path("id").asLong();
                    Actor actor = actorRepository.findByTmdbId(actorTmdbId).orElseGet(() -> {
                        Actor a = new Actor();
                        a.setTmdbId(actorTmdbId);
                        a.setName(cast.path("name").asText());
                        a.setProfilePath(cast.path("profile_path").asText(null));
                        return actorRepository.save(a);
                    });
                    actors.add(actor);
                }
                movie.setActors(actors);
            }
            if (credits != null && credits.has("crew")) {
                Set<Director> directors = new HashSet<>();
                for (JsonNode crew : credits.get("crew")) {
                    if ("Director".equals(crew.path("job").asText())) {
                        Long dirTmdbId = crew.path("id").asLong();
                        Director director = directorRepository.findByTmdbId(dirTmdbId).orElseGet(() -> {
                            Director d = new Director();
                            d.setTmdbId(dirTmdbId);
                            d.setName(crew.path("name").asText());
                            d.setProfilePath(crew.path("profile_path").asText(null));
                            return directorRepository.save(d);
                        });
                        directors.add(director);
                    }
                }
                movie.setDirectors(directors);
            }
            movieRepository.save(movie);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** TMDB "Family" genre is not in the seed list, so add it once. */
    private void ensureFamilyGenre() {
        if (genreRepository.findByTmdbId(10751).isPresent() || genreRepository.findByName("Family").isPresent()) return;
        Genre g = new Genre();
        g.setName("Family");
        g.setTmdbId(10751);
        g.setDisplayOrder(51);
        genreRepository.save(g);
    }

    private Integer getGenreTmdbId(Long genreId) {
        return genreRepository.findById(genreId).map(Genre::getTmdbId).orElse(null);
    }

    public Optional<Movie> findById(Long id) {
        return movieRepository.findById(id);
    }

    public List<MovieResponse> getAllMovies(int page, int size) {
        return movieRepository.findAll(PageRequest.of(page, size))
                .map(this::toResponse).getContent();
    }

    public long getTotalMovieCount() {
        return movieRepository.count();
    }
}
