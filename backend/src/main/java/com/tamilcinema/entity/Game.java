package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "games")
public class Game {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "room_id") private Room room;
    @Enumerated(EnumType.STRING) private GameType gameType = GameType.BLIND_RANKING;
    private String language;
    private String genreIds;
    private Long minBudget;
    private Long maxBudget;
    private Integer totalMovies;
    private String shuffleMode;
    private Long randomSeed;
    @Enumerated(EnumType.STRING) private GameStatus gameStatus = GameStatus.PENDING;

    @OneToMany(mappedBy = "game", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @OrderBy("sequenceOrder ASC")
    private List<GameMovie> gameMovies = new ArrayList<>();

    @Column(updatable = false) private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;

    public enum GameType { BLIND_RANKING, MOVIE_BATTLE, GUESS_MOVIE, BEST_MOVIE, ACTOR_BATTLE, DIRECTOR_BATTLE, MUSIC_BATTLE, BOX_OFFICE_BATTLE, BUDGET_CHALLENGE, RANDOM_CHALLENGE }
    public enum GameStatus { PENDING, ACTIVE, COMPLETED, ABANDONED }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }
    public GameType getGameType() { return gameType; }
    public void setGameType(GameType gameType) { this.gameType = gameType; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getGenreIds() { return genreIds; }
    public void setGenreIds(String genreIds) { this.genreIds = genreIds; }
    public Long getMinBudget() { return minBudget; }
    public void setMinBudget(Long minBudget) { this.minBudget = minBudget; }
    public Long getMaxBudget() { return maxBudget; }
    public void setMaxBudget(Long maxBudget) { this.maxBudget = maxBudget; }
    public Integer getTotalMovies() { return totalMovies; }
    public void setTotalMovies(Integer totalMovies) { this.totalMovies = totalMovies; }
    public String getShuffleMode() { return shuffleMode; }
    public void setShuffleMode(String shuffleMode) { this.shuffleMode = shuffleMode; }
    public Long getRandomSeed() { return randomSeed; }
    public void setRandomSeed(Long randomSeed) { this.randomSeed = randomSeed; }
    public GameStatus getGameStatus() { return gameStatus; }
    public void setGameStatus(GameStatus gameStatus) { this.gameStatus = gameStatus; }
    public List<GameMovie> getGameMovies() { return gameMovies; }
    public void setGameMovies(List<GameMovie> gameMovies) { this.gameMovies = gameMovies; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
}
