package com.tamilcinema.repository;

import com.tamilcinema.entity.AuctionBid;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AuctionBidRepository extends JpaRepository<AuctionBid, Long> {
    List<AuctionBid> findByAuctionRoomIdOrderByMovieSlotAsc(Long roomId);
    List<AuctionBid> findByWinnerId(Long playerId);
}
