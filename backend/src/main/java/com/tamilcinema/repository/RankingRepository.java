package com.tamilcinema.repository;

import com.tamilcinema.entity.Ranking;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RankingRepository extends JpaRepository<Ranking, Long> {
    List<Ranking> findByGameIdAndPlayerId(Long gameId, Long playerId);
    boolean existsByGameIdAndPlayerIdAndRankPosition(Long gameId, Long playerId, Integer rankPosition);
    boolean existsByGameIdAndPlayerIdAndMovieId(Long gameId, Long playerId, Long movieId);
    long countByGameIdAndPlayerId(Long gameId, Long playerId);
    Optional<Ranking> findByGameIdAndPlayerIdAndMovieId(Long gameId, Long playerId, Long movieId);
}
