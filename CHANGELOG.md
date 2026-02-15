# Changelog

All notable changes to the Book Vocabulary Analyzer project.

## [Unreleased]

### Added

- **Project setup**
  - Maven `pom.xml`: Java 21, Spring Boot 3.4, Spring Web, Spring Data JPA, Hibernate, SQLite (xerial), hibernate-community-dialects, epublib-core 3.1 (psiegman repo).
  - `run.sh`: build (`mvn package -DskipTests`) and run (`java -jar target/vocabulary-1.0.0-SNAPSHOT.jar`).
  - `application.yml`: SQLite URL `./data/vocabulary.db`, Hibernate DDL update, SQLite dialect.

- **Infrastructure**
  - `DataSourceConfig`: custom SQLite `DataSource` and creation of `./data` directory.
  - `EpubTextExtractor`: EPUB parsing via epublib; single-read `extract(InputStream)` returning title and full plain text; HTML stripped to plain text.
  - `TextProcessor`: sentence split by `.!?`; word extraction regex `[A-Za-z]+`, lowercase, min length 2; `wordsInSentence()` for (word, sentence) pairs.

- **Domain**
  - `Book`: id, title, fileName (unique), importedAt.
  - `Word`: id, text (unique), known (default false).
  - `BookWord`: id, book, word, frequency; unique (book_id, word_id); one-to-many to Sentence.
  - `Sentence`: id, bookWord, text, orderIndex; max 2 per (book, word) enforced in service.

- **Persistence**
  - `BookRepository`, `WordRepository`, `BookWordRepository`: JPA repositories with `findByFileName`, `existsByFileName`, `findByTextIgnoreCase`, `findByBookIdAndWordId`, `findByBookId`, `findByWordId`, `findByWordIdWithBookAndSentences`.

- **Services**
  - `BookService`: `importBook(MultipartFile)` (409 when filename exists), `listBooks()`, `getBook(id)`.
  - `WordService`: `listWords(bookId, includeKnown, sort)`, `setKnown(id, known)`, `getWordDetails(id)`; DTOs `WordListItem`, `WordDetails` with `BookOccurrence`.

- **REST API**
  - `POST /books`: multipart file (EPUB); 201 with book body, 409 on duplicate filename, 400 on invalid input.
  - `GET /books`: list books (id, title, fileName, importedAt).
  - `GET /words`: optional `bookId`, `includeKnown` (default false), `sort` (frequency | alphabetical).
  - `PATCH /words/{id}/known`: body `{"known": true|false}`.
  - `GET /words/{id}`: word details with text, known, books (bookId, title, frequency, up to 2 example sentences).

- **Application**
  - `VocabularyApplication`: Spring Boot entry point.

### Technical notes

- No NLP, lemmatization, or stop-word filtering (per spec).
- Single user, no authentication.
- Data persists in `./data/vocabulary.db` across restarts.
