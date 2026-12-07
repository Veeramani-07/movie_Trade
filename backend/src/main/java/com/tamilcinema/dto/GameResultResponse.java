package com.tamilcinema.dto;

import java.util.List;

public class GameResultResponse {
    private Long playerId;
    private String username;
    private Integer finalScore;
    private Integer rank;
    private Long completionTimeMs;
    private Boolean isWinner;
    private List<RankingDetail> rankings;

    public GameResultResponse() {}

    public static class RankingDetail {
        private Integer rankPosition;
        private String movieTitle;
        private String posterPath;
        private Long movieId;

        public RankingDetail() {}
        public RankingDetail(Integer rankPosition, String movieTitle, String posterPath, Long movieId) {
            this.rankPosition = rankPosition; this.movieTitle = movieTitle;
            this.posterPath = posterPath; this.movieId = movieId;
        }
        public Integer getRankPosition() { return rankPosition; }
        public void setRankPosition(Integer rankPosition) { this.rankPosition = rankPosition; }
        public String getMovieTitle() { return movieTitle; }
        public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
        public String getPosterPath() { return posterPath; }
        public void setPosterPath(String posterPath) { this.posterPath = posterPath; }
        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
    }

    public Long getPlayerId() { return playerId; }
    public void setPlayerId(Long playerId) { this.playerId = playerId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Integer getFinalScore() { return finalScore; }
    public void setFinalScore(Integer finalScore) { this.finalScore = finalScore; }
    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }
    public Long getCompletionTimeMs() { return completionTimeMs; }
    public void setCompletionTimeMs(Long completionTimeMs) { this.completionTimeMs = completionTimeMs; }
    public Boolean getIsWinner() { return isWinner; }
    public void setIsWinner(Boolean isWinner) { this.isWinner = isWinner; }
    public List<RankingDetail> getRankings() { return rankings; }
    public void setRankings(List<RankingDetail> rankings) { this.rankings = rankings; }
}
