package com.tamilcinema.repository;

import com.tamilcinema.entity.Movie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface MovieRepository extends JpaRepository<Movie, Long> {
    Optional<Movie> findByTmdbId(Long tmdbId);
    boolean existsByTmdbId(Long tmdbId);

    @Query("SELECT DISTINCT m FROM Movie m LEFT JOIN m.genres g WHERE " +
           "(:language IS NULL OR m.language = :language) AND " +
           "(:genreId IS NULL OR g.id = :genreId) AND " +
           "(:minBudget IS NULL OR m.budget >= :minBudget) AND " +
           "(:maxBudget IS NULL OR m.budget <= :maxBudget)")
    Page<Movie> findByFilters(@Param("language") String language,
                               @Param("genreId") Long genreId,
                               @Param("minBudget") Long minBudget,
                               @Param("maxBudget") Long maxBudget,
                               Pageable pageable);

    @Query("SELECT DISTINCT m FROM Movie m LEFT JOIN m.genres g WHERE " +
           "(:language IS NULL OR m.language = :language) AND " +
           "(:genreId IS NULL OR g.id = :genreId) AND " +
           "((:includeUnknown = true AND (m.budget IS NULL OR " +
           "(:minBudget IS NULL OR m.budget >= :minBudget) AND " +
           "(:maxBudget IS NULL OR m.budget <= :maxBudget))) OR " +
           "(:includeUnknown = false AND m.budget IS NOT NULL AND " +
           "(:minBudget IS NULL OR m.budget >= :minBudget) AND " +
           "(:maxBudget IS NULL OR m.budget <= :maxBudget)))")
    List<Movie> findByFiltersForGame(@Param("language") String language,
                                      @Param("genreId") Long genreId,
                                      @Param("minBudget") Long minBudget,
                                      @Param("maxBudget") Long maxBudget,
                                      @Param("includeUnknown") boolean includeUnknown);

    @Query("SELECT m FROM Movie m WHERE LOWER(m.title) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(m.originalTitle) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Movie> searchByTitle(@Param("query") String query);

    @Query("SELECT DISTINCT m FROM Movie m JOIN m.actors a WHERE a.id = :actorId")
    List<Movie> findByActorId(@Param("actorId") Long actorId);

    @Query("SELECT DISTINCT m FROM Movie m JOIN m.directors d WHERE d.id = :directorId")
    List<Movie> findByDirectorId(@Param("directorId") Long directorId);

    List<Movie> findByLanguageOrderByRatingDesc(String language);
}
