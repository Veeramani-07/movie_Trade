package com.tamilcinema.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.tamilcinema.service.MovieService;
import com.tamilcinema.service.TmdbService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tmdb")
public class TmdbController {

    private final TmdbService tmdbService;
    private final MovieService movieService;

    public TmdbController(TmdbService tmdbService, MovieService movieService) {
        this.tmdbService = tmdbService; this.movieService = movieService;
    }

    @GetMapping("/search")
    public ResponseEntity<JsonNode> search(@RequestParam String query, @RequestParam(required = false) String language) {
        return ResponseEntity.ok(tmdbService.searchMovies(query, language));
    }

    @GetMapping("/movie/{id}")
    public ResponseEntity<JsonNode> getMovie(@PathVariable Long id) { return ResponseEntity.ok(tmdbService.getMovieDetails(id)); }

    @GetMapping("/movie/{id}/credits")
    public ResponseEntity<JsonNode> getCredits(@PathVariable Long id) { return ResponseEntity.ok(tmdbService.getMovieCredits(id)); }

    @GetMapping("/popular")
    public ResponseEntity<JsonNode> getPopular(@RequestParam(defaultValue = "ta") String language, @RequestParam(defaultValue = "1") int page) {
        return ResponseEntity.ok(tmdbService.getPopularMovies(language, page));
    }

    @GetMapping("/genres")
    public ResponseEntity<JsonNode> getGenres() { return ResponseEntity.ok(tmdbService.getGenres()); }

    @GetMapping("/person/{id}")
    public ResponseEntity<JsonNode> getPerson(@PathVariable Long id) { return ResponseEntity.ok(tmdbService.getPersonDetails(id)); }

    @PostMapping("/import/{tmdbId}")
    public ResponseEntity<?> importMovie(@PathVariable Long tmdbId) {
        return ResponseEntity.ok(movieService.toResponse(movieService.importMovieDetails(tmdbId)));
    }
}
