package com.example.aimatcher.parser;

import com.example.aimatcher.exception.InvalidPdfException;
import com.example.aimatcher.support.TestPdfFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfTextExtractorTest {

    private final PdfTextExtractor extractor = new PdfTextExtractor();

    @Test
    @DisplayName("Extracts the exact text contained in a real PDF")
    void extractsTextFromValidPdf() throws Exception {
        byte[] pdf = TestPdfFactory.pdfWithText(
                "Developed backend applications using Java and Spring Boot.",
                "Worked with MySQL and REST APIs.",
                "Performed web automation using Selenium.");

        String text = extractor.extractText(pdf);

        assertThat(text)
                .contains("Java and Spring Boot")
                .contains("MySQL and REST APIs")
                .contains("Selenium");
    }

    @Test
    @DisplayName("Rejects an empty upload")
    void rejectsEmptyBytes() {
        assertThatThrownBy(() -> extractor.extractText(new byte[0]))
                .isInstanceOf(InvalidPdfException.class)
                .hasMessageContaining("empty");
    }

    @Test
    @DisplayName("Rejects null input")
    void rejectsNull() {
        assertThatThrownBy(() -> extractor.extractText(null))
                .isInstanceOf(InvalidPdfException.class);
    }

    @Test
    @DisplayName("Rejects a file that is not a PDF even if it is named like one")
    void rejectsNonPdfBytes() {
        byte[] notAPdf = "This is a plain text file pretending to be a PDF."
                .getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> extractor.extractText(notAPdf))
                .isInstanceOf(InvalidPdfException.class)
                .hasMessageContaining("not a valid PDF");
    }

    @Test
    @DisplayName("Rejects a corrupt PDF that has a valid header but broken structure")
    void rejectsCorruptPdf() throws Exception {
        byte[] valid = TestPdfFactory.pdfWithText("Some resume content that is long enough to parse.");
        // Keep the %PDF- header so it passes the signature check, then destroy the body.
        byte[] corrupt = new byte[40];
        System.arraycopy(valid, 0, corrupt, 0, 10);

        assertThatThrownBy(() -> extractor.extractText(corrupt))
                .isInstanceOf(InvalidPdfException.class);
    }

    @Test
    @DisplayName("Rejects a PDF with no extractable text, such as a scan")
    void rejectsPdfWithoutTextLayer() throws Exception {
        byte[] blank = TestPdfFactory.pdfWithNoText();

        assertThatThrownBy(() -> extractor.extractText(blank))
                .isInstanceOf(InvalidPdfException.class)
                .hasMessageContaining("No readable text");
    }

    @Test
    @DisplayName("Rejects a password protected PDF")
    void rejectsEncryptedPdf() throws Exception {
        byte[] encrypted = TestPdfFactory.passwordProtectedPdf();

        assertThatThrownBy(() -> extractor.extractText(encrypted))
                .isInstanceOf(InvalidPdfException.class);
    }

    @Test
    @DisplayName("Collapses layout whitespace without altering the words")
    void normalisesWhitespaceOnly() throws Exception {
        byte[] pdf = TestPdfFactory.pdfWithText(
                "Senior   Java    Developer",
                "",
                "",
                "",
                "Spring Boot and Hibernate experience across several projects.");

        String text = extractor.extractText(pdf);

        assertThat(text).doesNotContain("   ");
        assertThat(text).doesNotContain("\n\n\n");
        assertThat(text).contains("Senior Java Developer");
        assertThat(text).contains("Spring Boot and Hibernate");
    }
}
