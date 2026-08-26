package com.example.aimatcher.service;

import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.ai.ResumeSkills;
import com.example.aimatcher.entity.Resume;
import com.example.aimatcher.exception.AiServiceException;
import com.example.aimatcher.exception.InvalidPdfException;
import com.example.aimatcher.exception.ResourceNotFoundException;
import com.example.aimatcher.parser.PdfTextExtractor;
import com.example.aimatcher.repository.ResumeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The AI collaborator is mocked here. What is under test is the wiring between the
 * model output and the deterministic normalisation that matching depends on.
 */
@ExtendWith(MockitoExtension.class)
class ResumeServiceTest {

    @Mock
    private PdfTextExtractor pdfTextExtractor;

    @Mock
    private ResumeRepository resumeRepository;

    @Mock
    private LlmAnalysisService llmAnalysisService;

    @InjectMocks
    private ResumeService resumeService;

    private Resume sampleResume() {
        return Resume.builder()
                .id(1L)
                .fileName("resume.pdf")
                .extractedText("Developed backend applications using Java and Spring Boot.")
                .build();
    }

    @Test
    @DisplayName("Model output is canonicalised before it is used for matching")
    void normalisesExtractedSkills() {
        when(llmAnalysisService.extractResumeSkills(anyString())).thenReturn(new ResumeSkills(
                List.of("java", "Java 17", "SpringBoot", "RESTful APIs", "REST", "my sql")));

        List<String> skills = resumeService.extractNormalisedSkills(sampleResume());

        assertThat(skills).containsExactly("Java", "Spring Boot", "REST API", "MySQL");
    }

    @Test
    @DisplayName("An unknown technology survives normalisation unchanged")
    void keepsUnknownSkills() {
        when(llmAnalysisService.extractResumeSkills(anyString()))
                .thenReturn(new ResumeSkills(List.of("Java", "Quarkus", "Apache Camel")));

        List<String> skills = resumeService.extractNormalisedSkills(sampleResume());

        assertThat(skills).containsExactly("Java", "Quarkus", "Apache Camel");
    }

    @Test
    @DisplayName("A resume with no detected skills yields an empty list, not an error")
    void handlesEmptySkillList() {
        when(llmAnalysisService.extractResumeSkills(anyString()))
                .thenReturn(new ResumeSkills(List.of()));

        assertThat(resumeService.extractNormalisedSkills(sampleResume())).isEmpty();
    }

    @Test
    @DisplayName("An AI failure propagates rather than being swallowed into an empty result")
    void aiFailurePropagates() {
        when(llmAnalysisService.extractResumeSkills(anyString()))
                .thenThrow(new AiServiceException("The AI service could not extract skills."));

        assertThatThrownBy(() -> resumeService.extractNormalisedSkills(sampleResume()))
                .isInstanceOf(AiServiceException.class);
    }

    @Test
    @DisplayName("A non-PDF upload is rejected before the parser or the database is touched")
    void rejectsNonPdfBeforeDoingWork() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", "hello".getBytes());

        assertThatThrownBy(() -> resumeService.uploadResume(file))
                .isInstanceOf(InvalidPdfException.class)
                .hasMessageContaining("Only PDF files");

        verify(pdfTextExtractor, never()).extractText(any());
        verify(resumeRepository, never()).save(any());
    }

    @Test
    @DisplayName("A directory path in the filename is stripped before storage")
    void sanitisesFileName() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "../../secret/resume.pdf", "application/pdf", "%PDF-1.4 fake".getBytes());

        when(pdfTextExtractor.extractText(any()))
                .thenReturn("Some resume text long enough to be accepted by the parser.");
        when(resumeRepository.save(any(Resume.class)))
                .thenAnswer(invocation -> {
                    Resume toSave = invocation.getArgument(0);
                    return Resume.builder()
                            .id(7L)
                            .fileName(toSave.getFileName())
                            .extractedText(toSave.getExtractedText())
                            .build();
                });

        var response = resumeService.uploadResume(file);

        assertThat(response.fileName()).isEqualTo("resume.pdf");
        assertThat(response.resumeId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("Looking up a missing resume raises ResourceNotFoundException")
    void missingResumeThrows() {
        when(resumeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resumeService.getResumeOrThrow(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }
}
