package com.example.vocabulary.controller;

import com.example.vocabulary.domain.Book;
import com.example.vocabulary.service.BookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/books")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;

    @PostMapping
    public ResponseEntity<?> importBook(@RequestParam("file") MultipartFile file) {
        log.info("importBook started, filename={}", file.getOriginalFilename());
        if (file.isEmpty()) {
            log.warn("importBook ended: no file provided");
            return ResponseEntity.badRequest().body(Map.of("error", "No file provided"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".epub")) {
            log.warn("importBook ended: not an EPUB file, filename={}", filename);
            return ResponseEntity.badRequest().body(Map.of("error", "EPUB file required"));
        }
        try {
            Optional<Book> book = bookService.importBook(file);
            if (book.isEmpty()) {
                log.warn("importBook ended: conflict, filename already exists={}", filename);
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Book with same filename already exists"));
            }
            log.info("importBook ended: created book id={}, title={}", book.get().getId(), book.get().getTitle());
            return ResponseEntity.status(HttpStatus.CREATED).body(toBookResponse(book.get()));
        } catch (IOException e) {
            log.error("importBook ended: failed to read EPUB, filename={}", filename, e);
            return ResponseEntity.badRequest().body(Map.of("error", "Failed to read EPUB: " + e.getMessage()));
        }
    }

    @GetMapping
    public List<BookResponse> listBooks() {
        log.info("listBooks started");
        List<BookResponse> result = bookService.listBooks().stream()
                .map(this::toBookResponse)
                .toList();
        log.info("listBooks ended: count={}", result.size());
        return result;
    }

    private BookResponse toBookResponse(Book b) {
        return new BookResponse(b.getId(), b.getTitle(), b.getFileName(), b.getImportedAt().toString());
    }

    public record BookResponse(Long id, String title, String fileName, String importedAt) {}
}
