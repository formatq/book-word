package com.example.vocabulary.repository;

import com.example.vocabulary.domain.BookWord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BookWordRepository extends JpaRepository<BookWord, Long> {

    interface WordAggregateProjection {
        Long getWordId();
        String getWordText();
        boolean isKnown();
        Instant getKnownAt();
        long getTotalFrequency();
        long getBooksCount();
    }

    Optional<BookWord> findByBookIdAndWordId(Long bookId, Long wordId);

    List<BookWord> findByBookId(Long bookId);

    List<BookWord> findByWordId(Long wordId);

    @Query("""
            SELECT w.id AS wordId,
                   w.text AS wordText,
                   w.known AS known,
                   w.knownAt AS knownAt,
                   SUM(bw.frequency) AS totalFrequency,
                   COUNT(bw.id) AS booksCount
            FROM BookWord bw
            JOIN bw.word w
            WHERE (:bookId IS NULL OR bw.book.id = :bookId)
              AND (:includeKnown = true OR w.known = false)
            GROUP BY w.id, w.text, w.known, w.knownAt
            """)
    List<WordAggregateProjection> summarizeWords(
            @Param("bookId") Long bookId,
            @Param("includeKnown") boolean includeKnown
    );

    @Query("""
            SELECT w.id AS wordId,
                   w.text AS wordText,
                   w.known AS known,
                   w.knownAt AS knownAt,
                   SUM(bw.frequency) AS totalFrequency,
                   COUNT(bw.id) AS booksCount
            FROM BookWord bw
            JOIN bw.word w
            WHERE w.id IN :wordIds
            GROUP BY w.id, w.text, w.known, w.knownAt
            """)
    List<WordAggregateProjection> summarizeWordsByWordIds(@Param("wordIds") Set<Long> wordIds);

    @Query("SELECT DISTINCT bw FROM BookWord bw JOIN FETCH bw.book JOIN FETCH bw.word LEFT JOIN FETCH bw.sentences WHERE bw.word.id = :wordId")
    List<BookWord> findByWordIdWithBookAndSentences(@Param("wordId") Long wordId);
}
