const uploadForm = document.getElementById("upload-form");
const fileInput = document.getElementById("epub-file");
const fileLabel = document.getElementById("file-label");
const uploadStatus = document.getElementById("upload-status");
const uploadButton = document.getElementById("upload-button");

const bookFilter = document.getElementById("book-filter");
const sortFilter = document.getElementById("sort-filter");
const includeKnownInput = document.getElementById("include-known");
const refreshButton = document.getElementById("refresh-button");
const wordsBody = document.getElementById("words-body");
const wordsSentinel = document.getElementById("words-sentinel");
const wordsScrollStatus = document.getElementById("words-scroll-status");
const statsBooks = document.getElementById("stats-books");
const statsWords = document.getElementById("stats-words");
const statsLearned = document.getElementById("stats-learned");

const WORDS_PAGE_SIZE = 50;
let loadedWords = [];
let renderedWordsCount = 0;
let wordsObserver;
const wordDetailsCache = new Map();

boot();

function boot() {
    fileInput.addEventListener("change", () => {
        fileLabel.textContent = fileInput.files?.[0]?.name || "Choose .epub file";
    });

    uploadForm.addEventListener("submit", onUploadSubmit);
    refreshButton.addEventListener("click", loadWords);
    bookFilter.addEventListener("change", loadWords);
    sortFilter.addEventListener("change", loadWords);
    includeKnownInput.addEventListener("change", loadWords);

    setupWordsObserver();
    loadBooksAndWords();
}

async function loadBooksAndWords() {
    await Promise.all([loadBooks(), loadWords(), updateFooterStats()]);
}

async function onUploadSubmit(event) {
    event.preventDefault();
    const file = fileInput.files?.[0];
    if (!file) {
        setUploadStatus("Please choose an EPUB file.", true);
        return;
    }

    setUploadStatus("Uploading and processing book...");
    uploadButton.disabled = true;

    const formData = new FormData();
    formData.append("file", file);

    try {
        const response = await fetch("/books", {
            method: "POST",
            body: formData
        });
        const payload = await readJsonSafely(response);

        if (!response.ok) {
            const error = payload?.error || `Upload failed (${response.status})`;
            throw new Error(error);
        }

        setUploadStatus(`Imported "${payload.title}" successfully.`);
        uploadForm.reset();
        fileLabel.textContent = "Choose .epub file";
        await loadBooksAndWords();
    } catch (error) {
        setUploadStatus(error.message || "Upload failed.", true);
    } finally {
        uploadButton.disabled = false;
    }
}

async function loadBooks() {
    const response = await fetch("/books");
    const books = await response.json();

    const current = bookFilter.value;
    const options = ['<option value="">All books</option>']
        .concat(books.map(book => `<option value="${book.id}">${escapeHtml(book.title)}</option>`));
    bookFilter.innerHTML = options.join("");

    if (current && books.some(b => String(b.id) === current)) {
        bookFilter.value = current;
    }
}

async function loadWords() {
    try {
        const params = new URLSearchParams();
        if (bookFilter.value) {
            params.set("bookId", bookFilter.value);
        }
        params.set("includeKnown", String(includeKnownInput.checked));
        params.set("sort", sortFilter.value);

        const response = await fetch(`/words?${params.toString()}`);
        if (!response.ok) {
            throw new Error(`Failed to load words (${response.status})`);
        }
        loadedWords = await response.json();
        renderedWordsCount = 0;
        renderNextWordsChunk(true);
    } catch (error) {
        loadedWords = [];
        renderedWordsCount = 0;
        wordsBody.innerHTML = `<tr><td colspan="6" class="empty">${escapeHtml(error.message || "Failed to load words.")}</td></tr>`;
        wordsScrollStatus.textContent = "";
    }
}

