# Book Vocabulary Analyzer

Web application that imports EPUB files, extracts vocabulary, and lets you track words and mark them as known. Data is stored in a local SQLite database.

## Build and run

Use `run.sh` to build and run the application:

```bash
./run.sh
```

The script builds the project with Maven (`mvn package -DskipTests`) and starts the app. The API is available at `http://localhost:8080`.

## API

- **POST /books** — upload an EPUB file (multipart form, field `file`)
- **GET /books** — list imported books
- **GET /words** — list words (optional: `bookId`, `includeKnown`, `sort=frequency|alphabetical`)
- **PATCH /words/{id}/known** — set known flag (body: `{"known": true}`)
- **GET /words/{id}** — word details with example sentences per book

## Requirements

- **Java 21** (Lombok requires JDK 21 to compile; JDK 24+ may fail with a compiler error. Use `JAVA_HOME` pointing to JDK 21 if you have multiple versions.)
- Maven

Database file: `./data/vocabulary.db` (created automatically).
