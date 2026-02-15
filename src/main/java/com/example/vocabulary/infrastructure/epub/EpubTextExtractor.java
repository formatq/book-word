package com.example.vocabulary.infrastructure.epub;

import lombok.extern.slf4j.Slf4j;
import nl.siegmann.epublib.domain.Book;
import nl.siegmann.epublib.epub.EpubReader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Component
public class EpubTextExtractor {

    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    public EpubExtractResult extract(InputStream epubInputStream) throws IOException {
        log.info("extract started: reading EPUB");
        EpubReader reader = new EpubReader();
        Book epub = reader.readEpub(epubInputStream);
        log.info("extract: EPUB parsed, reading metadata and contents");
        String title = epub.getTitle();
        String titleResult = (title != null && !title.isBlank()) ? title.trim() : "Unknown";
        List<String> chunks = new ArrayList<>();
        epub.getContents().forEach(resource -> {
            try {
                String html = new String(resource.getData());
                String text = htmlToPlainText(html);
                if (!text.isBlank()) {
                    chunks.add(text);
                }
            } catch (IOException e) {
                throw new RuntimeException("Failed to read resource: " + resource.getHref(), e);
            }
        });
        String fullText = String.join(" ", chunks);
        log.info("extract ended: title={}, contentChunks={}, plainTextLength={}", titleResult, chunks.size(), fullText.length());
        return new EpubExtractResult(titleResult, fullText);
    }

    private String htmlToPlainText(String html) {
        String withoutTags = HTML_TAG.matcher(html).replaceAll(" ");
        String decoded = decodeEntities(withoutTags);
        return WHITESPACE.matcher(decoded.trim()).replaceAll(" ").trim();
    }

    private String decodeEntities(String s) {
        return s
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
    }

    @lombok.Value
    public static class EpubExtractResult {
        String title;
        String plainText;
    }
}
