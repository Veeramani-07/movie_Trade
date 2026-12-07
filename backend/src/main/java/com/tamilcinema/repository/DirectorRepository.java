package com.tamilcinema.repository;

import com.tamilcinema.entity.Director;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DirectorRepository extends JpaRepository<Director, Long> {
    Optional<Director> findByTmdbId(Long tmdbId);
    List<Director> findByCategory(String category);
    List<Director> findByPrimaryLanguage(String language);
}
