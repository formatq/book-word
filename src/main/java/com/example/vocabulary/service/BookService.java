package com.example.vocabulary.service;

import com.example.vocabulary.domain.Book;
import com.example.vocabulary.domain.BookWord;
import com.example.vocabulary.domain.Sentence;
import com.example.vocabulary.domain.Word;
import com.example.vocabulary.infrastructure.epub.EpubTextExtractor;
import com.example.vocabulary.infrastructure.text.TextProcessor;
import com.example.vocabulary.repository.BookRepository;
import com.example.vocabulary.repository.BookWordRepository;
import com.example.vocabulary.repository.WordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookService {

    private static final int MAX_SENTENCES_PER_BOOK_WORD = 2;

    private final BookRepository bookRepository;
    private final WordRepository wordRepository;
    private final BookWordRepository bookWordRepository;
    private final EpubTextExtractor epubTextExtractor;
    private final TextProcessor textProcessor;

    @Transactional
    public Optional<Book> importBook(MultipartFile file) throws IOException {
        String fileName = file.getOriginalFilename();
        log.info("importBook started: fileName={}", fileName);
        if (fileName == null || fileName.isBlank()) {
            log.warn("importBook: empty filename, skipping");
            return Optional.empty();
        }
        String normalizedFileName = fileName.trim();
        if (bookRepository.existsByFileName(normalizedFileName)) {
            log.warn("importBook: book already exists, fileName={}", normalizedFileName);
            return Optional.empty();
        }

        try (InputStream is = file.getInputStream()) {
            log.info("importBook: extracting EPUB text");
            var result = epubTextExtractor.extract(is);
            String title = result.getTitle();
            String plainText = result.getPlainText();
            log.info("importBook: extracted title={}, plainTextLength={}", title, plainText.length());

            Book book = new Book();
            book.setTitle(title);
            book.setFileName(normalizedFileName);
            bookRepository.save(book);
            log.info("importBook: saved book id={}", book.getId());

            List<String> sentences = textProcessor.splitIntoSentences(plainText);
            log.info("importBook: split into sentences count={}", sentences.size());
            Map<String, WordStats> wordStatsByText = aggregateWords(sentences);
            Map<String, Word> wordsByText = resolveWords(wordStatsByText.keySet());
            List<BookWord> savedBookWords = persistBookWords(book, wordStatsByText, wordsByText);

            log.info("importBook ended: bookId={}, sentences={}, bookWords={}", book.getId(), sentences.size(), savedBookWords.size());
            return Optional.of(book);
        }
    }

    private Map<String, WordStats> aggregateWords(List<String> sentences) {
        Map<String, WordStats> statsByWord = new LinkedHashMap<>();
        for (String sentenceText : sentences) {
            List<TextProcessor.WordInSentence> wordInSentences = textProcessor.wordsInSentence(sentenceText);
            for (TextProcessor.WordInSentence wis : wordInSentences) {
                WordStats stats = statsByWord.computeIfAbsent(wis.getWord(), ignored -> new WordStats());
                stats.incrementFrequency();
                if (stats.sentences().size() < MAX_SENTENCES_PER_BOOK_WORD) {
                    stats.sentences().add(truncateSentence(wis.getSentence()));
                }
            }
        }
        return statsByWord;
    }

    private Map<String, Word> resolveWords(Set<String> texts) {
        if (texts.isEmpty()) {
            return Map.of();
        }
        List<Word> existingWords = wordRepository.findAllByTextLowerIn(texts);
        Map<String, Word> wordsByText = new HashMap<>();
        existingWords.forEach(word -> wordsByText.put(word.getText().toLowerCase(Locale.ROOT), word));

        List<Word> missingWords = texts.stream()
                .filter(text -> !wordsByText.containsKey(text))
                .map(text -> {
                    Word word = new Word();
                    word.setText(text);
                    return word;
                })
                .toList();

        if (!missingWords.isEmpty()) {
            List<Word> savedMissingWords = wordRepository.saveAll(missingWords);
            savedMissingWords.forEach(word -> wordsByText.put(word.getText().toLowerCase(Locale.ROOT), word));
        }
        return wordsByText;
    }

    private List<BookWord> persistBookWords(Book book, Map<String, WordStats> wordStatsByText, Map<String, Word> wordsByText) {
        List<BookWord> bookWords = new ArrayList<>(wordStatsByText.size());
        for (Map.Entry<String, WordStats> entry : wordStatsByText.entrySet()) {
            String text = entry.getKey();
            WordStats stats = entry.getValue();
            Word word = wordsByText.get(text);
            if (word == null) {
                throw new IllegalStateException("Failed to resolve word entity for text: " + text);
            }

            BookWord bookWord = new BookWord();
            bookWord.setBook(book);
            bookWord.setWord(word);
            bookWord.setFrequency(stats.frequency());
            for (int i = 0; i < stats.sentences().size(); i++) {
                Sentence sentence = new Sentence();
                sentence.setBookWord(bookWord);
                sentence.setText(stats.sentences().get(i));
                sentence.setOrderIndex(i);
                bookWord.getSentences().add(sentence);
            }
            bookWords.add(bookWord);
        }
        return bookWords.isEmpty() ? List.of() : bookWordRepository.saveAll(bookWords);
    }

    private static String truncateSentence(String s) {
        if (s == null) return "";
        return s.length() <= 2000 ? s : s.substring(0, 2000);
    }

    public List<Book> listBooks() {
        log.info("listBooks started");
        List<Book> result = bookRepository.findAll();
        log.info("listBooks ended: count={}", result.size());
        return result;
    }

    public Optional<Book> getBook(Long id) {
        log.info("getBook: id={}", id);
        return bookRepository.findById(id);
    }

    private static class WordStats {
        private int frequency;
        private final List<String> sentences = new ArrayList<>(MAX_SENTENCES_PER_BOOK_WORD);

        void incrementFrequency() {
            frequency++;
        }

        int frequency() {
            return frequency;
        }

        List<String> sentences() {
            return sentences;
        }
    }
}
