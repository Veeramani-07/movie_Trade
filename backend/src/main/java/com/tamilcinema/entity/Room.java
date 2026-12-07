package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "rooms")
public class Room {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false, length = 10) private String roomCode;
    @Column(nullable = false) private String roomName;
    private String hostPlayerToken;
    private Integer maxPlayers = 8;
    @Enumerated(EnumType.STRING) private RoomStatus roomStatus = RoomStatus.WAITING;
    private String language = "ta";
    private String genreIds;
    private String actorCategory;
    private String directorCategory;
    private String technicalCategory;
    private Long minBudget;
    private Long maxBudget;
    private Boolean includeUnknownBudget = true;
    private Integer totalMovies = 10;
    private String shuffleMode = "NORMAL";
    private String gameType = "BLIND_RANKING";

    @OneToMany(mappedBy = "room", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Player> players = new ArrayList<>();

    @Column(updatable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public enum RoomStatus { WAITING, PLAYING, COMPLETED, ABANDONED }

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
    public RoomStatus getRoomStatus() { return roomStatus; }
    public void setRoomStatus(RoomStatus roomStatus) { this.roomStatus = roomStatus; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getGenreIds() { return genreIds; }
    public void setGenreIds(String genreIds) { this.genreIds = genreIds; }
    public String getActorCategory() { return actorCategory; }
    public void setActorCategory(String actorCategory) { this.actorCategory = actorCategory; }
    public String getDirectorCategory() { return directorCategory; }
    public void setDirectorCategory(String directorCategory) { this.directorCategory = directorCategory; }
    public String getTechnicalCategory() { return technicalCategory; }
    public void setTechnicalCategory(String technicalCategory) { this.technicalCategory = technicalCategory; }
    public Long getMinBudget() { return minBudget; }
    public void setMinBudget(Long minBudget) { this.minBudget = minBudget; }
    public Long getMaxBudget() { return maxBudget; }
    public void setMaxBudget(Long maxBudget) { this.maxBudget = maxBudget; }
    public Boolean getIncludeUnknownBudget() { return includeUnknownBudget; }
    public void setIncludeUnknownBudget(Boolean includeUnknownBudget) { this.includeUnknownBudget = includeUnknownBudget; }
    public Integer getTotalMovies() { return totalMovies; }
    public void setTotalMovies(Integer totalMovies) { this.totalMovies = totalMovies; }
    public String getShuffleMode() { return shuffleMode; }
    public void setShuffleMode(String shuffleMode) { this.shuffleMode = shuffleMode; }
    public String getGameType() { return gameType; }
    public void setGameType(String gameType) { this.gameType = gameType; }
    public List<Player> getPlayers() { return players; }
    public void setPlayers(List<Player> players) { this.players = players; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
