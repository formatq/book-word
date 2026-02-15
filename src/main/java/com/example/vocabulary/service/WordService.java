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

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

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
                aggregate.isKnown(),
                aggregate.getKnownAt()
        );
    }

    @Transactional
    public Optional<Word> setKnown(Long wordId, boolean known) {
        log.info("setKnown started: wordId={}, known={}", wordId, known);
        Optional<Word> result = wordRepository.findById(wordId)
                .map(w -> {
                    boolean wasKnown = w.isKnown();
                    w.setKnown(known);
                    if (known) {
                        if (!wasKnown || w.getKnownAt() == null) {
                            w.setKnownAt(Instant.now());
                        }
                    } else {
                        w.setKnownAt(null);
                    }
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
                    return new WordDetails(word.getText(), word.isKnown(), word.getKnownAt(), books);
                });
        log.info("getWordDetails ended: wordId={}, found={}", wordId, result.isPresent());
        return result;
    }

    public Optional<List<WordListItem>> findSimilarWords(Long wordId, boolean includeKnown) {
        log.info("findSimilarWords started: wordId={}, includeKnown={}", wordId, includeKnown);
        Optional<List<WordListItem>> result = wordRepository.findById(wordId)
                .map(sourceWord -> {
                    Set<String> candidates = similarWordCandidates(sourceWord.getText());
                    List<Word> matchedWords = wordRepository.findAllByTextLowerIn(candidates).stream()
                            .filter(candidate -> !candidate.getId().equals(sourceWord.getId()))
                            .filter(candidate -> includeKnown || !candidate.isKnown())
                            .toList();
                    if (matchedWords.isEmpty()) {
                        return List.<WordListItem>of();
                    }

                    Set<Long> similarWordIds = matchedWords.stream().map(Word::getId).collect(java.util.stream.Collectors.toSet());
                    List<WordListItem> items = bookWordRepository.summarizeWordsByWordIds(similarWordIds).stream()
                            .sorted(Comparator.comparingLong(WordAggregateProjection::getTotalFrequency).reversed()
                                    .thenComparing(WordAggregateProjection::getWordText))
                            .map(this::toListItem)
                            .toList();
                    return items;
                });
        log.info("findSimilarWords ended: wordId={}, foundSourceWord={}, similarCount={}",
                wordId, result.isPresent(), result.map(List::size).orElse(0));
        return result;
    }

    private static Set<String> similarWordCandidates(String originalWord) {
        String lower = originalWord.toLowerCase(Locale.ROOT);
        String singular = singularize(lower);
        Set<String> variants = new HashSet<>();
        variants.add(lower);
        variants.add(singular);
        variants.add(pluralize(singular));
        variants.add(singular + "s");
        variants.add(singular + "es");
        if (singular.endsWith("y") && singular.length() > 1) {
            variants.add(singular.substring(0, singular.length() - 1) + "ies");
        }
        variants.addAll(tenseAndDerivationVariants(lower));
        variants.addAll(tenseAndDerivationVariants(singular));
        return variants;
    }

    private static Set<String> tenseAndDerivationVariants(String word) {
        Set<String> variants = new HashSet<>();
        if (word.length() < 3) {
            return variants;
        }

        String stem = word;
        if (stem.endsWith("ing") && stem.length() > 5) {
            stem = stem.substring(0, stem.length() - 3);
            variants.add(stem);
            variants.add(stem + "e");
        } else if (stem.endsWith("ed") && stem.length() > 4) {
            stem = stem.substring(0, stem.length() - 2);
            variants.add(stem);
            if (!stem.endsWith("e")) {
                variants.add(stem + "e");
            }
        }

        variants.add(stem + "ing");
        variants.add(stem + "ed");
        if (stem.endsWith("e") && stem.length() > 3) {
            String noE = stem.substring(0, stem.length() - 1);
            variants.add(noE + "ing");
            variants.add(noE + "ed");
        }
        return variants;
    }

    private static String singularize(String word) {
        if (word.endsWith("ies") && word.length() > 4) {
            return word.substring(0, word.length() - 3) + "y";
        }
        if (word.length() > 4 && word.matches(".*(ses|xes|zes|ches|shes|oes)$")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.endsWith("s") && word.length() > 3 && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    private static String pluralize(String singular) {
        if (singular.endsWith("y") && singular.length() > 1 && isConsonant(singular.charAt(singular.length() - 2))) {
            return singular.substring(0, singular.length() - 1) + "ies";
        }
        if (singular.endsWith("s") || singular.endsWith("x") || singular.endsWith("z")
                || singular.endsWith("ch") || singular.endsWith("sh") || singular.endsWith("o")) {
            return singular + "es";
        }
        return singular + "s";
    }

    private static boolean isConsonant(char c) {
        char lower = Character.toLowerCase(c);
        return lower >= 'a' && lower <= 'z' && "aeiou".indexOf(lower) < 0;
    }

    public record WordListItem(long id, String text, int totalFrequency, int booksCount, boolean known, Instant knownAt) {}

    public record WordDetails(String text, boolean known, Instant knownAt, List<WordDetails.BookOccurrence> books) {
        public record BookOccurrence(long bookId, String title, int frequency, List<String> exampleSentences) {}
    }
}
