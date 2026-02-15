package com.example.vocabulary.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void listBooks_empty() throws Exception {
        mvc.perform(get("/books"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void importBook_rejectsNonEpub() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "test.txt", "text/plain", "hello".getBytes());
        mvc.perform(multipart("/books").file(file))
                .andExpect(status().isBadRequest());
    }

    @Test
    void importBook_rejectsEmptyFile() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "book.epub", "application/epub+zip", new byte[0]);
        mvc.perform(multipart("/books").file(file))
                .andExpect(status().isBadRequest());
    }
}

