package com.example.vocabulary.service;

import com.example.vocabulary.domain.Book;
import com.example.vocabulary.domain.BookWord;
import com.example.vocabulary.domain.Word;
import com.example.vocabulary.infrastructure.epub.EpubTextExtractor;
import com.example.vocabulary.infrastructure.text.TextProcessor;
import com.example.vocabulary.repository.BookRepository;
import com.example.vocabulary.repository.BookWordRepository;
import com.example.vocabulary.repository.WordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private WordRepository wordRepository;

    @Mock
    private BookWordRepository bookWordRepository;

    @Mock
    private EpubTextExtractor epubTextExtractor;

    @Mock
    private TextProcessor textProcessor;

    @InjectMocks
    private BookService bookService;

    @Test
    void importBook_aggregatesAndPersistsInBatch() throws IOException {
        MultipartFile file = new MockMultipartFile(
                "file",
                "demo.epub",
                "application/epub+zip",
                "fake-content".getBytes()
        );
        when(bookRepository.existsByFileName("demo.epub")).thenReturn(false);
        when(epubTextExtractor.extract(any())).thenReturn(new EpubTextExtractor.EpubExtractResult("Demo", "plain text"));

        String sentenceOne = "Apple banana apple";
        String sentenceTwo = "Banana cherry";
        when(textProcessor.splitIntoSentences("plain text")).thenReturn(List.of(sentenceOne, sentenceTwo));
        when(textProcessor.wordsInSentence(sentenceOne)).thenReturn(List.of(
                new TextProcessor.WordInSentence("apple", sentenceOne),
                new TextProcessor.WordInSentence("banana", sentenceOne),
                new TextProcessor.WordInSentence("apple", sentenceOne)
        ));
        when(textProcessor.wordsInSentence(sentenceTwo)).thenReturn(List.of(
                new TextProcessor.WordInSentence("banana", sentenceTwo),
                new TextProcessor.WordInSentence("cherry", sentenceTwo)
        ));

        when(bookRepository.save(any(Book.class))).thenAnswer(invocation -> {
            Book saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        Word existingBanana = new Word();
        existingBanana.setId(2L);
        existingBanana.setText("banana");
        existingBanana.setKnown(false);
        when(wordRepository.findAllByTextLowerIn(eq(Set.of("apple", "banana", "cherry"))))
                .thenReturn(List.of(existingBanana));
        when(wordRepository.saveAll(anyList())).thenAnswer(invocation -> assignWordIds(invocation.getArgument(0), 100L));
        when(bookWordRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Book> result = bookService.importBook(file);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(10L);
        verify(wordRepository).findAllByTextLowerIn(eq(Set.of("apple", "banana", "cherry")));
        verify(wordRepository, never()).findByTextIgnoreCase(anyString());
        verify(wordRepository, times(1)).saveAll(anyList());

        ArgumentCaptor<List<BookWord>> captor = ArgumentCaptor.forClass(List.class);
        verify(bookWordRepository).saveAll(captor.capture());
        List<BookWord> savedBookWords = captor.getValue();
        assertThat(savedBookWords).hasSize(3);

        Map<String, BookWord> byWord = toByWord(savedBookWords);
        assertThat(byWord.get("apple").getFrequency()).isEqualTo(2);
        assertThat(byWord.get("banana").getFrequency()).isEqualTo(2);
        assertThat(byWord.get("cherry").getFrequency()).isEqualTo(1);

        assertThat(byWord.get("apple").getSentences()).extracting(s -> s.getText()).containsExactly(sentenceOne, sentenceOne);
        assertThat(byWord.get("banana").getSentences()).extracting(s -> s.getText()).containsExactly(sentenceOne, sentenceTwo);
        assertThat(byWord.get("cherry").getSentences()).extracting(s -> s.getText()).containsExactly(sentenceTwo);
        assertThat(byWord.get("banana").getSentences()).extracting(s -> s.getOrderIndex()).containsExactly(0, 1);
    }

    private static List<Word> assignWordIds(List<Word> words, long firstId) {
        AtomicLong nextId = new AtomicLong(firstId);
        for (Word word : words) {
            if (word.getId() == null) {
                word.setId(nextId.getAndIncrement());
            }
        }
        return words;
    }

    private static Map<String, BookWord> toByWord(Collection<BookWord> bookWords) {
        Map<String, BookWord> byWord = new HashMap<>();
        bookWords.forEach(bookWord -> byWord.put(bookWord.getWord().getText(), bookWord));
        return byWord;
    }
}
