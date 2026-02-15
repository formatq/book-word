package com.example.vocabulary.service;

import com.example.vocabulary.domain.BookWord;
import com.example.vocabulary.domain.Word;
import com.example.vocabulary.repository.BookWordRepository;
import com.example.vocabulary.repository.BookWordRepository.WordAggregateProjection;
import com.example.vocabulary.repository.WordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WordService {

    private final WordRepository wordRepository;
    private final BookWordRepository bookWordRepository;

    public List<WordListItem> listWords(Long bookId, boolean includeKnown, String sort) {
        log.info("listWords started: bookId={}, includeKnown={}, sort={}", bookId, includeKnown, sort);
        List<WordAggregateProjection> aggregates = bookWordRepository.summarizeWords(bookId, includeKnown);
        Comparator<WordAggregateProjection> comparator = "alphabetical".equalsIgnoreCase(sort)
                ? Comparator.comparing(WordAggregateProjection::getWordText)
                : Comparator.comparingLong(WordAggregateProjection::getTotalFrequency).reversed()
                .thenComparing(WordAggregateProjection::getWordText);
        List<WordListItem> result = aggregates.stream()
                .sorted(comparator)
                .map(this::toListItem)
                .toList();
        log.info("listWords ended: count={}", result.size());
        return result;
    }

    private WordListItem toListItem(WordAggregateProjection aggregate) {
        return new WordListItem(
                aggregate.getWordId(),
                aggregate.getWordText(),
                Math.toIntExact(aggregate.getTotalFrequency()),
                Math.toIntExact(aggregate.getBooksCount()),
                aggregate.isKnown()
        );
    }

    @Transactional
    public Optional<Word> setKnown(Long wordId, boolean known) {
        log.info("setKnown started: wordId={}, known={}", wordId, known);
        Optional<Word> result = wordRepository.findById(wordId)
                .map(w -> {
                    w.setKnown(known);
                    return wordRepository.save(w);
                });
        log.info("setKnown ended: wordId={}, found={}", wordId, result.isPresent());
        return result;
    }

    public Optional<WordDetails> getWordDetails(Long wordId) {
        log.info("getWordDetails started: wordId={}", wordId);
        Optional<WordDetails> result = wordRepository.findById(wordId)
                .map(word -> {
                    List<BookWord> bookWords = bookWordRepository.findByWordIdWithBookAndSentences(wordId);
                    List<WordDetails.BookOccurrence> books = bookWords.stream()
                            .map(bw -> new WordDetails.BookOccurrence(
                                    bw.getBook().getId(),
                                    bw.getBook().getTitle(),
                                    bw.getFrequency(),
                                    bw.getSentences().stream()
                                            .limit(2)
                                            .map(s -> s.getText())
                                            .toList()
                            ))
                            .toList();
                    return new WordDetails(word.getText(), word.isKnown(), books);
                });
        log.info("getWordDetails ended: wordId={}, found={}", wordId, result.isPresent());
        return result;
    }

    public record WordListItem(long id, String text, int totalFrequency, int booksCount, boolean known) {}

    public record WordDetails(String text, boolean known, List<WordDetails.BookOccurrence> books) {
        public record BookOccurrence(long bookId, String title, int frequency, List<String> exampleSentences) {}
    }
}
