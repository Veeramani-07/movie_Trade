package com.tamilcinema.controller;

import com.tamilcinema.dto.MovieResponse;
import com.tamilcinema.entity.Actor;
import com.tamilcinema.entity.Director;
import com.tamilcinema.entity.Genre;

import com.tamilcinema.repository.ActorRepository;
import com.tamilcinema.repository.DirectorRepository;
import com.tamilcinema.repository.GenreRepository;

import com.tamilcinema.service.MovieService;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/movies")
public class MovieController {

    private final MovieService movieService;
    private final GenreRepository genreRepository;
    private final ActorRepository actorRepository;
    private final DirectorRepository directorRepository;

    public MovieController(MovieService movieService, GenreRepository genreRepository,
                           ActorRepository actorRepository, DirectorRepository directorRepository) {
        this.movieService = movieService; this.genreRepository = genreRepository;
        this.actorRepository = actorRepository; this.directorRepository = directorRepository;
    }

    @GetMapping
    public ResponseEntity<List<MovieResponse>> getAll(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(movieService.getAllMovies(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MovieResponse> getById(@PathVariable Long id) {
        return movieService.findById(id).map(m -> ResponseEntity.ok(movieService.toResponse(m))).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/search")
    public ResponseEntity<List<MovieResponse>> search(@RequestParam String name) {
        return ResponseEntity.ok(movieService.searchMovies(name));
    }

    @GetMapping("/filter")
    public ResponseEntity<Page<MovieResponse>> filter(@RequestParam(required = false) String language, @RequestParam(required = false) Long genreId, @RequestParam(required = false) Long minBudget, @RequestParam(required = false) Long maxBudget, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(movieService.getMoviesByFilters(language, genreId, minBudget, maxBudget, page, size));
    }

    @GetMapping("/for-game")
    public ResponseEntity<List<MovieResponse>> forGame(@RequestParam(required = false) String language, @RequestParam(required = false) Long genreId, @RequestParam(required = false) Long minBudget, @RequestParam(required = false) Long maxBudget, @RequestParam(defaultValue = "true") boolean includeUnknown) {
        return ResponseEntity.ok(movieService.getMoviesForGame(language, genreId, minBudget, maxBudget, includeUnknown));
    }

    @GetMapping("/genres")
    public ResponseEntity<List<Genre>> getGenres() { return ResponseEntity.ok(genreRepository.findAll()); }

    @GetMapping("/actors")
    public ResponseEntity<List<Actor>> getActors(@RequestParam(required = false) String category, @RequestParam(required = false) String language) {
        if (category != null) return ResponseEntity.ok(actorRepository.findByCategory(category));
        if (language != null) return ResponseEntity.ok(actorRepository.findByPrimaryLanguage(language));
        return ResponseEntity.ok(actorRepository.findAll());
    }

    @GetMapping("/directors")
    public ResponseEntity<List<Director>> getDirectors(@RequestParam(required = false) String category, @RequestParam(required = false) String language) {
        if (category != null) return ResponseEntity.ok(directorRepository.findByCategory(category));
        if (language != null) return ResponseEntity.ok(directorRepository.findByPrimaryLanguage(language));
        return ResponseEntity.ok(directorRepository.findAll());
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Long>> getStats() { return ResponseEntity.ok(Map.of("totalMovies", movieService.getTotalMovieCount())); }
}
