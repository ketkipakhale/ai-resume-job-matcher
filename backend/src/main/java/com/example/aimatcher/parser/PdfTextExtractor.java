package com.example.aimatcher.parser;

import com.example.aimatcher.exception.InvalidPdfException;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Extracts plain text from a PDF using Apache PDFBox.
 *
 * This is pure Java work - no AI is involved. The text returned is exactly what the
 * PDF contains; nothing is summarised, corrected, or invented. If a PDF yields no
 * text (a scanned image, for example) that is reported as an error rather than
 * silently passed downstream, because every later AI step depends on real text.
 *
 * Takes raw bytes rather than a MultipartFile so it stays independent of the web
 * layer and is trivial to unit test.
 */
@Slf4j
@Component
public class PdfTextExtractor {

    /** A valid PDF always begins with this magic number. */
    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F', '-'};

    /** Below this, the "PDF" is almost certainly a scan with no text layer. */
    private static final int MIN_MEANINGFUL_CHARS = 30;

    public String extractText(byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new InvalidPdfException("The uploaded file is empty.");
        }
        if (!hasPdfSignature(pdfBytes)) {
            throw new InvalidPdfException(
                    "The uploaded file is not a valid PDF. Please upload a real PDF document.");
        }

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {

            if (document.isEncrypted()) {
                throw new InvalidPdfException(
                        "This PDF is password protected. Please upload an unprotected copy.");
            }
            if (document.getNumberOfPages() == 0) {
                throw new InvalidPdfException("This PDF contains no pages.");
            }

            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String rawText = stripper.getText(document);
            String text = normaliseWhitespace(rawText);

            if (text.length() < MIN_MEANINGFUL_CHARS) {
                throw new InvalidPdfException(
                        "No readable text could be extracted from this PDF. "
                                + "It may be a scanned image rather than a text document.");
            }

            log.info("Extracted {} characters from a {}-page PDF",
                    text.length(), document.getNumberOfPages());
            return text;

        } catch (InvalidPdfException e) {
            throw e;
        } catch (IOException e) {
            // Covers corrupt files and unsupported encryption. The cause is logged for us,
            // never returned to the client.
            log.warn("PDFBox failed to read the uploaded file: {}", e.getMessage());
            throw new InvalidPdfException(
                    "The PDF could not be read. It may be corrupt or in an unsupported format.", e);
        }
    }

    private boolean hasPdfSignature(byte[] bytes) {
        if (bytes.length < PDF_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (bytes[i] != PDF_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Tidies layout artefacts only: trailing spaces and runs of blank lines that PDF
     * column layouts produce. No words are added, removed, or reordered.
     */
    private String normaliseWhitespace(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("[ \t]+", " ")
                .replaceAll(" *\n", "\n")
                .replaceAll("\n{3,}", "\n\n")
                .trim();
    }
}
