Technical Specification
Project: Book Vocabulary Analyzer (v1 — No NLP)

1. Purpose
Develop a web application that:
* Accepts EPUB files.
* Extracts plain text.
* Splits text into sentences.
* Extracts words using simple regex.
* Builds a global vocabulary across multiple books.
* Allows marking words as known.
* Stores data in a local SQLite database file.
* Displays up to two example sentences per word per book.
Single user. No authentication.
No NLP, no lemmatization.

2. Technology Stack
Backend:
* Java 21
* Spring Boot 3.5+
* Spring Web
* Spring Data JPA
* Hibernate
* SQLite (file-based)
EPUB parsing:
* epublib
Build:
* Maven
No NLP libraries.

3. Text Processing Rules (Simplified)
After extracting plain text:
1. Split into sentences using simple rule:
    * Split by ., !, ?
2. Extract words using regex:
    * [A-Za-z]+
3. Convert to lowercase.
4. Ignore:
    * words with length < 2
No:
* lemmatization
* stemming
* stop-word filtering
Example:"Running runs fast." →["running", "runs", "fast"]
They are treated as different words.

4. Functional Requirements
4.1 Import Book
Endpoint:POST /books
Input:
* Multipart file (EPUB only)
Processing:
1. Extract raw text.
2. Split into sentences.
3. For each sentence:
    * extract words using regex
4. For each word:
    * find or create Word (by exact lowercase match)
    * increase frequency in BookWord
    * if fewer than 2 sentences stored for (book, word):store sentence
If book with same filename already exists:
* return 409 Conflict

4.2 Global Word State
Word:
* id
* text (unique)
* known (boolean, default false)
Mark known:
PATCH /words/{id}/known
Body:{"known": true}
Default listing excludes known words.

4.3 List Books
GET /books
Response:
* id
* title
* fileName
* importedAt

4.4 List Words
GET /words
Query params:
* bookId (optional)
* includeKnown (default false)
* sort (frequency | alphabetical)
Behavior:
If bookId present:
* return words only from that book
If absent:
* return global word list
Sorting:
* frequency (descending)
* alphabetical (ascending)
Response fields:
* id
* text
* totalFrequency
* booksCount
* known

4.5 Word Details
GET /words/{id}
Response:
* text
* known
* books:
    * bookId
    * title
    * frequency
    * up to 2 example sentences

5. Domain Model
Book
* id
* title
* fileName (unique)
* importedAt
Word
* id
* text (unique)
* known
BookWord
* id
* book (ManyToOne)
* word (ManyToOne)
* frequency
Unique constraint:(book_id, word_id)
Sentence
* id
* book (ManyToOne)
* word (ManyToOne)
* text
* orderIndex
Constraint:Store max 2 per (book, word)

6. Database Configuration
SQLite file:./data/vocabulary.db
Spring config:
spring:datasource:url: jdbc:sqlite:./data/vocabulary.dbjpa:hibernate:ddl-auto: updateshow-sql: false

7. Architecture
Package structure:
com.example.vocabularycontrollerservicerepositorydomaininfrastructureepubtext
No business logic in controllers.
All parsing logic inside service layer.

8. Non-Functional Requirements
* Must handle at least 5 books of 1MB text each.
* Import may be synchronous in v1.
* Must prevent duplicate words (unique DB constraint).
* Data must persist after restart.

9. Excluded from v1
* Lemmatization
* Stop-word filtering
* Translation
* AI
* PDF support
* Chapters
* Statistics
* Authentication

10. Acceptance Criteria
* Upload EPUB.
* Words extracted and saved.
* Multiple books supported.
* Word can be marked known.
* Known words excluded by default.
* Word details show up to 2 sentences per book.
* Data remains after restart.
