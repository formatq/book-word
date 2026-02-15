package com.example.vocabulary.domain;

import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "book_word", uniqueConstraints = @UniqueConstraint(columnNames = {"book_id", "word_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BookWord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "word_id", nullable = false)
    private Word word;

    @Column(nullable = false)
    private int frequency;

    @OneToMany(mappedBy = "bookWord", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex")
    private List<Sentence> sentences = new ArrayList<>();
}