function renderNextWordsChunk(reset = false) {
    if (reset) {
        wordsBody.innerHTML = "";
    }

    if (!loadedWords.length) {
        wordsBody.innerHTML = '<tr><td colspan="6" class="empty">No words for current filters.</td></tr>';
        wordsScrollStatus.textContent = "";
        return;
    }

    const nextChunk = loadedWords.slice(renderedWordsCount, renderedWordsCount + WORDS_PAGE_SIZE);
    renderedWordsCount += nextChunk.length;

    wordsBody.insertAdjacentHTML("beforeend", nextChunk.map(word => `
        <tr data-word-id="${word.id}">
            <td><strong>${escapeHtml(word.text)}</strong></td>
            <td>${word.totalFrequency}</td>
            <td>${word.booksCount}</td>
            <td><span class="badge ${word.known ? "known" : ""}">${word.known ? "Known" : "New"}</span></td>
            <td>
                <div class="row-actions">
                    <button type="button" class="secondary js-known-btn" data-id="${word.id}" ${word.known ? "disabled" : ""}>
                        ${word.known ? "Already known" : "Mark as known"}
                    </button>
                </div>
            </td>
            <td>
                <button type="button" class="secondary js-examples-btn" data-id="${word.id}">
                    Examples
                </button>
            </td>
        </tr>
    `).join(""));

    wordsBody.querySelectorAll(".js-known-btn:not([data-bound='true'])").forEach(button => {
        button.dataset.bound = "true";
        button.addEventListener("click", () => markKnown(button.dataset.id, button));
    });
    wordsBody.querySelectorAll(".js-examples-btn:not([data-bound='true'])").forEach(button => {
        button.dataset.bound = "true";
        button.addEventListener("click", () => toggleExamples(button.dataset.id, button));
    });

    if (renderedWordsCount >= loadedWords.length) {
        wordsScrollStatus.textContent = `Showing all ${loadedWords.length} words.`;
    } else {
        wordsScrollStatus.textContent = `Showing ${renderedWordsCount} of ${loadedWords.length} words. Scroll down to load more.`;
    }
}

async function markKnown(wordId, button) {
    try {
        button.disabled = true;
        const response = await fetch(`/words/${wordId}/known`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ known: true })
        });
        if (!response.ok) {
            const payload = await readJsonSafely(response);
            throw new Error(payload?.error || `Failed to update word (${response.status})`);
        }
        applyKnownLocally(wordId, button);
    } catch (error) {
        button.disabled = false;
        setUploadStatus(error.message || "Failed to update word.", true);
    }
}

async function readJsonSafely(response) {
    try {
        return await response.json();
    } catch (_) {
        return null;
    }
}

function setUploadStatus(text, isError = false) {
    uploadStatus.textContent = text;
    uploadStatus.style.color = isError ? "#8f2f18" : "";
}

function escapeHtml(value) {
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll("\"", "&quot;")
        .replaceAll("'", "&#39;");
}

function applyKnownLocally(wordId, button) {
    const id = Number(wordId);
    const word = loadedWords.find(item => item.id === id);
    if (word) {
        word.known = true;
    }

    const row = button.closest("tr");
    if (!row) {
        return;
    }

    if (!includeKnownInput.checked) {
        removeDetailsRowIfPresent(row);
        row.remove();
        loadedWords = loadedWords.filter(item => item.id !== id);
        renderedWordsCount = Math.max(0, renderedWordsCount - 1);
        refillViewportIfNeeded();
        updateScrollStatusText();
        if (renderedWordsCount === 0 && loadedWords.length === 0) {
            wordsBody.innerHTML = '<tr><td colspan="6" class="empty">No words for current filters.</td></tr>';
            wordsScrollStatus.textContent = "";
        }
        bumpLearnedFooterCount();
        return;
    }

    const badge = row.querySelector(".badge");
    if (badge) {
        badge.classList.add("known");
        badge.textContent = "Known";
    }
    button.textContent = "Already known";
    button.disabled = true;
    bumpLearnedFooterCount();
}

function refillViewportIfNeeded() {
    if (renderedWordsCount >= loadedWords.length) {
        return;
    }
    const rows = wordsBody.querySelectorAll("tr[data-word-id]").length;
    if (rows < WORDS_PAGE_SIZE) {
        renderNextWordsChunk();
    }
}

