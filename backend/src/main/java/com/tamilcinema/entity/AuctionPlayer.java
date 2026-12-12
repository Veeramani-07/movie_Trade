package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "auction_players")
public class AuctionPlayer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String username;
    @Column(unique = true, nullable = false) private String playerToken;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "auction_room_id") private AuctionRoom auctionRoom;
    @Column(length = 32) private String rejoinKey;   // secret key a player uses to come back to the auction
    private Boolean isHost = false;
    private Long remainingBudget = 1000L;

    @OneToMany(mappedBy = "winner", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<AuctionBid> wonMovies = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPlayerToken() { return playerToken; }
    public void setPlayerToken(String playerToken) { this.playerToken = playerToken; }
    public AuctionRoom getAuctionRoom() { return auctionRoom; }
    public void setAuctionRoom(AuctionRoom auctionRoom) { this.auctionRoom = auctionRoom; }
    public String getRejoinKey() { return rejoinKey; }
    public void setRejoinKey(String rejoinKey) { this.rejoinKey = rejoinKey; }
    public Boolean getIsHost() { return isHost; }
    public void setIsHost(Boolean isHost) { this.isHost = isHost; }
    public Long getRemainingBudget() { return remainingBudget; }
    public void setRemainingBudget(Long remainingBudget) { this.remainingBudget = remainingBudget; }
    public List<AuctionBid> getWonMovies() { return wonMovies; }
    public void setWonMovies(List<AuctionBid> wonMovies) { this.wonMovies = wonMovies; }
}
