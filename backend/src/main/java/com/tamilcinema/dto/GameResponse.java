package com.tamilcinema.dto;

import java.util.List;

public class GameResponse {
    private Long id;
    private String gameType;
    private String gameStatus;
    private Integer totalMovies;
    private String shuffleMode;
    private List<MovieResponse> movies;
    private Long roomId;
    private String roomCode;

    public GameResponse() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getGameType() { return gameType; }
    public void setGameType(String gameType) { this.gameType = gameType; }
    public String getGameStatus() { return gameStatus; }
    public void setGameStatus(String gameStatus) { this.gameStatus = gameStatus; }
    public Integer getTotalMovies() { return totalMovies; }
    public void setTotalMovies(Integer totalMovies) { this.totalMovies = totalMovies; }
    public String getShuffleMode() { return shuffleMode; }
    public void setShuffleMode(String shuffleMode) { this.shuffleMode = shuffleMode; }
    public List<MovieResponse> getMovies() { return movies; }
    public void setMovies(List<MovieResponse> movies) { this.movies = movies; }
    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
}
