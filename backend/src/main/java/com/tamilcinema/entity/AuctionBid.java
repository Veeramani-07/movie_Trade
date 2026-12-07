package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "auction_bids")
public class AuctionBid {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "auction_room_id") private AuctionRoom auctionRoom;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "movie_id") private Movie movie;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "winner_id") private AuctionPlayer winner;
    private Long winningBid = 0L;
    private Integer movieSlot;
    private LocalDateTime soldAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public AuctionRoom getAuctionRoom() { return auctionRoom; }
    public void setAuctionRoom(AuctionRoom auctionRoom) { this.auctionRoom = auctionRoom; }
    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }
    public AuctionPlayer getWinner() { return winner; }
    public void setWinner(AuctionPlayer winner) { this.winner = winner; }
    public Long getWinningBid() { return winningBid; }
    public void setWinningBid(Long winningBid) { this.winningBid = winningBid; }
    public Integer getMovieSlot() { return movieSlot; }
    public void setMovieSlot(Integer movieSlot) { this.movieSlot = movieSlot; }
    public LocalDateTime getSoldAt() { return soldAt; }
    public void setSoldAt(LocalDateTime soldAt) { this.soldAt = soldAt; }
}
