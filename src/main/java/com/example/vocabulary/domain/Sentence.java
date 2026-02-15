package com.example.vocabulary.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "sentence")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Sentence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "book_word_id", nullable = false)
    private BookWord bookWord;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(nullable = false)
    private int orderIndex;
}
