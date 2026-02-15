package com.example.vocabulary.controller;

import com.example.vocabulary.service.WordService;
import com.example.vocabulary.service.WordService.WordDetails;
import com.example.vocabulary.service.WordService.WordListItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/words")
@RequiredArgsConstructor
public class WordController {

    private final WordService wordService;

    @GetMapping
    public List<WordListItem> listWords(
            @RequestParam(required = false) Long bookId,
            @RequestParam(defaultValue = "false") boolean includeKnown,
            @RequestParam(defaultValue = "frequency") String sort) {
        log.info("listWords started: bookId={}, includeKnown={}, sort={}", bookId, includeKnown, sort);
        List<WordListItem> result = wordService.listWords(bookId, includeKnown, sort);
        log.info("listWords ended: count={}", result.size());
        return result;
    }

    @PatchMapping("/{id}/known")
    public ResponseEntity<?> setKnown(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        log.info("setKnown started: wordId={}, body={}", id, body);
        Boolean known = body.get("known");
        if (known == null) {
            log.warn("setKnown ended: known field missing");
            return ResponseEntity.badRequest().body(Map.of("error", "known field required"));
        }
        ResponseEntity<?> response = wordService.setKnown(id, known)
                .map(w -> {
                    Map<String, Object> responseBody = new LinkedHashMap<>();
                    responseBody.put("id", w.getId());
                    responseBody.put("known", w.isKnown());
                    responseBody.put("knownAt", w.getKnownAt());
                    return ResponseEntity.ok(responseBody);
                })
                .orElse(ResponseEntity.notFound().build());
        log.info("setKnown ended: wordId={}, found={}", id, response.getStatusCode().is2xxSuccessful());
        return response;
    }

    @GetMapping("/{id}")
    public ResponseEntity<WordDetails> getWordDetails(@PathVariable Long id) {
        log.info("getWordDetails started: wordId={}", id);
        ResponseEntity<WordDetails> response = wordService.getWordDetails(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
        log.info("getWordDetails ended: wordId={}, found={}", id, response.getStatusCode().is2xxSuccessful());
        return response;
    }

    @GetMapping("/{id}/similar")
    public ResponseEntity<List<WordListItem>> getSimilarWords(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean includeKnown) {
        log.info("getSimilarWords started: wordId={}, includeKnown={}", id, includeKnown);
        ResponseEntity<List<WordListItem>> response = wordService.findSimilarWords(id, includeKnown)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
        log.info("getSimilarWords ended: wordId={}, found={}", id, response.getStatusCode().is2xxSuccessful());
        return response;
    }
}
