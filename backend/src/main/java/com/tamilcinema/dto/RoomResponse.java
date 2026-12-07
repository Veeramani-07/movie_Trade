package com.tamilcinema.dto;

import java.util.List;

public class RoomResponse {
    private Long id;
    private String roomCode;
    private String roomName;
    private String hostUsername;
    private Integer maxPlayers;
    private String roomStatus;
    private String language;
    private String gameType;
    private Integer totalMovies;
    private String shuffleMode;
    private List<PlayerResponse> players;
    private String playerToken;
    private Boolean isHost;

    public RoomResponse() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public String getRoomName() { return roomName; }
    public void setRoomName(String roomName) { this.roomName = roomName; }
    public String getHostUsername() { return hostUsername; }
    public void setHostUsername(String hostUsername) { this.hostUsername = hostUsername; }
    public Integer getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(Integer maxPlayers) { this.maxPlayers = maxPlayers; }
    public String getRoomStatus() { return roomStatus; }
    public void setRoomStatus(String roomStatus) { this.roomStatus = roomStatus; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getGameType() { return gameType; }
    public void setGameType(String gameType) { this.gameType = gameType; }
    public Integer getTotalMovies() { return totalMovies; }
    public void setTotalMovies(Integer totalMovies) { this.totalMovies = totalMovies; }
    public String getShuffleMode() { return shuffleMode; }
    public void setShuffleMode(String shuffleMode) { this.shuffleMode = shuffleMode; }
    public List<PlayerResponse> getPlayers() { return players; }
    public void setPlayers(List<PlayerResponse> players) { this.players = players; }
    public String getPlayerToken() { return playerToken; }
    public void setPlayerToken(String playerToken) { this.playerToken = playerToken; }
    public Boolean getIsHost() { return isHost; }
    public void setIsHost(Boolean isHost) { this.isHost = isHost; }
}
