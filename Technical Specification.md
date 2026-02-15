# Technical Specification

Project: **Book Vocabulary Analyzer** (v1, no NLP)

## 1. Purpose

Build a local web application that:

- accepts EPUB files
- extracts text, sentences, and words
- builds a global vocabulary across imported books
- tracks known/unknown words
- stores data in local SQLite
- shows up to 2 example sentences per word per book

Single-user mode. No authentication.
No lemmatization/stemming/stop-word filtering.

## 2. Technology Stack

Backend:

- Java 25
- Spring Boot 3.5.x
- Spring Web
- Spring Data JPA + Hibernate
- SQLite (`sqlite-jdbc`)
- epublib 3.1 (EPUB parser)

Build:

- Maven

Frontend:

- Spring Boot static resources (`src/main/resources/static`)
- Vanilla HTML/CSS/JS

## 3. Text Processing Rules

1. Split plain text into sentences by `.` / `!` / `?`
2. Extract words by regex `[A-Za-z]+`
3. Lowercase
4. Skip words shorter than 2 chars

No NLP normalization:

- `"running"` and `"runs"` are different words

## 4. Functional Requirements

### 4.1 Import Book

Endpoint: `POST /books`

Input:

- multipart form with field `file` (EPUB)

Behavior:

1. Parse EPUB to text
2. Split into sentences
3. Extract words for each sentence
4. Aggregate in memory per word:
   - total frequency in book
   - up to 2 sample sentences
5. Bulk resolve/create `Word`
6. Bulk save `BookWord` + `Sentence`

Constraints:

- duplicate filename -> `409 Conflict`
- non-EPUB/invalid upload -> `400 Bad Request`

### 4.2 Books List

Endpoint: `GET /books`

Response fields:

- `id`
- `title`
- `fileName`
- `importedAt`

### 4.3 Words List

Endpoint: `GET /words`

Query params:

- `bookId` (optional)
- `includeKnown` (default `false`)
- `sort` (`frequency` | `alphabetical`)

Response fields:

- `id`
- `text`
- `totalFrequency`
- `booksCount`
- `known`
- `knownAt` (timestamp, nullable)

Implementation note:

- uses aggregate DB query for performance (no per-word N+1 reads)

### 4.4 Mark Known

Endpoint: `PATCH /words/{id}/known`

Body:

```json
{"known": true}
```

Behavior:

- when set to `true`, `knownAt` is set to current timestamp if not already known
- when set to `false`, `knownAt` is cleared

### 4.5 Word Details

Endpoint: `GET /words/{id}`

Response fields:

- `text`
- `known`
- `knownAt` (timestamp, nullable)
- `books[]`:
  - `bookId`
  - `title`
  - `frequency`
  - `exampleSentences` (up to 2)

### 4.6 Similar Word Forms

Endpoint: `GET /words/{id}/similar`

Query params:

- `includeKnown` (default `false`)

Behavior:

- returns likely related forms (primarily singular/plural variants, e.g. `book` / `books`)
- intended for UX suggestions after marking a word as known
- UI shows these suggestions in an expandable row and allows user to mark each suggested word individually

## 5. Web UI Requirements

UI is served from `/` and must support:

- EPUB upload
- books filter
- sorting and known toggle
- words list with infinite scroll rendering
- inline `Mark as known` without full list reload
- per-word expandable examples block
- fixed footer stats:
  - total books
  - total words
  - learned words

## 6. Domain Model

`Book`

- `id`
- `title`
- `fileName` (unique)
- `importedAt`

`Word`

- `id`
- `text` (unique)
- `known`

`BookWord`

- `id`
- `book` (ManyToOne)
- `word` (ManyToOne)
- `frequency`

Constraint:

- unique (`book_id`, `word_id`)

`Sentence`

- `id`
- `bookWord` (ManyToOne)
- `text`
- `orderIndex`

Constraint:

- max 2 sentences per (`book`, `word`) enforced in service

## 7. Database Configuration

SQLite file:

- `./data/vocabulary.db`

Key Spring config:

- `spring.datasource.url=jdbc:sqlite:./data/vocabulary.db`
- `spring.jpa.hibernate.ddl-auto=update`
- `spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect`

## 8. Architecture

Package layout:

- `controller`
- `service`
- `repository`
- `domain`
- `infrastructure` (`epub`, `text`, datasource)

Rules:

- controllers contain no business logic
- parsing/aggregation logic is in services/infrastructure

## 9. Non-Functional Requirements

- Persist data across restarts
- Keep import synchronous in v1
- Avoid duplicate words via unique constraints + service logic
- Handle multiple books with reasonable performance for local usage

## 10. Exclusions (v1)

- NLP/lemmatization/stemming/stop-word filtering
- translation
- AI features
- PDF support
- authentication/multi-user
