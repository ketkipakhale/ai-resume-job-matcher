package com.example.aimatcher.controller;

import com.example.aimatcher.repository.ResumeRepository;
import com.example.aimatcher.support.TestPdfFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises POST /api/resume/upload end to end over real HTTP plumbing, against H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResumeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ResumeRepository resumeRepository;

    @Test
    @DisplayName("POST /api/resume/upload returns 201 with the extracted text and persists the resume")
    void uploadSucceeds() throws Exception {
        byte[] pdf = TestPdfFactory.pdfWithText(
                "Developed backend applications using Java and Spring Boot.",
                "Worked with MySQL and REST APIs.");

        MockMultipartFile file =
                new MockMultipartFile("file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, pdf);

        long before = resumeRepository.count();

        mockMvc.perform(multipart("/api/resume/upload").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resumeId").isNumber())
                .andExpect(jsonPath("$.fileName").value("resume.pdf"))
                .andExpect(jsonPath("$.extractedText").value(
                        org.hamcrest.Matchers.containsString("Spring Boot")));

        assertThat(resumeRepository.count()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("POST /api/resume/upload returns 400 for a non-PDF file")
    void uploadRejectsNonPdfExtension() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", MediaType.TEXT_PLAIN_VALUE,
                "just some text".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/resume/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("Only PDF files")))
                .andExpect(jsonPath("$.path").value("/api/resume/upload"));
    }

    @Test
    @DisplayName("POST /api/resume/upload returns 400 when a .pdf file is not really a PDF")
    void uploadRejectsFakePdf() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE,
                "I am not really a PDF".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/resume/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("not a valid PDF")));
    }

    @Test
    @DisplayName("POST /api/resume/upload returns 400 when the file part is missing entirely")
    void uploadRejectsMissingFilePart() throws Exception {
        mockMvc.perform(multipart("/api/resume/upload"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("Error responses never leak a stack trace or configuration values")
    void errorResponseIsClean() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE,
                "broken".getBytes(StandardCharsets.UTF_8));

        String body = mockMvc.perform(multipart("/api/resume/upload").file(file))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();

        assertThat(body)
                .doesNotContain("org.apache.pdfbox")
                .doesNotContain("java.lang")
                .doesNotContain("at com.example")
                .doesNotContain("api-key")
                .doesNotContain("sk-");
    }
}
