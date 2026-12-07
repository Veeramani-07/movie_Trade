package com.tamilcinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "players")
public class Player {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String username;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "room_id") private Room room;
    @Column(unique = true, nullable = false) private String playerToken;
    private Boolean isHost = false;
    private Boolean isReady = false;
    private Boolean isConnected = true;
    @Enumerated(EnumType.STRING) private CompletionStatus completionStatus = CompletionStatus.NOT_STARTED;
    private Integer score = 0;
    private Long completionTimeMs;
    @Column(updatable = false) private LocalDateTime joinedAt = LocalDateTime.now();

    public enum CompletionStatus { NOT_STARTED, IN_PROGRESS, COMPLETED }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }
    public String getPlayerToken() { return playerToken; }
    public void setPlayerToken(String playerToken) { this.playerToken = playerToken; }
    public Boolean getIsHost() { return isHost; }
    public void setIsHost(Boolean isHost) { this.isHost = isHost; }
    public Boolean getIsReady() { return isReady; }
    public void setIsReady(Boolean isReady) { this.isReady = isReady; }
    public Boolean getIsConnected() { return isConnected; }
    public void setIsConnected(Boolean isConnected) { this.isConnected = isConnected; }
    public CompletionStatus getCompletionStatus() { return completionStatus; }
    public void setCompletionStatus(CompletionStatus completionStatus) { this.completionStatus = completionStatus; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public Long getCompletionTimeMs() { return completionTimeMs; }
    public void setCompletionTimeMs(Long completionTimeMs) { this.completionTimeMs = completionTimeMs; }
    public LocalDateTime getJoinedAt() { return joinedAt; }
}
