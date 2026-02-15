# Changelog

All notable changes to this project are documented here.

## [Unreleased]

### Changed

- Updated runtime/build baseline:
  - Java 25
  - Spring Boot 3.5.10
- Updated Maven runtime/test JVM args:
  - `spring-boot-maven-plugin`: `--enable-native-access=ALL-UNNAMED`
  - `maven-surefire-plugin`: modern JDK/Mockito-compatible `argLine`

### Backend

- Refactored `WordService.listWords(...)` to use aggregated query data, avoiding per-word DB access.
- Added aggregate projection query in `BookWordRepository.summarizeWords(...)`.
- Added `knownAt` timestamp tracking for words:
  - persisted in `Word`
  - set when marking known
  - cleared when marking unknown
  - exposed in `/words` and `/words/{id}` response DTOs and `PATCH /words/{id}/known` response
- Refactored `BookService.importBook(...)` into a batch pipeline:
  - in-memory per-word aggregation
  - bulk lookup of existing words
  - bulk insert of missing words
  - bulk insert of `BookWord` + sentences
- Added `DISTINCT` to word-details fetch query to avoid duplicate rows on join-fetch.

### Frontend

- Added built-in UI at `/` (`index.html`, `app.js`, `styles.css`):
  - EPUB upload
  - books filter
  - sorting and known toggle
  - refresh action
- Added client-side infinite scroll rendering for words list.
- Added inline `Mark as known` update without full list reload.
- Added expandable per-word examples block (`GET /words/{id}`).
- Added similar-forms suggestion flow after marking known:
  - new API `GET /words/{id}/similar`
  - expandable row in UI with per-word actions for suggested forms
- Added fixed footer with live counters:
  - books
  - words
  - learned words

### Tests

- Added `WordServiceTest` for aggregate/sorting behavior.
- Added `BookServiceTest` for batch import behavior.
- Added `src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker`.

### Docs

- Updated `README.md` and `Technical Specification.md` to match current implementation.
