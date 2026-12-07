package com.tamilcinema.dto;

import java.time.LocalDate;
import java.util.List;

public class MovieResponse {
    private Long id;
    private Long tmdbId;
    private String title;
    private String originalTitle;
    private String language;
    private LocalDate releaseDate;
    private String overview;
    private String posterPath;
    private Long budget;
    private Long revenue;
    private Double rating;
    private Integer voteCount;
    private String budgetSource;
    private Boolean budgetVerified;
    private List<String> genres;
    private List<String> actors;
    private List<String> directors;

    public MovieResponse() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTmdbId() { return tmdbId; }
    public void setTmdbId(Long tmdbId) { this.tmdbId = tmdbId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getOriginalTitle() { return originalTitle; }
    public void setOriginalTitle(String originalTitle) { this.originalTitle = originalTitle; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public LocalDate getReleaseDate() { return releaseDate; }
    public void setReleaseDate(LocalDate releaseDate) { this.releaseDate = releaseDate; }
    public String getOverview() { return overview; }
    public void setOverview(String overview) { this.overview = overview; }
    public String getPosterPath() { return posterPath; }
    public void setPosterPath(String posterPath) { this.posterPath = posterPath; }
    public Long getBudget() { return budget; }
    public void setBudget(Long budget) { this.budget = budget; }
    public Long getRevenue() { return revenue; }
    public void setRevenue(Long revenue) { this.revenue = revenue; }
    public Double getRating() { return rating; }
    public void setRating(Double rating) { this.rating = rating; }
    public Integer getVoteCount() { return voteCount; }
    public void setVoteCount(Integer voteCount) { this.voteCount = voteCount; }
    public String getBudgetSource() { return budgetSource; }
    public void setBudgetSource(String budgetSource) { this.budgetSource = budgetSource; }
    public Boolean getBudgetVerified() { return budgetVerified; }
    public void setBudgetVerified(Boolean budgetVerified) { this.budgetVerified = budgetVerified; }
    public List<String> getGenres() { return genres; }
    public void setGenres(List<String> genres) { this.genres = genres; }
    public List<String> getActors() { return actors; }
    public void setActors(List<String> actors) { this.actors = actors; }
    public List<String> getDirectors() { return directors; }
    public void setDirectors(List<String> directors) { this.directors = directors; }
}
