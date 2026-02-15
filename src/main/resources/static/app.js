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
const statsCoverage = document.getElementById("stats-coverage");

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
                    <button type="button" class="secondary js-known-btn ${word.known ? "is-undo" : ""}" data-id="${word.id}">
                        ${word.known ? "Mark as unknown" : "Mark as known"}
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
        const rowWord = loadedWords.find(item => item.id === Number(wordId));
        const currentlyKnown = rowWord?.known === true;
        const targetKnown = !currentlyKnown;

        if (!targetKnown) {
            const marked = await patchWordKnown(wordId, false);
            if (!marked) {
                throw new Error("Failed to update word.");
            }
            applyUnknownLocally(wordId, button);
            removeSimilarPanelBySourceId(Number(wordId));
            await updateFooterStats();
            return;
        }

        const sourceRow = button.closest("tr");
        const sourceWordText = sourceRow?.querySelector("td strong")?.textContent?.trim() || "";
        const marked = await patchWordKnown(wordId, true);
        if (!marked) {
            throw new Error("Failed to update word.");
        }

        const similarWords = await fetchSimilarWords(wordId);
        const hasSimilarWords = similarWords.length > 0;
        applyKnownLocally(wordId, button, { preserveKnownRow: hasSimilarWords });

        if (hasSimilarWords && sourceRow?.isConnected) {
            renderSimilarWordsPanel(wordId, sourceWordText, similarWords, sourceRow);
        } else {
            removeSimilarPanelBySourceId(wordId);
        }
        await updateFooterStats();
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

function applyKnownLocally(wordId, button = null, options = {}) {
    const preserveKnownRow = options.preserveKnownRow === true;
    const id = Number(wordId);
    const word = loadedWords.find(item => item.id === id);
    const wasKnown = word?.known === true;
    if (word && !wasKnown) {
        word.known = true;
    }

    const row = button?.closest("tr") || wordsBody.querySelector(`tr[data-word-id="${id}"]`);
    if (!row) {
        if (!wasKnown && word) {
            bumpLearnedFooterCount();
        }
        return;
    }

    if (!includeKnownInput.checked && !preserveKnownRow) {
        removeDetailsRowIfPresent(row);
        removeSimilarPanelBySourceId(id);
        row.remove();
        loadedWords = loadedWords.filter(item => item.id !== id);
        renderedWordsCount = Math.max(0, renderedWordsCount - 1);
        refillViewportIfNeeded();
        updateScrollStatusText();
        if (renderedWordsCount === 0 && loadedWords.length === 0) {
            wordsBody.innerHTML = '<tr><td colspan="6" class="empty">No words for current filters.</td></tr>';
            wordsScrollStatus.textContent = "";
        }
        if (!wasKnown && word) {
            bumpLearnedFooterCount();
        }
        return;
    }

    const badge = row.querySelector(".badge");
    if (badge) {
        badge.classList.add("known");
        badge.textContent = "Known";
    }
    const knownButton = row.querySelector(".js-known-btn");
    if (knownButton) {
        knownButton.textContent = "Mark as unknown";
        knownButton.disabled = false;
        knownButton.classList.add("is-undo");
    }
    if (button) {
        button.textContent = "Mark as unknown";
        button.disabled = false;
        button.classList.add("is-undo");
    }
    if (!includeKnownInput.checked && preserveKnownRow) {
        row.classList.add("known-pending-row");
    } else {
        row.classList.remove("known-pending-row");
    }
    if (!wasKnown && word) {
        bumpLearnedFooterCount();
    }
}

