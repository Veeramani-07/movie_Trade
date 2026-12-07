package com.tamilcinema.controller;

import com.tamilcinema.entity.*;
import com.tamilcinema.repository.*;
import com.tamilcinema.service.MovieService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final MovieService movieService;
    private final MovieRepository movieRepository;
    private final ActorRepository actorRepository;
    private final DirectorRepository directorRepository;
    private final GenreRepository genreRepository;

    public AdminController(MovieService movieService, MovieRepository movieRepository,
                           ActorRepository actorRepository, DirectorRepository directorRepository,
                           GenreRepository genreRepository) {
        this.movieService = movieService; this.movieRepository = movieRepository;
        this.actorRepository = actorRepository; this.directorRepository = directorRepository;
        this.genreRepository = genreRepository;
    }

    @PostMapping("/movies/import/{tmdbId}")
    public ResponseEntity<?> importFromTmdb(@PathVariable Long tmdbId) {
        return ResponseEntity.ok(movieService.toResponse(movieService.importMovieDetails(tmdbId)));
    }

    @PutMapping("/movies/{id}/budget")
    public ResponseEntity<?> updateBudget(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return movieRepository.findById(id).map(movie -> {
            if (body.containsKey("budget")) movie.setBudget(Long.parseLong(body.get("budget").toString()));
            if (body.containsKey("revenue")) movie.setRevenue(Long.parseLong(body.get("revenue").toString()));
            if (body.containsKey("budgetSource")) movie.setBudgetSource(body.get("budgetSource").toString());
            movie.setBudgetVerified(true);
            return ResponseEntity.ok(movieService.toResponse(movieRepository.save(movie)));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/actors")
    public ResponseEntity<Actor> addActor(@RequestBody Actor actor) {
        return ResponseEntity.ok(actorRepository.save(actor));
    }

    @PostMapping("/directors")
    public ResponseEntity<Director> addDirector(@RequestBody Director director) {
        return ResponseEntity.ok(directorRepository.save(director));
    }

    @PostMapping("/genres")
    public ResponseEntity<Genre> addGenre(@RequestBody Genre genre) {
        return ResponseEntity.ok(genreRepository.save(genre));
    }

    @DeleteMapping("/movies/{id}")
    public ResponseEntity<Void> deleteMovie(@PathVariable Long id) {
        movieRepository.deleteById(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/movies/fetch-tamil")
    public ResponseEntity<Map<String, String>> fetchTamilMovies() {
        movieService.fetchAndSaveTmdbMovies("ta", null);
        return ResponseEntity.ok(Map.of("status", "Tamil movies fetch initiated"));
    }
}
