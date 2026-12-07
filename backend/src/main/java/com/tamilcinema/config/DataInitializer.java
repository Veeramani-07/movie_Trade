package com.tamilcinema.config;

import com.tamilcinema.entity.*;
import com.tamilcinema.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final GenreRepository genreRepository;
    private final TechnicalCategoryRepository technicalCategoryRepository;

    public DataInitializer(GenreRepository genreRepository,
                           TechnicalCategoryRepository technicalCategoryRepository) {
        this.genreRepository = genreRepository;
        this.technicalCategoryRepository = technicalCategoryRepository;
    }

    @Override
    public void run(String... args) {
        initGenres();
        initTechnicalCategories();
    }

    private void initGenres() {
        if (genreRepository.count() > 0) return;
        List<Object[]> genres = List.of(
            new Object[]{"Action", 28, 1}, new Object[]{"Romance", 10749, 2},
            new Object[]{"Comedy", 35, 3}, new Object[]{"Thriller", 53, 4},
            new Object[]{"Psychological Thriller", null, 5}, new Object[]{"Crime", 80, 6},
            new Object[]{"Gangster", null, 7}, new Object[]{"Horror", 27, 8},
            new Object[]{"Horror Comedy", null, 9}, new Object[]{"Science Fiction", 878, 10},
            new Object[]{"Fantasy", 14, 11}, new Object[]{"Adventure", 12, 12},
            new Object[]{"Mystery", 9648, 13}, new Object[]{"Suspense", null, 14},
            new Object[]{"Drama", 18, 15}, new Object[]{"Family Drama", null, 16},
            new Object[]{"Political Drama", null, 17}, new Object[]{"Historical", 36, 18},
            new Object[]{"Period Drama", null, 19}, new Object[]{"War", 10752, 20},
            new Object[]{"Sports Drama", null, 21}, new Object[]{"Biographical", null, 22},
            new Object[]{"Musical", 10402, 23}, new Object[]{"Dance", null, 24},
            new Object[]{"Action Comedy", null, 25}, new Object[]{"Romantic Comedy", null, 26},
            new Object[]{"Survival", null, 27}, new Object[]{"Supernatural", null, 28},
            new Object[]{"Mythological", null, 29}, new Object[]{"Devotional", null, 30},
            new Object[]{"Heist", null, 31}, new Object[]{"Investigation", null, 32},
            new Object[]{"Courtroom Drama", null, 33}, new Object[]{"Revenge", null, 34},
            new Object[]{"Revenge Thriller", null, 35}, new Object[]{"Disaster", null, 36},
            new Object[]{"Road Movie", null, 37}, new Object[]{"Coming-of-Age", null, 38},
            new Object[]{"Slice of Life", null, 39}, new Object[]{"Social Drama", null, 40},
            new Object[]{"Medical Drama", null, 41}, new Object[]{"Spy Thriller", null, 42},
            new Object[]{"Martial Arts", null, 43}, new Object[]{"Western", 37, 44},
            new Object[]{"Satire", null, 45}, new Object[]{"Dark Comedy", null, 46},
            new Object[]{"Tragedy", null, 47}, new Object[]{"Neo-Noir", null, 48},
            new Object[]{"Animation", 16, 49}, new Object[]{"Family Adventure", null, 50}
        );
        for (Object[] g : genres) {
            Genre genre = new Genre();
            genre.setName((String) g[0]);
            genre.setTmdbId((Integer) g[1]);
            genre.setDisplayOrder((Integer) g[2]);
            genreRepository.save(genre);
        }
    }

    private void initTechnicalCategories() {
        if (technicalCategoryRepository.count() > 0) return;
        List<String[]> categories = List.of(
            new String[]{"Best Music Director", "MUSIC"},
            new String[]{"Best Background Score", "MUSIC"},
            new String[]{"Best Cinematographer", "TECHNICAL"},
            new String[]{"Best Editor", "TECHNICAL"},
            new String[]{"Best Screenwriter", "WRITING"},
            new String[]{"Best Dialogue Writer", "WRITING"},
            new String[]{"Best Production Design", "TECHNICAL"},
            new String[]{"Best Action Choreographer", "CHOREOGRAPHY"},
            new String[]{"Best Dance Choreographer", "CHOREOGRAPHY"},
            new String[]{"Best Film Overall", "OVERALL"}
        );
        for (String[] c : categories) {
            TechnicalCategory tc = new TechnicalCategory();
            tc.setName(c[0]);
            tc.setCategoryType(c[1]);
            technicalCategoryRepository.save(tc);
        }
    }
}
