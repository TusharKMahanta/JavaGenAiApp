package com.mh.genai.support;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes knowledge-base fixture files at test time (no binary fixtures committed).
 */
public final class RagFixtures {

    public static final String X200_FACT = "The X200 warranty period is 30 months.";
    public static final String X300_FACT = "The X300 warranty period is 24 months.";

    private RagFixtures() {
    }

    /** Writes warranty.pdf, guide.md, notes.txt and returns.docx into {@code dir}. */
    public static void standardSet(Path dir) {
        pdf(dir, "warranty.pdf", "General terms and conditions apply to all products.", X200_FACT);
        markdown(dir, "guide.md", """
                Introduction to the product guide.

                # Setup
                Plug the device in and hold the power button for five seconds.

                # X300
                %s
                """.formatted(X300_FACT));
        text(dir, "notes.txt", "Support hours are 9am to 5pm IST.");
        docx(dir, "returns.docx", "Returns are accepted within 14 days.");
    }

    /** Writes a PDF with one page per text; a blank string produces a page without text. */
    public static Path pdf(Path dir, String name, String... pageTexts) {
        Path file = dir.resolve(name);
        try (PDDocument doc = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                if (text.isBlank()) {
                    continue;
                }
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            Files.createDirectories(file.getParent());
            doc.save(file.toFile());
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path docx(Path dir, String name, String text) {
        Path file = dir.resolve(name);
        try (XWPFDocument doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText(text);
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                doc.write(out);
            }
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path markdown(Path dir, String name, String content) {
        return write(dir, name, content.getBytes());
    }

    public static Path text(Path dir, String name, String content) {
        return write(dir, name, content.getBytes());
    }

    public static Path write(Path dir, String name, byte[] bytes) {
        Path file = dir.resolve(name);
        try {
            Files.createDirectories(file.getParent());
            return Files.write(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
