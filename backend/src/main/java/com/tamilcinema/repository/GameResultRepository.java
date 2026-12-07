package com.tamilcinema.repository;

import com.tamilcinema.entity.GameResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface GameResultRepository extends JpaRepository<GameResult, Long> {
    List<GameResult> findByGameIdOrderByRankAsc(Long gameId);

    @Query("SELECT gr FROM GameResult gr JOIN gr.game g JOIN g.room r WHERE r.id = :roomId ORDER BY gr.finalScore DESC")
    List<GameResult> findByRoomId(@Param("roomId") Long roomId);

    @Query("SELECT gr FROM GameResult gr ORDER BY gr.finalScore DESC")
    List<GameResult> findTopResults(org.springframework.data.domain.Pageable pageable);
}
