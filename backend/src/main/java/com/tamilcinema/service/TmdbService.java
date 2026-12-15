package com.tamilcinema.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import java.util.*;

@Service
public class TmdbService {

    @Value("${tmdb.api.base-url}")
    private String baseUrl;

    @Value("${tmdb.api.key}")
    private String apiKey;

    @Value("${tmdb.api.access-token}")
    private String accessToken;

    @Value("${tmdb.image.base-url}")
    private String imageBaseUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpHeaders bearerHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return headers;
    }

    private JsonNode get(String path, Map<String, String> params) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(baseUrl + path);
            if (params != null) params.forEach(builder::queryParam);
            ResponseEntity<String> response = restTemplate.exchange(
                builder.toUriString(), HttpMethod.GET,
                new HttpEntity<>(bearerHeaders()), String.class);
            return objectMapper.readTree(response.getBody());
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }

    @Cacheable(value = "tmdb", key = "'search_' + #query + '_' + #language")
    public JsonNode searchMovies(String query, String language) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("query", query);
        params.put("language", "en-US");
        if (language != null && !language.equals("all")) {
            params.put("with_original_language", language);
        }
        return get("/search/movie", params);
    }

    @Cacheable(value = "tmdb", key = "'movie_' + #movieId")
    public JsonNode getMovieDetails(Long movieId) {
        return get("/movie/" + movieId, Map.of("append_to_response", "credits,keywords"));
    }

    @Cacheable(value = "tmdb", key = "'credits_' + #movieId")
    public JsonNode getMovieCredits(Long movieId) {
        return get("/movie/" + movieId + "/credits", null);
    }

    @Cacheable(value = "tmdb", key = "'popular_' + #language + '_' + #page")
    public JsonNode getPopularMovies(String language, int page) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("page", String.valueOf(page));
        if (language != null && !language.equals("all")) {
            params.put("with_original_language", language);
        }
        params.put("sort_by", "popularity.desc");
        return get("/discover/movie", params);
    }

    @Cacheable(value = "tmdb", key = "'genres'")
    public JsonNode getGenres() {
        return get("/genre/movie/list", Map.of("language", "en-US"));
    }

    @Cacheable(value = "tmdb", key = "'person_' + #personId")
    public JsonNode getPersonDetails(Long personId) {
        return get("/person/" + personId, Map.of("append_to_response", "movie_credits"));
    }

    @Cacheable(value = "tmdb", key = "'discover_' + #language + '_' + #genreId + '_' + #page")
    public JsonNode discoverMovies(String language, Integer genreId, int page) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("page", String.valueOf(page));
        params.put("sort_by", "popularity.desc");
        if (language != null && !language.equals("all")) {
            params.put("with_original_language", language);
        }
        if (genreId != null) {
            params.put("with_genres", String.valueOf(genreId));
        }
        return get("/discover/movie", params);
    }

    /** Free form discover call (year range, sort order, minimum votes ...). Not cached on purpose. */
    public JsonNode discover(Map<String, String> params) {
        return get("/discover/movie", params);
    }

    @Cacheable(value = "tmdb", key = "'person_search_' + #name")
    public JsonNode searchPerson(String name) {
        return get("/search/person", Map.of("query", name, "language", "en-US"));
    }

    public String getFullImageUrl(String posterPath) {
        if (posterPath == null || posterPath.isEmpty()) return null;
        return imageBaseUrl + posterPath;
    }
}
