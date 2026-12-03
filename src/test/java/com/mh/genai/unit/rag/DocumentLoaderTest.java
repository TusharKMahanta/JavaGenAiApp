package com.mh.genai.unit.rag;

import com.mh.genai.adapter.rag.DocumentLoader;
import com.mh.genai.adapter.rag.KnowledgeDocument;
import com.mh.genai.adapter.rag.KnowledgeDocument.RejectionReason;
import com.mh.genai.support.RagFixtures;
import dev.langchain4j.data.document.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentLoaderTest {

    @TempDir
    Path dir;

    private final DocumentLoader loader = new DocumentLoader(DataSize.ofMegabytes(20));

    private List<Document> docsFrom(DocumentLoader.LoadResult r, String source) {
        return r.documents().stream().filter(d -> source.equals(d.metadata().getString("source"))).toList();
    }

    private Map<String, KnowledgeDocument> recordsByPath(DocumentLoader.LoadResult r) {
        return r.records().stream().collect(Collectors.toMap(KnowledgeDocument::path, Function.identity()));
    }

    // ---- US1: formats and metadata ----

    @Test
    void pdf_producesOneDocumentPerPage_withPageMetadata() {
        RagFixtures.standardSet(dir);

        List<Document> pages = docsFrom(loader.load(dir), "warranty.pdf");

        assertThat(pages).hasSize(2);
        assertThat(pages.get(0).metadata().getInteger("page")).isEqualTo(1);
        assertThat(pages.get(1).metadata().getInteger("page")).isEqualTo(2);
        assertThat(pages.get(1).text()).contains("X200 warranty period is 30 months");
    }

    @Test
    void markdown_isSplitByHeading_withSectionMetadata() {
        RagFixtures.standardSet(dir);

        List<Document> sections = docsFrom(loader.load(dir), "guide.md");

        assertThat(sections).extracting(d -> d.metadata().getString("section"))
                .containsExactly(null, "Setup", "X300");
        assertThat(sections.get(2).text()).contains("X300 warranty period is 24 months");
    }

    @Test
    void textAndDocx_produceOneDocumentEach_withoutPage() {
        RagFixtures.standardSet(dir);
        var result = loader.load(dir);

        assertThat(docsFrom(result, "notes.txt")).singleElement()
                .satisfies(d -> assertThat(d.metadata().getInteger("page")).isNull());
        assertThat(docsFrom(result, "returns.docx")).singleElement()
                .satisfies(d -> assertThat(d.text()).contains("Returns are accepted within 14 days"));
        assertThat(result.records()).hasSize(4).allMatch(r -> r.status() == KnowledgeDocument.Status.LOADED);
    }

    @Test
    void subfolders_areScanned_andSourceIsRelativePath() {
        RagFixtures.text(dir, "sub/deeper/notes.txt", "Nested content.");

        var result = loader.load(dir);

        assertThat(result.documents()).singleElement()
                .satisfies(d -> assertThat(d.metadata().getString("source")).isEqualTo("sub/deeper/notes.txt"));
    }

    @Test
    void missingFolder_returnsEmptyResult() {
        var result = loader.load(dir.resolve("does-not-exist"));

        assertThat(result.documents()).isEmpty();
        assertThat(result.records()).isEmpty();
    }

    // ---- US4: rejection reasons (FR-012, FR-013) ----

    @Test
    void badFiles_areRejectedWithReason_andOthersStillLoad() {
        RagFixtures.standardSet(dir);
        RagFixtures.write(dir, "data.xlsx", new byte[]{1, 2, 3});
        RagFixtures.write(dir, "broken.pdf", "this is not a pdf".getBytes());
        RagFixtures.pdf(dir, "scanned.pdf", " ", " ");
        RagFixtures.text(dir, "blank.txt", "   \n\t  ");
        RagFixtures.text(dir, "notes-copy.txt", "Support hours are 9am to 5pm IST.");

        var records = recordsByPath(loader.load(dir));

        assertThat(records.get("data.xlsx").rejectionReason()).isEqualTo(RejectionReason.UNSUPPORTED_FORMAT);
        assertThat(records.get("broken.pdf").rejectionReason()).isEqualTo(RejectionReason.UNREADABLE);
        assertThat(records.get("scanned.pdf").rejectionReason()).isEqualTo(RejectionReason.NO_TEXT);
        assertThat(records.get("blank.txt").rejectionReason()).isEqualTo(RejectionReason.NO_TEXT);
        assertThat(records.values()).filteredOn(KnowledgeDocument::isLoaded)
                .extracting(KnowledgeDocument::path)
                .containsExactlyInAnyOrder("warranty.pdf", "guide.md", "returns.docx", "notes-copy.txt");
        assertThat(records.get("notes.txt").rejectionReason()).isEqualTo(RejectionReason.DUPLICATE);
    }

    @Test
    void oversizedFile_isRejectedAsTooLarge() {
        var small = new DocumentLoader(DataSize.ofKilobytes(1));
        RagFixtures.text(dir, "big.txt", "x".repeat(2048));
        RagFixtures.text(dir, "ok.txt", "small");

        var records = recordsByPath(small.load(dir));

        assertThat(records.get("big.txt").rejectionReason()).isEqualTo(RejectionReason.TOO_LARGE);
        assertThat(records.get("ok.txt").isLoaded()).isTrue();
    }

    @Test
    void duplicateContent_loadsExactlyOnce() {
        RagFixtures.text(dir, "a.txt", "Same content.");
        RagFixtures.text(dir, "b.txt", "Same content.");

        var result = loader.load(dir);

        assertThat(result.documents()).hasSize(1);
        assertThat(result.records()).filteredOn(r -> r.rejectionReason() == RejectionReason.DUPLICATE).hasSize(1);
    }
}
