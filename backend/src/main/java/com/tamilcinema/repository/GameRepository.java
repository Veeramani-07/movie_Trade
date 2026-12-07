package com.tamilcinema.repository;

import com.tamilcinema.entity.Game;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GameRepository extends JpaRepository<Game, Long> {
    List<Game> findByRoomId(Long roomId);
    Optional<Game> findByRoomIdAndGameStatus(Long roomId, Game.GameStatus status);
}
