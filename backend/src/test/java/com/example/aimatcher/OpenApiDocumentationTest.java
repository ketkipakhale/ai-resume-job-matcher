package com.example.aimatcher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that the OpenAPI document is actually generated and that every endpoint is
 * documented with the responses it can really return.
 *
 * Worth testing rather than eyeballing: it is easy for an endpoint to be added later
 * without its error responses, and the docs then quietly lie about the API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocumentationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("The OpenAPI document is generated with the project metadata")
    void documentIsGenerated() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.info.title")
                        .value("AI Resume & Job Description Matcher API"))
                .andExpect(jsonPath("$.info.description")
                        .value(org.hamcrest.Matchers.containsString("not an ATS score")))
                .andExpect(jsonPath("$.info.version").value("0.0.1"));
    }

    @ParameterizedTest(name = "{1} {0} is documented")
    @CsvSource({
            "/api/resume/upload,          post",
            "/api/job/analyze,            post",
            "/api/match,                  post",
            "/api/match/recommendations,  post",
            "/api/interview/questions,    post",
            "/api/match/{id},             get"
    })
    @DisplayName("Every endpoint in the spec appears in the documentation")
    void allEndpointsAreDocumented(String path, String method) throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + path + "']." + method).exists())
                .andExpect(jsonPath("$.paths['" + path + "']." + method + ".summary").isNotEmpty())
                .andExpect(jsonPath("$.paths['" + path + "']." + method + ".description").isNotEmpty());
    }

    @Test
    @DisplayName("The AI-backed endpoints document their 400, 404, 502, and 500 responses")
    void errorResponsesAreDocumented() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/match'].post.responses.200").exists())
                .andExpect(jsonPath("$.paths['/api/match'].post.responses.400").exists())
                .andExpect(jsonPath("$.paths['/api/match'].post.responses.404").exists())
                .andExpect(jsonPath("$.paths['/api/match'].post.responses.502").exists())
                .andExpect(jsonPath("$.paths['/api/match'].post.responses.500").exists())
                .andExpect(jsonPath("$.paths['/api/job/analyze'].post.responses.502").exists())
                .andExpect(jsonPath("$.paths['/api/interview/questions'].post.responses.502").exists())
                .andReturn().getResponse().getContentAsString();

        // The upload endpoint has its own distinct failure mode.
        assertThat(body).contains("\"413\"");
    }

    @Test
    @DisplayName("The error schema is published so clients can rely on the error shape")
    void errorSchemaIsPublished() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.ApiError").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.status").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.message").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.details").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.path").exists());
    }

    @Test
    @DisplayName("The response schemas describe the explainable score")
    void responseSchemasArePublished() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.MatchResponse").exists())
                .andExpect(jsonPath("$.components.schemas.MatchResponse.properties.finalScore").exists())
                .andExpect(jsonPath("$.components.schemas.MatchResponse.properties.matchingSkills").exists())
                .andExpect(jsonPath("$.components.schemas.ScoreBreakdown").exists())
                .andExpect(jsonPath("$.components.schemas.ScoreBreakdown.properties.formula").exists())
                .andExpect(jsonPath("$.components.schemas.ScoreBreakdown.properties.rawCosineSimilarity")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.RecommendationsResponse").exists())
                .andExpect(jsonPath("$.components.schemas.InterviewQuestionsResponse").exists());
    }

    @Test
    @DisplayName("The published documentation contains no credentials or configuration values")
    void documentationLeaksNoSecrets() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body)
                .doesNotContain("sk-")
                .doesNotContain("api-key")
                .doesNotContain("apiKey")
                .doesNotContain("spring.datasource")
                .doesNotContain("spring.ai")
                .doesNotContain("OPENAI")
                .doesNotContain("jdbc:");

        // "password" appears legitimately in the phrase "password protected", describing a
        // PDF we cannot read. What must never appear is a password field or value, so the
        // assertion targets those shapes rather than the bare word.
        assertThat(body)
                .doesNotContain("\"password\"")
                .doesNotContain("password=")
                .doesNotContain("datasource.password");
    }

    @Test
    @DisplayName("The formula example survives as a string rather than being parsed as a number")
    void formulaExampleIsAString() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.ScoreBreakdown.properties.formula.example")
                        .value(org.hamcrest.Matchers.containsString("x 0.50")));
    }

    @Test
    @DisplayName("Swagger UI is served locally")
    void swaggerUiIsAvailable() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
