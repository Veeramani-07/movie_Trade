package com.tamilcinema.dto;

public class PlayerResponse {
    private Long id;
    private String username;
    private Boolean isHost;
    private Boolean isReady;
    private Boolean isConnected;
    private String completionStatus;
    private Integer score;

    public PlayerResponse() {}
    public PlayerResponse(Long id, String username, Boolean isHost, Boolean isReady, Boolean isConnected, String completionStatus, Integer score) {
        this.id = id; this.username = username; this.isHost = isHost;
        this.isReady = isReady; this.isConnected = isConnected;
        this.completionStatus = completionStatus; this.score = score;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Boolean getIsHost() { return isHost; }
    public void setIsHost(Boolean isHost) { this.isHost = isHost; }
    public Boolean getIsReady() { return isReady; }
    public void setIsReady(Boolean isReady) { this.isReady = isReady; }
    public Boolean getIsConnected() { return isConnected; }
    public void setIsConnected(Boolean isConnected) { this.isConnected = isConnected; }
    public String getCompletionStatus() { return completionStatus; }
    public void setCompletionStatus(String completionStatus) { this.completionStatus = completionStatus; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
}
