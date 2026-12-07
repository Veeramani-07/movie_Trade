package com.tamilcinema.service;

import com.tamilcinema.dto.MovieResponse;
import com.tamilcinema.entity.Game;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ShuffleService {

    public List<MovieResponse> shuffle(List<MovieResponse> movies, String mode, long seed, int count) {
        if (movies.isEmpty()) return movies;
        List<MovieResponse> pool = new ArrayList<>(movies);
        Random random = new Random(seed);

        List<MovieResponse> result = switch (mode.toUpperCase()) {
            case "SMART" -> smartShuffle(pool, random);
            case "COMPLETELY_RANDOM" -> completelyRandom(pool, random);
            case "CLASSIC_BLIND" -> classicBlind(pool, random);
            case "REVERSE" -> reverseShuffle(pool, random);
            case "DIFFICULTY" -> difficultyShuffle(pool, random);
            case "ERA" -> eraShuffle(pool, random);
            case "BUDGET" -> budgetShuffle(pool, random);
            case "ACTOR" -> actorShuffle(pool, random);
            case "DIRECTOR" -> directorShuffle(pool, random);
            default -> normalShuffle(pool, random);
        };

        return result.stream().limit(count).collect(Collectors.toList());
    }

    private List<MovieResponse> normalShuffle(List<MovieResponse> movies, Random random) {
        Collections.shuffle(movies, random);
        return movies;
    }

    private List<MovieResponse> smartShuffle(List<MovieResponse> movies, Random random) {
        movies.sort((a, b) -> Double.compare(
            b.getRating() != null ? b.getRating() : 0,
            a.getRating() != null ? a.getRating() : 0));
        int half = movies.size() / 2;
        List<MovieResponse> popular = new ArrayList<>(movies.subList(0, half));
        List<MovieResponse> lesserKnown = new ArrayList<>(movies.subList(half, movies.size()));
        Collections.shuffle(popular, random);
        Collections.shuffle(lesserKnown, random);
        List<MovieResponse> result = new ArrayList<>();
        int i = 0, j = 0;
        while (i < popular.size() || j < lesserKnown.size()) {
            if (i < popular.size()) result.add(popular.get(i++));
            if (j < lesserKnown.size()) result.add(lesserKnown.get(j++));
        }
        return result;
    }

    private List<MovieResponse> completelyRandom(List<MovieResponse> movies, Random random) {
        Collections.shuffle(movies, random);
        return movies;
    }

    private List<MovieResponse> classicBlind(List<MovieResponse> movies, Random random) {
        Collections.shuffle(movies, random);
        return movies;
    }

    private List<MovieResponse> reverseShuffle(List<MovieResponse> movies, Random random) {
        Collections.shuffle(movies, random);
        Collections.reverse(movies);
        return movies;
    }

    private List<MovieResponse> difficultyShuffle(List<MovieResponse> movies, Random random) {
        movies.sort((a, b) -> Double.compare(
            b.getRating() != null ? b.getRating() : 0,
            a.getRating() != null ? a.getRating() : 0));
        List<MovieResponse> blockbusters = new ArrayList<>(movies.subList(0, Math.min(3, movies.size())));
        List<MovieResponse> underrated = new ArrayList<>(movies.subList(Math.min(3, movies.size()), movies.size()));
        Collections.shuffle(underrated, random);
        List<MovieResponse> result = new ArrayList<>(blockbusters);
        result.addAll(underrated);
        Collections.shuffle(result, random);
        return result;
    }

    private List<MovieResponse> eraShuffle(List<MovieResponse> movies, Random random) {
        Map<Integer, List<MovieResponse>> byDecade = new LinkedHashMap<>();
        for (MovieResponse m : movies) {
            int decade = m.getReleaseDate() != null ? (m.getReleaseDate().getYear() / 10) * 10 : 2000;
            byDecade.computeIfAbsent(decade, k -> new ArrayList<>()).add(m);
        }
        List<MovieResponse> result = new ArrayList<>();
        List<List<MovieResponse>> decades = new ArrayList<>(byDecade.values());
        decades.forEach(d -> Collections.shuffle(d, random));
        int maxSize = decades.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < maxSize; i++) {
            for (List<MovieResponse> decade : decades) {
                if (i < decade.size()) result.add(decade.get(i));
            }
        }
        return result;
    }

    private List<MovieResponse> budgetShuffle(List<MovieResponse> movies, Random random) {
        List<MovieResponse> withBudget = movies.stream()
            .filter(m -> m.getBudget() != null && m.getBudget() > 0)
            .sorted(Comparator.comparingLong(MovieResponse::getBudget))
            .collect(Collectors.toList());
        List<MovieResponse> withoutBudget = movies.stream()
            .filter(m -> m.getBudget() == null || m.getBudget() == 0)
            .collect(Collectors.toList());
        Collections.shuffle(withoutBudget, random);
        List<MovieResponse> result = new ArrayList<>(withBudget);
        result.addAll(withoutBudget);
        Collections.shuffle(result, random);
        return result;
    }

    private List<MovieResponse> actorShuffle(List<MovieResponse> movies, Random random) {
        Map<String, List<MovieResponse>> byActor = new LinkedHashMap<>();
        for (MovieResponse m : movies) {
            String key = m.getActors() != null && !m.getActors().isEmpty() ? m.getActors().get(0) : "Unknown";
            byActor.computeIfAbsent(key, k -> new ArrayList<>()).add(m);
        }
        List<MovieResponse> result = new ArrayList<>();
        byActor.values().forEach(list -> { Collections.shuffle(list, random); result.addAll(list); });
        Collections.shuffle(result, random);
        return result;
    }

    private List<MovieResponse> directorShuffle(List<MovieResponse> movies, Random random) {
        Map<String, List<MovieResponse>> byDirector = new LinkedHashMap<>();
        for (MovieResponse m : movies) {
            String key = m.getDirectors() != null && !m.getDirectors().isEmpty() ? m.getDirectors().get(0) : "Unknown";
            byDirector.computeIfAbsent(key, k -> new ArrayList<>()).add(m);
        }
        List<MovieResponse> result = new ArrayList<>();
        byDirector.values().forEach(list -> { Collections.shuffle(list, random); result.addAll(list); });
        Collections.shuffle(result, random);
        return result;
    }
}
