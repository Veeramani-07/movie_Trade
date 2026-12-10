package com.tamilcinema.repository;

import com.tamilcinema.entity.AuctionRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AuctionRoomRepository extends JpaRepository<AuctionRoom, Long> {
    Optional<AuctionRoom> findByRoomCode(String roomCode);
    boolean existsByRoomCode(String roomCode);
    List<AuctionRoom> findTop10ByLanguageAndLotKeysIsNotNullOrderByCreatedAtDesc(String language);
    List<AuctionRoom> findTop10ByLanguageInAndLotKeysIsNotNullOrderByCreatedAtDesc(java.util.Collection<String> languages);
    List<AuctionRoom> findTop10ByLotKeysIsNotNullOrderByCreatedAtDesc();
}
