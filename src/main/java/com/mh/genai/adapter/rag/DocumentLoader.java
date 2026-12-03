package com.mh.genai.adapter.rag;

import com.mh.genai.adapter.rag.KnowledgeDocument.Format;
import com.mh.genai.adapter.rag.KnowledgeDocument.RejectionReason;
import dev.langchain4j.data.document.BlankDocumentException;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.unit.DataSize;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads every supported file under the documents folder into LangChain4j {@link Document}s with
 * {@code source}, {@code page} (PDF) or {@code section} (Markdown) metadata. Bad files are recorded as
 * rejected with a reason and never stop the rest from loading (FR-013).
 */
public class DocumentLoader {

    static final String SOURCE = "source";
    static final String PAGE = "page";
    static final String SECTION = "section";
    static final String SHA256 = "sha256";

    private static final Logger LOG = LoggerFactory.getLogger("ai.rag");
    private static final Pattern MD_HEADING = Pattern.compile("^#{1,6}\\s+(.+?)\\s*#*\\s*$", Pattern.MULTILINE);

    private final long maxFileSizeBytes;

    public DocumentLoader(DataSize maxFileSize) {
        this.maxFileSizeBytes = maxFileSize.toBytes();
    }

    public record LoadResult(List<Document> documents, List<KnowledgeDocument> records) {
    }

    public LoadResult load(Path root) {
        List<Document> documents = new ArrayList<>();
        List<KnowledgeDocument> records = new ArrayList<>();
        if (root == null || !Files.isDirectory(root)) {
            LOG.warn("kb.ingest documents folder not found: {}", root);
            return new LoadResult(documents, records);
        }
        Set<String> seenHashes = new HashSet<>();
        for (Path file : listFiles(root)) {
            String relative = root.relativize(file).toString().replace('\\', '/');
            records.add(loadFile(file, relative, seenHashes, documents));
        }
        return new LoadResult(documents, records);
    }

    private KnowledgeDocument loadFile(Path file, String relative, Set<String> seenHashes, List<Document> out) {
        Format format = formatOf(relative);
        long size = sizeOf(file);
        if (format == null) {
            return KnowledgeDocument.rejected(relative, null, size, null, RejectionReason.UNSUPPORTED_FORMAT);
        }
        if (size > maxFileSizeBytes) {
            return KnowledgeDocument.rejected(relative, format, size, null, RejectionReason.TOO_LARGE);
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            return KnowledgeDocument.rejected(relative, format, size, null, RejectionReason.UNREADABLE);
        }
        String sha = sha256(bytes);
        if (!seenHashes.add(sha)) {
            return KnowledgeDocument.rejected(relative, format, size, sha, RejectionReason.DUPLICATE);
        }
        List<Document> parsed;
        try {
            parsed = parse(format, bytes);
        } catch (BlankDocumentException e) {
            parsed = List.of();
        } catch (Exception e) {
            LOG.debug("kb.ingest parse failure {}: {}", relative, e.toString());
            return KnowledgeDocument.rejected(relative, format, size, sha, RejectionReason.UNREADABLE);
        }
        if (parsed.isEmpty()) {
            return KnowledgeDocument.rejected(relative, format, size, sha, RejectionReason.NO_TEXT);
        }
        for (Document d : parsed) {
            d.metadata().put(SOURCE, relative);
            d.metadata().put(SHA256, sha);
            out.add(d);
        }
        return KnowledgeDocument.loaded(relative, format, size, sha);
    }

    private static List<Document> parse(Format format, byte[] bytes) throws IOException {
        return switch (format) {
            case PDF -> parsePdf(bytes);
            case DOCX -> List.of(new ApacheTikaDocumentParser().parse(new ByteArrayInputStream(bytes)));
            case MARKDOWN -> parseMarkdown(new String(bytes, StandardCharsets.UTF_8));
            case TEXT -> textDocument(new String(bytes, StandardCharsets.UTF_8));
        };
    }

    /** One document per page so citations can name the page (research R4). */
    private static List<Document> parsePdf(byte[] bytes) throws IOException {
        List<Document> pages = new ArrayList<>();
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(pdf);
                if (text.isBlank()) {
                    continue;
                }
                Metadata metadata = new Metadata();
                metadata.put(PAGE, page);
                pages.add(Document.from(text, metadata));
            }
        }
        return pages;
    }

    private static List<Document> textDocument(String text) {
        return text.isBlank() ? List.of() : List.of(Document.from(text));
    }

    /** One document per heading section; text before the first heading has no section. */
    static List<Document> parseMarkdown(String text) {
        List<Document> sections = new ArrayList<>();
        Matcher m = MD_HEADING.matcher(text);
        int start = 0;
        String heading = null;
        while (m.find()) {
            addSection(sections, text.substring(start, m.start()), heading);
            heading = m.group(1).trim();
            start = m.end();
        }
        addSection(sections, text.substring(start), heading);
        return sections;
    }

    private static void addSection(List<Document> sections, String body, String heading) {
        if (body.isBlank()) {
            return;
        }
        Metadata metadata = new Metadata();
        if (heading != null) {
            metadata.put(SECTION, heading);
        }
        sections.add(Document.from(body.strip(), metadata));
    }

    static Format formatOf(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return Format.PDF;
        }
        if (lower.endsWith(".docx")) {
            return Format.DOCX;
        }
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
            return Format.MARKDOWN;
        }
        if (lower.endsWith(".txt")) {
            return Format.TEXT;
        }
        return null;
    }

    private static List<Path> listFiles(Path root) {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile)
                    .filter(p -> !p.getFileName().toString().startsWith("."))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return -1;
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
