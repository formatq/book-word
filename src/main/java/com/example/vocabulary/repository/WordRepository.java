package com.example.vocabulary.repository;

import com.example.vocabulary.domain.Word;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WordRepository extends JpaRepository<Word, Long> {

    Optional<Word> findByTextIgnoreCase(String text);

    @Query("SELECT w FROM Word w WHERE LOWER(w.text) IN :texts")
    List<Word> findAllByTextLowerIn(@Param("texts") Collection<String> texts);
}
