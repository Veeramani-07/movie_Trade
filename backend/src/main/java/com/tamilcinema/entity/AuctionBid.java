package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "auction_bids")
public class AuctionBid {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "auction_room_id") private AuctionRoom auctionRoom;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "movie_id") private Movie movie;   // kept for old data, now optional
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "winner_id") private AuctionPlayer winner;
    private Long winningBid = 0L;
    private Integer movieSlot;
    private LocalDateTime soldAt;

    // New: auction item can be a MOVIE, ACTOR or DIRECTOR
    private String itemType;
    private String itemName;
    private String itemImage;
    private Integer itemPower;
    private Integer level = 1;          // which level of the auction this item was sold in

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
    public String getItemType() { return itemType; }
    public void setItemType(String itemType) { this.itemType = itemType; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public String getItemImage() { return itemImage; }
    public void setItemImage(String itemImage) { this.itemImage = itemImage; }
    public Integer getLevel() { return level; }
    public void setLevel(Integer level) { this.level = level; }
    public Integer getItemPower() { return itemPower; }
    public void setItemPower(Integer itemPower) { this.itemPower = itemPower; }
}
