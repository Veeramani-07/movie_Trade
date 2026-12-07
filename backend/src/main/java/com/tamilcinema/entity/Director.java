package com.tamilcinema.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "directors")
public class Director {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private Long tmdbId;
    @Column(nullable = false) private String name;
    private String profilePath;
    private String biography;
    private String primaryLanguage;
    private String category;
    private Double popularity;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTmdbId() { return tmdbId; }
    public void setTmdbId(Long tmdbId) { this.tmdbId = tmdbId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getProfilePath() { return profilePath; }
    public void setProfilePath(String profilePath) { this.profilePath = profilePath; }
    public String getBiography() { return biography; }
    public void setBiography(String biography) { this.biography = biography; }
    public String getPrimaryLanguage() { return primaryLanguage; }
    public void setPrimaryLanguage(String primaryLanguage) { this.primaryLanguage = primaryLanguage; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Double getPopularity() { return popularity; }
    public void setPopularity(Double popularity) { this.popularity = popularity; }
}
