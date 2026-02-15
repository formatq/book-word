package com.example.vocabulary.infrastructure.text;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Component
public class TextProcessor {

    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile("[.!?]");
    private static final Pattern WORD_PATTERN = Pattern.compile("[A-Za-z]+");
    private static final int MIN_WORD_LENGTH = 2;

    public List<String> splitIntoSentences(String plainText) {
        log.debug("splitIntoSentences started: plainTextLength={}", plainText != null ? plainText.length() : 0);
        if (plainText == null || plainText.isBlank()) {
            log.debug("splitIntoSentences ended: empty input, count=0");
            return List.of();
        }
        String trimmed = plainText.trim();
        String[] parts = SENTENCE_BOUNDARY.split(trimmed);
        List<String> sentences = new ArrayList<>();
        for (String part : parts) {
            String s = part.trim();
            if (!s.isEmpty()) {
                sentences.add(s);
            }
        }
        log.debug("splitIntoSentences ended: count={}", sentences.size());
        return sentences;
    }

    public List<String> extractWords(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Matcher m = WORD_PATTERN.matcher(text);
        List<String> words = new ArrayList<>();
        while (m.find()) {
            String w = m.group().toLowerCase();
            if (w.length() >= MIN_WORD_LENGTH) {
                words.add(w);
            }
        }
        return words;
    }

    public List<WordInSentence> wordsInSentence(String sentence) {
        List<String> words = extractWords(sentence);
        return words.stream()
                .map(w -> new WordInSentence(w, sentence))
                .collect(Collectors.toList());
    }

    @lombok.Value
    public static class WordInSentence {
        String word;
        String sentence;
    }
}
