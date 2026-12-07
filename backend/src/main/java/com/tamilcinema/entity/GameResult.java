package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "game_results")
public class GameResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "game_id") private Game game;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "player_id") private Player player;
    private Integer finalScore;
    private Integer rank;
    private Long completionTimeMs;
    private Boolean isWinner = false;
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Game getGame() { return game; }
    public void setGame(Game game) { this.game = game; }
    public Player getPlayer() { return player; }
    public void setPlayer(Player player) { this.player = player; }
    public Integer getFinalScore() { return finalScore; }
    public void setFinalScore(Integer finalScore) { this.finalScore = finalScore; }
    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }
    public Long getCompletionTimeMs() { return completionTimeMs; }
    public void setCompletionTimeMs(Long completionTimeMs) { this.completionTimeMs = completionTimeMs; }
    public Boolean getIsWinner() { return isWinner; }
    public void setIsWinner(Boolean isWinner) { this.isWinner = isWinner; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