function applyUnknownLocally(wordId, button = null) {
    const id = Number(wordId);
    const word = loadedWords.find(item => item.id === id);
    const wasKnown = word?.known === true;
    if (word) {
        word.known = false;
    }

    const row = button?.closest("tr") || wordsBody.querySelector(`tr[data-word-id="${id}"]`);
    if (!row) {
        if (wasKnown) {
            lowerLearnedFooterCount();
        }
        return;
    }

    const badge = row.querySelector(".badge");
    if (badge) {
        badge.classList.remove("known");
        badge.textContent = "New";
    }
    const knownButton = row.querySelector(".js-known-btn");
    if (knownButton) {
        knownButton.textContent = "Mark as known";
        knownButton.disabled = false;
        knownButton.classList.remove("is-undo");
    }
    if (button) {
        button.textContent = "Mark as known";
        button.disabled = false;
        button.classList.remove("is-undo");
    }
    row.classList.remove("known-pending-row");
    if (wasKnown) {
        lowerLearnedFooterCount();
    }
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
    const wordId = row?.dataset?.wordId;
    if (!wordId) {
        return;
    }
    const detailsRow = getDetailsRowForWord(wordId);
    if (detailsRow) {
        detailsRow.remove();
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
        const totalFrequency = words.reduce((sum, word) => sum + (word.totalFrequency || 0), 0);
        const knownFrequency = words
            .filter(word => word.known)
            .reduce((sum, word) => sum + (word.totalFrequency || 0), 0);
        const coverage = totalFrequency > 0 ? (knownFrequency / totalFrequency) * 100 : 0;
        statsCoverage.textContent = formatCoverage(coverage);
    } catch (_) {
        statsBooks.textContent = "-";
        statsWords.textContent = "-";
        statsLearned.textContent = "-";
        statsCoverage.textContent = "-";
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

function lowerLearnedFooterCount() {
    const current = Number(statsLearned.textContent);
    if (!Number.isNaN(current)) {
        statsLearned.textContent = String(Math.max(0, current - 1));
    } else {
        updateFooterStats();
    }
}

async function patchWordKnown(wordId, known) {
    const response = await fetch(`/words/${wordId}/known`, {
        method: "PATCH",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify({known})
    });
    if (!response.ok) {
        const payload = await readJsonSafely(response);
        throw new Error(payload?.error || `Failed to update word (${response.status})`);
    }
    return true;
}

async function fetchSimilarWords(sourceWordId) {
    const response = await fetch(`/words/${sourceWordId}/similar`);
    if (!response.ok) {
        return [];
    }
    const payload = await response.json();
    return Array.isArray(payload) ? payload : [];
}

function renderSimilarWordsPanel(sourceWordId, sourceWordText, similarWords, sourceRow) {
    removeSimilarPanelBySourceId(sourceWordId);

    const panelRow = document.createElement("tr");
    panelRow.className = "similar-row";
    panelRow.dataset.similarSourceId = String(sourceWordId);
    panelRow.innerHTML = `
        <td colspan="6">
            <div class="similar-box">
                <div class="similar-header">
                    <strong>Similar words for "${escapeHtml(sourceWordText)}"</strong>
                    <div class="row-actions">
                        <button type="button" class="secondary js-mark-all-similar" data-source-id="${sourceWordId}">Mark all as known</button>
                        <button type="button" class="secondary js-mark-all-similar-hide" data-source-id="${sourceWordId}">Mark all as known and Hide</button>
                        <button type="button" class="secondary js-close-similar" data-source-id="${sourceWordId}">Hide</button>
                    </div>
                </div>
                <div class="similar-help">Mark only the words you truly know.</div>
                <div class="similar-list">
                    ${similarWords.map(item => `
                        <div class="similar-item" data-word-id="${item.id}">
                            <span class="similar-word">${escapeHtml(item.text)}</span>
                            <span class="details-meta">frequency: ${item.totalFrequency}</span>
                            <button type="button" class="secondary js-mark-similar ${item.known ? "is-undo" : ""}" data-source-id="${sourceWordId}" data-id="${item.id}" data-known="${item.known ? "true" : "false"}">
                                ${item.known ? "Mark as unknown" : "Mark as known"}
                            </button>
                        </div>
                    `).join("")}
                </div>
            </div>
        </td>
    `;

    sourceRow.insertAdjacentElement("afterend", panelRow);
    bindSimilarPanelActions(panelRow);
}

function bindSimilarPanelActions(panelRow) {
    updateSimilarMarkAllButtonState(panelRow);

    panelRow.querySelector(".js-close-similar")?.addEventListener("click", (event) => {
        const sourceId = Number(event.currentTarget.dataset.sourceId);
        panelRow.remove();
        finalizeKnownSourceRow(sourceId);
    });

    panelRow.querySelector(".js-mark-all-similar")?.addEventListener("click", async (event) => {
        const markAllButton = event.currentTarget;
        const mode = markAllButton.dataset.mode || "to-known";
        const targetKnown = mode === "to-known";
        await applyBulkSimilar(panelRow, targetKnown, false);
    });

    panelRow.querySelector(".js-mark-all-similar-hide")?.addEventListener("click", async () => {
        await applyBulkSimilar(panelRow, true, true);
    });

    panelRow.querySelectorAll(".js-mark-similar").forEach(button => {
        button.addEventListener("click", async () => {
            await markSimilarWordFromPanel(button, true);
            updateSimilarMarkAllButtonState(panelRow);
        });
    });
}

async function markSimilarWordFromPanel(button, refreshStats) {
    const similarWordId = Number(button.dataset.id);
    const currentlyKnown = button.dataset.known === "true";
    const targetKnown = !currentlyKnown;
    button.disabled = true;
    try {
        const marked = await patchWordKnown(similarWordId, targetKnown);
        if (marked) {
            if (targetKnown) {
                applyKnownLocally(similarWordId);
                button.dataset.known = "true";
                button.textContent = "Mark as unknown";
                button.classList.add("is-undo");
            } else {
                applyUnknownLocally(similarWordId);
                button.dataset.known = "false";
                button.textContent = "Mark as known";
                button.classList.remove("is-undo");
            }
            button.disabled = false;
            if (refreshStats) {
                await updateFooterStats();
            }
        }
    } catch (error) {
        button.disabled = false;
        setUploadStatus(error.message || "Failed to update similar word.", true);
    }
}

async function applyBulkSimilar(panelRow, targetKnown, hideAfter) {
    const similarButtons = Array.from(panelRow.querySelectorAll(".js-mark-similar"))
            .filter(button => (button.dataset.known === "true") !== targetKnown);
    setBulkSimilarButtonsDisabled(panelRow, true);
    try {
        for (const button of similarButtons) {
            await markSimilarWordFromPanel(button, false);
        }
        await updateFooterStats();
        if (hideAfter) {
            const sourceId = Number(panelRow.dataset.similarSourceId);
            panelRow.remove();
            finalizeKnownSourceRow(sourceId);
            return;
        }
        updateSimilarMarkAllButtonState(panelRow);
    } finally {
        if (panelRow.isConnected) {
            setBulkSimilarButtonsDisabled(panelRow, false);
        }
    }
}

function setBulkSimilarButtonsDisabled(panelRow, disabled) {
    panelRow.querySelectorAll(".js-mark-all-similar, .js-mark-all-similar-hide")
            .forEach(button => {
                button.disabled = disabled;
            });
}

function formatCoverage(value) {
    const rounded = value.toFixed(1);
    return (rounded.endsWith(".0") ? rounded.slice(0, -2) : rounded) + "%";
}

function updateSimilarMarkAllButtonState(panelRow) {
    const markAllButton = panelRow.querySelector(".js-mark-all-similar");
    if (!markAllButton) {
        return;
    }
    const similarButtons = Array.from(panelRow.querySelectorAll(".js-mark-similar"));
    const hasUnknown = similarButtons.some(button => button.dataset.known !== "true");
    if (hasUnknown) {
        markAllButton.textContent = "Mark all as known";
        markAllButton.dataset.mode = "to-known";
        markAllButton.classList.remove("is-undo");
    } else {
        markAllButton.textContent = "Mark all as unknown";
        markAllButton.dataset.mode = "to-unknown";
        markAllButton.classList.add("is-undo");
    }
}

function removeSimilarPanelBySourceId(sourceWordId) {
    const row = wordsBody.querySelector(`tr.similar-row[data-similar-source-id="${sourceWordId}"]`);
    if (row) {
        row.remove();
    }
}

function finalizeKnownSourceRow(sourceWordId) {
    if (includeKnownInput.checked) {
        return;
    }
    const sourceRow = wordsBody.querySelector(`tr[data-word-id="${sourceWordId}"]`);
    if (!sourceRow) {
        return;
    }
    removeDetailsRowIfPresent(sourceRow);
    sourceRow.remove();
    loadedWords = loadedWords.filter(item => item.id !== Number(sourceWordId));
    renderedWordsCount = Math.max(0, renderedWordsCount - 1);
    refillViewportIfNeeded();
    updateScrollStatusText();
    if (renderedWordsCount === 0 && loadedWords.length === 0) {
        wordsBody.innerHTML = '<tr><td colspan="6" class="empty">No words for current filters.</td></tr>';
        wordsScrollStatus.textContent = "";
    }
}
