package com.tamilcinema.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class CreateRoomRequest {
    @NotBlank private String username;
    @NotBlank private String roomName;
    private String language = "ta";
    private String genreIds;
    private String actorCategory;
    private String directorCategory;
    private String technicalCategory;
    private Long minBudget;
    private Long maxBudget;
    private Boolean includeUnknownBudget = true;
    @NotNull private Integer totalMovies = 10;
    private String shuffleMode = "NORMAL";
    private String gameType = "BLIND_RANKING";
    private Integer maxPlayers = 8;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getRoomName() { return roomName; }
    public void setRoomName(String roomName) { this.roomName = roomName; }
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
    public Integer getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(Integer maxPlayers) { this.maxPlayers = maxPlayers; }
}
