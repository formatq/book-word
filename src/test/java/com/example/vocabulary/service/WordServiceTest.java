package com.example.vocabulary.service;

import com.example.vocabulary.domain.Word;
import com.example.vocabulary.repository.BookWordRepository;
import com.example.vocabulary.repository.WordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WordServiceTest {

    @Mock
    private WordRepository wordRepository;

    @Mock
    private BookWordRepository bookWordRepository;

    @InjectMocks
    private WordService wordService;

    @Test
    void listWords_sortsByFrequencyAndThenAlphabetical() {
        when(bookWordRepository.summarizeWords(null, false)).thenReturn(List.of(
                aggregate(1L, "zeta", false, 5, 2),
                aggregate(2L, "alpha", false, 5, 1),
                aggregate(3L, "beta", false, 7, 3)
        ));

        List<WordService.WordListItem> result = wordService.listWords(null, false, "frequency");

        assertThat(result).extracting(WordService.WordListItem::text).containsExactly("beta", "alpha", "zeta");
        assertThat(result).extracting(WordService.WordListItem::totalFrequency).containsExactly(7, 5, 5);
        assertThat(result).extracting(WordService.WordListItem::booksCount).containsExactly(3, 1, 2);
        verify(bookWordRepository).summarizeWords(null, false);
        verifyNoInteractions(wordRepository);
    }

    @Test
    void listWords_sortsAlphabetically() {
        when(bookWordRepository.summarizeWords(42L, true)).thenReturn(List.of(
                aggregate(10L, "pear", true, 2, 1),
                aggregate(11L, "apple", false, 8, 4),
                aggregate(12L, "orange", false, 5, 2)
        ));

        List<WordService.WordListItem> result = wordService.listWords(42L, true, "alphabetical");

        assertThat(result).extracting(WordService.WordListItem::text).containsExactly("apple", "orange", "pear");
        verify(bookWordRepository).summarizeWords(42L, true);
        verifyNoInteractions(wordRepository);
    }

    @Test
    void findSimilarWords_returnsPluralOrSingularVariants() {
        when(wordRepository.findById(1L)).thenReturn(Optional.of(word(1L, "book", false)));
        when(wordRepository.findAllByTextLowerIn(argThat(set ->
                set != null && set.contains("book") && set.contains("books")
        )))
                .thenReturn(List.of(
                        word(1L, "book", false),
                        word(2L, "books", false)
                ));
        when(bookWordRepository.summarizeWordsByWordIds(Set.of(2L)))
                .thenReturn(List.of(aggregate(2L, "books", false, 11, 1)));

        Optional<List<WordService.WordListItem>> result = wordService.findSimilarWords(1L, false);

        assertThat(result).isPresent();
        assertThat(result.get()).extracting(WordService.WordListItem::text).containsExactly("books");
        assertThat(result.get()).extracting(WordService.WordListItem::totalFrequency).containsExactly(11);
    }

    @Test
    void findSimilarWords_excludesKnownByDefault() {
        when(wordRepository.findById(1L)).thenReturn(Optional.of(word(1L, "book", false)));
        when(wordRepository.findAllByTextLowerIn(argThat(set ->
                set != null && set.contains("book") && set.contains("books")
        )))
                .thenReturn(List.of(
                        word(1L, "book", false),
                        word(2L, "books", true)
                ));

        Optional<List<WordService.WordListItem>> result = wordService.findSimilarWords(1L, false);

        assertThat(result).isPresent();
        assertThat(result.get()).isEmpty();
    }

    @Test
    void findSimilarWords_matchesIngAndEdForms() {
        when(wordRepository.findById(5L)).thenReturn(Optional.of(word(5L, "develop", false)));
        when(wordRepository.findAllByTextLowerIn(argThat(set ->
                set != null && set.contains("developing") && set.contains("developed") && !set.contains("development")
        )))
                .thenReturn(List.of(
                        word(5L, "develop", false),
                        word(6L, "developing", false),
                        word(7L, "developed", false)
                ));
        when(bookWordRepository.summarizeWordsByWordIds(Set.of(6L, 7L)))
                .thenReturn(List.of(
                        aggregate(6L, "developing", false, 11, 1),
                        aggregate(7L, "developed", false, 9, 1)
                ));

        Optional<List<WordService.WordListItem>> result = wordService.findSimilarWords(5L, false);

        assertThat(result).isPresent();
        assertThat(result.get()).extracting(WordService.WordListItem::text)
                .containsExactly("developing", "developed");
    }

    @Test
    void setKnown_setsKnownAtWhenTurningKnown() {
        Word word = word(20L, "alpha", false);
        when(wordRepository.findById(20L)).thenReturn(Optional.of(word));
        when(wordRepository.save(any(Word.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Word> result = wordService.setKnown(20L, true);

        assertThat(result).isPresent();
        assertThat(result.get().isKnown()).isTrue();
        assertThat(result.get().getKnownAt()).isNotNull();
    }

    @Test
    void setKnown_clearsKnownAtWhenTurningUnknown() {
        Word word = word(21L, "beta", true);
        word.setKnownAt(Instant.now().minusSeconds(60));
        when(wordRepository.findById(21L)).thenReturn(Optional.of(word));
        when(wordRepository.save(any(Word.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Word> result = wordService.setKnown(21L, false);

        assertThat(result).isPresent();
        assertThat(result.get().isKnown()).isFalse();
        assertThat(result.get().getKnownAt()).isNull();
    }

    private static BookWordRepository.WordAggregateProjection aggregate(
            Long id,
            String text,
            boolean known,
            long totalFrequency,
            long booksCount
    ) {
        return new BookWordRepository.WordAggregateProjection() {
            @Override
            public Long getWordId() {
                return id;
            }

            @Override
            public String getWordText() {
                return text;
            }

            @Override
            public boolean isKnown() {
                return known;
            }

            @Override
            public Instant getKnownAt() {
                return null;
            }

            @Override
            public long getTotalFrequency() {
                return totalFrequency;
            }

            @Override
            public long getBooksCount() {
                return booksCount;
            }
        };
    }

    private static Word word(Long id, String text, boolean known) {
        Word word = new Word();
        word.setId(id);
        word.setText(text);
        word.setKnown(known);
        return word;
    }
}
