# Book Vocabulary Analyzer

Spring Boot application for importing EPUB books, extracting vocabulary, and tracking known words.
Data is stored in a local SQLite file.

## Features

- Upload EPUB files
- Extract words from sentences using a simple regex-based parser
- Global word list across books
- Mark words as known (hidden by default in the list)
- Word examples per book (up to 2 sentences)
- Built-in web UI (`/`) with:
  - book filter and sorting
  - infinite scroll over word list
  - inline "mark as known" updates
  - expandable examples per word
  - footer stats (books, words, learned)

## Build and run

```bash
./run.sh
```

The script runs `mvn -q package -DskipTests` and starts:

```bash
java -jar target/vocabulary-1.0.0-SNAPSHOT.jar
```

Open:

- UI: `http://localhost:8080/`
- API: `http://localhost:8080`

## API

- `POST /books` — upload EPUB (multipart form field `file`)
- `GET /books` — list imported books
- `GET /words` — list words with optional params:
  - `bookId`
  - `includeKnown` (default `false`)
  - `sort=frequency|alphabetical`
- `PATCH /words/{id}/known` — set known flag (`{"known": true|false}`), response includes `knownAt`
- `GET /words/{id}` — word details with per-book examples
- `GET /words/{id}/similar` — similar word forms (e.g. singular/plural), optional `includeKnown` (default `false`)

## Requirements

- Java 25
- Maven

## Notes

- SQLite DB path: `./data/vocabulary.db` (created automatically)
- `spring-boot:run` includes JVM arg `--enable-native-access=ALL-UNNAMED` for SQLite on modern JDKs
- Tests are configured for JDK 25 + Mockito compatibility via surefire `argLine`
