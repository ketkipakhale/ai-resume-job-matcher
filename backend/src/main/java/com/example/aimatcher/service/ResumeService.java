package com.example.aimatcher.service;

import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.ai.ResumeSkills;
import com.example.aimatcher.dto.response.ResumeUploadResponse;
import com.example.aimatcher.entity.Resume;
import com.example.aimatcher.exception.InvalidPdfException;
import com.example.aimatcher.exception.ResourceNotFoundException;
import com.example.aimatcher.parser.PdfTextExtractor;
import com.example.aimatcher.repository.ResumeRepository;
import com.example.aimatcher.util.SkillNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.List;

/**
 * Validates an uploaded resume, extracts its text, and stores it.
 * Constructor injection via Lombok's @RequiredArgsConstructor.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeService {

    private static final int MAX_FILE_NAME_LENGTH = 255;

    private final PdfTextExtractor pdfTextExtractor;
    private final ResumeRepository resumeRepository;
    private final LlmAnalysisService llmAnalysisService;

    @Transactional
    public ResumeUploadResponse uploadResume(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidPdfException("No file was uploaded, or the file is empty.");
        }

        String fileName = safeFileName(file.getOriginalFilename());
        if (!fileName.toLowerCase().endsWith(".pdf")) {
            throw new InvalidPdfException("Only PDF files are supported. Received: " + fileName);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            log.warn("Could not read the uploaded file stream: {}", e.getMessage());
            throw new InvalidPdfException("The uploaded file could not be read.", e);
        }

        String extractedText = pdfTextExtractor.extractText(bytes);

        Resume saved = resumeRepository.save(Resume.builder()
                .fileName(fileName)
                .extractedText(extractedText)
                .build());

        log.info("Stored resume id={} fileName={} textLength={}",
                saved.getId(), saved.getFileName(), extractedText.length());

        return new ResumeUploadResponse(saved.getId(), saved.getFileName(), saved.getExtractedText());
    }

    /**
     * Asks the LLM which technical skills the resume claims, then puts those skills into
     * canonical form so they can be compared with a job description.
     *
     * The two halves are deliberately separate: the LLM reads unstructured prose, which
     * is what it is good at, and plain Java decides what counts as the same skill, which
     * has to be deterministic. Matching never depends on the model's opinion.
     */
    public List<String> extractNormalisedSkills(Resume resume) {
        ResumeSkills extracted = llmAnalysisService.extractResumeSkills(resume.getExtractedText());
        List<String> normalised = SkillNormalizer.normalizeAll(extracted.skills());

        log.info("Resume id={} produced {} raw skills, {} after normalisation",
                resume.getId(), extracted.skills().size(), normalised.size());
        return normalised;
    }

    @Transactional(readOnly = true)
    public Resume getResumeOrThrow(Long id) {
        return resumeRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Resume", id));
    }

    /**
     * Browsers can send a full path as the filename. Keep only the last segment so a
     * value like "../../etc/passwd.pdf" can never be stored or echoed back verbatim.
     */
    private String safeFileName(String originalFileName) {
        if (originalFileName == null || originalFileName.isBlank()) {
            return "unnamed.pdf";
        }
        String name = Paths.get(originalFileName).getFileName().toString();
        return name.length() > MAX_FILE_NAME_LENGTH
                ? name.substring(0, MAX_FILE_NAME_LENGTH)
                : name;
    }
}