function updateScrollStatusText() {
    if (!loadedWords.length) {
        wordsScrollStatus.textContent = "";
        return;
    }
    if (renderedWordsCount >= loadedWords.length) {
        wordsScrollStatus.textContent = `Showing all ${loadedWords.length} words.`;
    } else {
        wordsScrollStatus.textContent = `Showing ${renderedWordsCount} of ${loadedWords.length} words. Scroll down to load more.`;
    }
}

async function toggleExamples(wordId, button) {
    const row = button.closest("tr");
    if (!row) {
        return;
    }

    const existingDetailsRow = getDetailsRowForWord(wordId);
    if (existingDetailsRow) {
        existingDetailsRow.remove();
        button.textContent = "Examples";
        return;
    }

    button.disabled = true;
    button.textContent = "Loading...";

    const detailsRow = document.createElement("tr");
    detailsRow.className = "details-row";
    detailsRow.dataset.wordDetailsFor = String(wordId);
    detailsRow.innerHTML = `<td colspan="6"><div class="details-box">Loading examples...</div></td>`;
    row.insertAdjacentElement("afterend", detailsRow);

    try {
        const details = await loadWordDetails(wordId);
        detailsRow.querySelector(".details-box").innerHTML = buildExamplesHtml(details);
        button.textContent = "Hide examples";
    } catch (error) {
        detailsRow.querySelector(".details-box").innerHTML = `<span class="empty">${escapeHtml(error.message || "Failed to load examples.")}</span>`;
        button.textContent = "Examples";
        setUploadStatus(error.message || "Failed to load examples.", true);
    } finally {
        button.disabled = false;
    }
}

async function loadWordDetails(wordId) {
    const id = String(wordId);
    if (wordDetailsCache.has(id)) {
        return wordDetailsCache.get(id);
    }
    const response = await fetch(`/words/${id}`);
    if (!response.ok) {
        throw new Error(`Failed to load examples (${response.status})`);
    }
    const details = await response.json();
    wordDetailsCache.set(id, details);
    return details;
}

function buildExamplesHtml(details) {
    if (!details.books?.length) {
        return "No example sentences found.";
    }
    return details.books.map(book => `
        <div class="details-book">
            <span class="details-book-title">${escapeHtml(book.title)}</span>
            <span class="details-meta">frequency: ${book.frequency}</span>
            ${book.exampleSentences?.length
            ? `<ol class="details-sentences">${book.exampleSentences.map(sentence => `<li>${escapeHtml(sentence)}</li>`).join("")}</ol>`
            : `<div class="details-meta">No example sentences.</div>`}
        </div>
    `).join("");
}

function getDetailsRowForWord(wordId) {
    return wordsBody.querySelector(`tr.details-row[data-word-details-for="${wordId}"]`);
}

function removeDetailsRowIfPresent(row) {
    const next = row.nextElementSibling;
    if (next && next.classList.contains("details-row")) {
        next.remove();
    }
}

function setupWordsObserver() {
    wordsObserver = new IntersectionObserver(entries => {
        const entry = entries[0];
        if (!entry.isIntersecting) {
            return;
        }
        if (renderedWordsCount >= loadedWords.length) {
            return;
        }
        renderNextWordsChunk();
    }, {
        root: null,
        rootMargin: "180px 0px",
        threshold: 0
    });

    wordsObserver.observe(wordsSentinel);
}

async function updateFooterStats() {
    try {
        const [booksResponse, wordsResponse] = await Promise.all([
            fetch("/books"),
            fetch("/words?includeKnown=true&sort=alphabetical")
        ]);
        if (!booksResponse.ok || !wordsResponse.ok) {
            throw new Error("Failed to load footer stats");
        }
        const [books, words] = await Promise.all([booksResponse.json(), wordsResponse.json()]);
        statsBooks.textContent = String(books.length);
        statsWords.textContent = String(words.length);
        statsLearned.textContent = String(words.filter(word => word.known).length);
    } catch (_) {
        statsBooks.textContent = "-";
        statsWords.textContent = "-";
        statsLearned.textContent = "-";
    }
}

function bumpLearnedFooterCount() {
    const current = Number(statsLearned.textContent);
    if (!Number.isNaN(current)) {
        statsLearned.textContent = String(current + 1);
    } else {
        updateFooterStats();
    }
}
