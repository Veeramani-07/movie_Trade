package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "auction_rooms")
public class AuctionRoom {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false, length = 10) private String roomCode;
    @Column(nullable = false) private String roomName;
    private String hostPlayerToken;
    private Integer maxPlayers = 8;
    private Long budgetPerPlayer = 1000L;
    private String language = "ta";
    private String genreIds;
    private Integer totalMovies = 10;
    private Integer itemsPerPlayer = 5;   // every player buys this many items
    private Integer bidDurationSeconds = 30;

    // New: category, release year range and lot order
    private String categoryId = "MIXED";
    private Integer yearFrom;
    private Integer yearTo;
    private String shuffleMode = "RANDOM";
    private Long startPrice;          // starting price for every item (null = default by item type)
    private Integer bidStep;           // smallest raise allowed
    private Integer extendSeconds;     // seconds added by every bid
    @Column(length = 2000) private String levels;   // one entry per level: category,language,items,yearFrom,yearTo,order
    @Column(length = 4000) private String lotKeys;   // items used in this auction (so the next one is different)

    @Enumerated(EnumType.STRING) private AuctionStatus status = AuctionStatus.WAITING;

    @OneToMany(mappedBy = "auctionRoom", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<AuctionPlayer> players = new ArrayList<>();

    @Column(updatable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public enum AuctionStatus { WAITING, ACTIVE, COMPLETED }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public String getRoomName() { return roomName; }
    public void setRoomName(String roomName) { this.roomName = roomName; }
    public String getHostPlayerToken() { return hostPlayerToken; }
    public void setHostPlayerToken(String hostPlayerToken) { this.hostPlayerToken = hostPlayerToken; }
    public Integer getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(Integer maxPlayers) { this.maxPlayers = maxPlayers; }
    public Long getBudgetPerPlayer() { return budgetPerPlayer; }
    public void setBudgetPerPlayer(Long budgetPerPlayer) { this.budgetPerPlayer = budgetPerPlayer; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getGenreIds() { return genreIds; }
    public void setGenreIds(String genreIds) { this.genreIds = genreIds; }
    public Integer getTotalMovies() { return totalMovies; }
    public void setTotalMovies(Integer totalMovies) { this.totalMovies = totalMovies; }
    public Integer getItemsPerPlayer() { return itemsPerPlayer; }
    public void setItemsPerPlayer(Integer itemsPerPlayer) { this.itemsPerPlayer = itemsPerPlayer; }
    public Integer getBidDurationSeconds() { return bidDurationSeconds; }
    public void setBidDurationSeconds(Integer bidDurationSeconds) { this.bidDurationSeconds = bidDurationSeconds; }
    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
    public Integer getYearFrom() { return yearFrom; }
    public void setYearFrom(Integer yearFrom) { this.yearFrom = yearFrom; }
    public Integer getYearTo() { return yearTo; }
    public void setYearTo(Integer yearTo) { this.yearTo = yearTo; }
    public Long getStartPrice() { return startPrice; }
    public void setStartPrice(Long startPrice) { this.startPrice = startPrice; }
    public Integer getBidStep() { return bidStep; }
    public void setBidStep(Integer bidStep) { this.bidStep = bidStep; }
    public Integer getExtendSeconds() { return extendSeconds; }
    public void setExtendSeconds(Integer extendSeconds) { this.extendSeconds = extendSeconds; }
    public String getLevels() { return levels; }
    public void setLevels(String levels) { this.levels = levels; }
    public String getLotKeys() { return lotKeys; }
    public void setLotKeys(String lotKeys) { this.lotKeys = lotKeys; }
    public String getShuffleMode() { return shuffleMode; }
    public void setShuffleMode(String shuffleMode) { this.shuffleMode = shuffleMode; }
    public AuctionStatus getStatus() { return status; }
    public void setStatus(AuctionStatus status) { this.status = status; }
    public List<AuctionPlayer> getPlayers() { return players; }
    public void setPlayers(List<AuctionPlayer> players) { this.players = players; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
