package com.example.aimatcher.controller;

import com.example.aimatcher.ai.InterviewQuestionSet;
import com.example.aimatcher.ai.JobAnalysis;
import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.ai.RecommendationSet;
import com.example.aimatcher.ai.ResumeSkills;
import com.example.aimatcher.entity.JobDescription;
import com.example.aimatcher.entity.Resume;
import com.example.aimatcher.exception.AiServiceException;
import com.example.aimatcher.repository.JobDescriptionRepository;
import com.example.aimatcher.repository.ResumeRepository;
import org.junit.jupiter.api.BeforeEach;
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
 * Covers POST /api/match/recommendations and POST /api/interview/questions end to end.
 * The LLM is mocked so the suite never spends tokens.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GenerationEndpointsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private JobDescriptionRepository jobDescriptionRepository;

    @MockitoBean
    private LlmAnalysisService llmAnalysisService;

    private Long resumeId;
    private Long jobId;

    @BeforeEach
    void seedData() {
        resumeId = resumeRepository.save(Resume.builder()
                .fileName("resume.pdf")
                .extractedText("Developed backend applications using Java and Spring Boot. "
                        + "Worked with MySQL and built REST APIs.")
                .build()).getId();

        jobId = jobDescriptionRepository.save(JobDescription.builder()
                .description("We are hiring a Java Backend Developer. Strong Java and Spring Boot "
                        + "required. Docker is a plus. You will build REST APIs.")
                .build()).getId();
    }

    private String matchBody() {
        return "{\"resumeId\":" + resumeId + ",\"jobDescriptionId\":" + jobId + "}";
    }

    private void stubAnalysis() {
        when(llmAnalysisService.analyseJobDescription(anyString())).thenReturn(new JobAnalysis(
                List.of("Java", "Spring Boot"), List.of("Docker"),
                List.of(), List.of(), List.of(), List.of("REST API")));
        when(llmAnalysisService.extractResumeSkills(anyString()))
                .thenReturn(new ResumeSkills(List.of("Java", "Spring Boot", "MySQL")));
    }

    // ---------------------------------------------------------------- recommendations

    @Test
    @DisplayName("POST /api/match/recommendations returns typed recommendations")
    void recommendationsSucceed() throws Exception {
        stubAnalysis();
        when(llmAnalysisService.generateRecommendations(anyString()))
                .thenReturn(new RecommendationSet(List.of(
                        new RecommendationSet.Item("HIGHLIGHT_EXISTING",
                                "Highlight your Spring Boot REST API experience.",
                                "The job names REST API development as a core duty."),
                        new RecommendationSet.Item("SKILL_TO_LEARN",
                                "Consider learning Docker.",
                                "Docker is listed as a preferred skill."))));

        mockMvc.perform(post("/api/match/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumeId").value(resumeId))
                .andExpect(jsonPath("$.jobDescriptionId").value(jobId))
                .andExpect(jsonPath("$.recommendations.length()").value(2))
                .andExpect(jsonPath("$.recommendations[0].type").value("HIGHLIGHT_EXISTING"))
                .andExpect(jsonPath("$.recommendations[1].type").value("SKILL_TO_LEARN"))
                .andExpect(jsonPath("$.recommendations[1].rationale").isNotEmpty());
    }

    @Test
    @DisplayName("The recommendation prompt receives the skills the resume genuinely evidences")
    void recommendationPromptCarriesTheAnalysis() throws Exception {
        stubAnalysis();
        when(llmAnalysisService.generateRecommendations(anyString()))
                .thenReturn(new RecommendationSet(List.of(
                        new RecommendationSet.Item("SKILL_TO_LEARN", "Learn Docker.", "r"))));

        mockMvc.perform(post("/api/match/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchBody()))
                .andExpect(status().isOk());

        var captor = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(llmAnalysisService).generateRecommendations(captor.capture());

        String prompt = captor.getValue();
        assertThat(prompt).contains("SKILLS THE RESUME EVIDENCES");
        assertThat(prompt).contains("Java, Spring Boot");
        assertThat(prompt).contains("PREFERRED SKILLS MISSING FROM THE RESUME");
        assertThat(prompt).contains("Docker");
    }

    @Test
    @DisplayName("POST /api/match/recommendations returns 404 for an unknown resume")
    void recommendationsReturn404() throws Exception {
        mockMvc.perform(post("/api/match/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":99999,\"jobDescriptionId\":" + jobId + "}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /api/match/recommendations returns 400 when an id is missing")
    void recommendationsValidateInput() throws Exception {
        mockMvc.perform(post("/api/match/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":null,\"jobDescriptionId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value(
                        org.hamcrest.Matchers.containsString("resumeId")));
    }

    @Test
    @DisplayName("POST /api/match/recommendations returns 502 when the AI fails")
    void recommendationsReturn502() throws Exception {
        stubAnalysis();
        when(llmAnalysisService.generateRecommendations(anyString()))
                .thenThrow(new AiServiceException("The AI service could not generate recommendations."));

        mockMvc.perform(post("/api/match/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchBody()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
    }

    // ------------------------------------------------------------ interview questions

    @Test
    @DisplayName("POST /api/interview/questions returns the three question categories")
    void interviewQuestionsSucceed() throws Exception {
        when(llmAnalysisService.generateInterviewQuestions(anyString()))
                .thenReturn(new InterviewQuestionSet(
                        List.of(new InterviewQuestionSet.Item(
                                        "Explain dependency injection in Spring Boot.", "MEDIUM"),
                                new InterviewQuestionSet.Item("What is a database index?", "EASY")),
                        List.of(new InterviewQuestionSet.Item(
                                "How would you test a REST API that returns HTTP 500?", "HARD")),
                        List.of(new InterviewQuestionSet.Item(
                                "Why are you interested in this role?", "EASY"))));

        mockMvc.perform(post("/api/interview/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobDescriptionId\":" + jobId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobDescriptionId").value(jobId))
                .andExpect(jsonPath("$.technical.length()").value(2))
                .andExpect(jsonPath("$.technical[0].question").value(
                        org.hamcrest.Matchers.containsString("dependency injection")))
                .andExpect(jsonPath("$.technical[0].difficulty").value("MEDIUM"))
                .andExpect(jsonPath("$.scenario[0].difficulty").value("HARD"))
                .andExpect(jsonPath("$.hr[0].question").value(
                        org.hamcrest.Matchers.containsString("interested in this role")));
    }

    @Test
    @DisplayName("POST /api/interview/questions returns 404 for an unknown job description")
    void interviewQuestionsReturn404() throws Exception {
        mockMvc.perform(post("/api/interview/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobDescriptionId\":99999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /api/interview/questions returns 400 when the id is missing")
    void interviewQuestionsValidateInput() throws Exception {
        mockMvc.perform(post("/api/interview/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("POST /api/interview/questions returns 502 when the AI fails, leaking nothing")
    void interviewQuestionsReturn502() throws Exception {
        when(llmAnalysisService.generateInterviewQuestions(anyString()))
                .thenThrow(new AiServiceException("The AI service could not generate questions."));

        String body = mockMvc.perform(post("/api/interview/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobDescriptionId\":" + jobId + "}"))
                .andExpect(status().isBadGateway())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("sk-").doesNotContain("at com.example");
    }
}
