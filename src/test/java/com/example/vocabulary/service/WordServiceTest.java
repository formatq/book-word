package com.example.vocabulary.service;

import com.example.vocabulary.repository.BookWordRepository;
import com.example.vocabulary.repository.WordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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
            public long getTotalFrequency() {
                return totalFrequency;
            }

            @Override
            public long getBooksCount() {
                return booksCount;
            }
        };
    }
}
