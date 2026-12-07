package com.tamilcinema.repository;

import com.tamilcinema.entity.Player;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PlayerRepository extends JpaRepository<Player, Long> {
    Optional<Player> findByPlayerToken(String playerToken);
    List<Player> findByRoomId(Long roomId);
    Optional<Player> findByRoomIdAndIsHost(Long roomId, Boolean isHost);
    long countByRoomId(Long roomId);
}
