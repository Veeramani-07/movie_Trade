package com.tamilcinema.repository;

import com.tamilcinema.entity.AuctionBid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface AuctionBidRepository extends JpaRepository<AuctionBid, Long> {
    List<AuctionBid> findByAuctionRoomIdOrderByMovieSlotAsc(Long roomId);
    List<AuctionBid> findByWinnerId(Long playerId);

    // one query for the whole room (instead of one query per player)
    @Query("select b from AuctionBid b join fetch b.winner where b.auctionRoom.id = :roomId order by b.movieSlot asc")
    List<AuctionBid> findByRoomWithWinner(@Param("roomId") Long roomId);
}
