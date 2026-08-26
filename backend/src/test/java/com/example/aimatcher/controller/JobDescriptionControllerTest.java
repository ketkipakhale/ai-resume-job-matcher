package com.example.aimatcher.controller;

import com.example.aimatcher.ai.JobAnalysis;
import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.exception.AiServiceException;
import com.example.aimatcher.repository.JobDescriptionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises POST /api/job/analyze end to end. The LLM is mocked so the suite never
 * depends on a live API key or spends tokens.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JobDescriptionControllerTest {

    private static final String VALID_JD = """
            We are hiring a Java Backend Developer. You must have strong Java and Spring Boot
            skills and solid SQL knowledge. Docker and AWS experience is a plus. Familiarity
            with Selenium and JUnit testing is desirable. You will build REST APIs in an Agile team.
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobDescriptionRepository jobDescriptionRepository;

    @MockitoBean
    private LlmAnalysisService llmAnalysisService;

    @Test
    @DisplayName("POST /api/job/analyze returns the structured analysis and persists the description")
    void analyzeSucceeds() throws Exception {
        when(llmAnalysisService.analyseJobDescription(anyString())).thenReturn(new JobAnalysis(
                List.of("Java", "Spring Boot", "SQL"),
                List.of("Docker", "AWS"),
                List.of("Java", "Spring Boot"),
                List.of("Maven"),
                List.of("Selenium", "JUnit"),
                List.of("REST API", "Agile")));

        long before = jobDescriptionRepository.count();

        mockMvc.perform(post("/api/job/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(VALID_JD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobDescriptionId").isNumber())
                .andExpect(jsonPath("$.requiredSkills[0]").value("Java"))
                .andExpect(jsonPath("$.requiredSkills.length()").value(3))
                .andExpect(jsonPath("$.preferredSkills[1]").value("AWS"))
                .andExpect(jsonPath("$.testingSkills[0]").value("Selenium"))
                .andExpect(jsonPath("$.keywords[1]").value("Agile"));

        assertThat(jobDescriptionRepository.count()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("POST /api/job/analyze returns 400 with field details when the description is too short")
    void analyzeRejectsShortDescription() throws Exception {
        mockMvc.perform(post("/api/job/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Java dev needed")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details[0]").value(
                        org.hamcrest.Matchers.containsString("description")))
                .andExpect(jsonPath("$.path").value("/api/job/analyze"));
    }

    @Test
    @DisplayName("POST /api/job/analyze returns 400 when the description is blank")
    void analyzeRejectsBlankDescription() throws Exception {
        mockMvc.perform(post("/api/job/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("POST /api/job/analyze returns 400 when the body is not valid JSON")
    void analyzeRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/job/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("valid JSON")));
    }

    @Test
    @DisplayName("POST /api/job/analyze returns 502 when the AI service fails, leaking no key detail")
    void analyzeReturnsBadGatewayOnAiFailure() throws Exception {
        when(llmAnalysisService.analyseJobDescription(anyString()))
                .thenThrow(new AiServiceException(
                        "The AI service could not analyse the job description right now. Please try again."));

        String responseBody = mockMvc.perform(post("/api/job/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(VALID_JD)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andReturn().getResponse().getContentAsString();

        assertThat(responseBody)
                .doesNotContain("sk-")
                .doesNotContain("api-key")
                .doesNotContain("at com.example");
    }

    /** Builds a JSON request body with the text safely escaped. */
    private String body(String description) {
        String escaped = description.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n");
        return "{\"description\":\"" + escaped + "\"}";
    }
}
