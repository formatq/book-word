package com.example.vocabulary.repository;

import com.example.vocabulary.domain.Book;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BookRepository extends JpaRepository<Book, Long> {

    Optional<Book> findByFileName(String fileName);

    boolean existsByFileName(String fileName);
}
