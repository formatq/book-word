package com.example.vocabulary.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "book")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, unique = true)
    private String fileName;

    @Column(nullable = false)
    private Instant importedAt;

    @PrePersist
    void setImportedAt() {
        if (importedAt == null) {
            importedAt = Instant.now();
        }
    }
}
