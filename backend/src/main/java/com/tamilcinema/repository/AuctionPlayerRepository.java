package com.tamilcinema.repository;

import com.tamilcinema.entity.AuctionPlayer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AuctionPlayerRepository extends JpaRepository<AuctionPlayer, Long> {
    Optional<AuctionPlayer> findByPlayerToken(String playerToken);
    List<AuctionPlayer> findByAuctionRoomId(Long roomId);
    long countByAuctionRoomId(Long roomId);
}
