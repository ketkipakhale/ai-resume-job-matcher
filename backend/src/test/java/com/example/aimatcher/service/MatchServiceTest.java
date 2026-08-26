package com.example.aimatcher.service;

import com.example.aimatcher.ai.EmbeddingService;
import com.example.aimatcher.ai.JobAnalysis;
import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.config.ScoringProperties;
import com.example.aimatcher.dto.request.MatchRequest;
import com.example.aimatcher.dto.response.MatchResponse;
import com.example.aimatcher.entity.JobDescription;
import com.example.aimatcher.entity.MatchResult;
import com.example.aimatcher.entity.Resume;
import com.example.aimatcher.exception.AiServiceException;
import com.example.aimatcher.exception.ResourceNotFoundException;
import com.example.aimatcher.repository.MatchResultRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Every AI collaborator is mocked, so the scores produced here come purely from the
 * deterministic Java logic. That is the point: given fixed AI output, the score must be
 * exactly reproducible and hand-checkable.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MatchServiceTest {

    private static final long RESUME_ID = 1L;
    private static final long JOB_ID = 1L;

    private static final String RESUME_TEXT = """
            Developed backend applications using Java and Spring Boot.
            Worked with MySQL and built REST APIs in an Agile team.
            Performed web automation using Selenium.
            """;

    @Mock private ResumeService resumeService;
    @Mock private JobDescriptionService jobDescriptionService;
    @Mock private LlmAnalysisService llmAnalysisService;
    @Mock private EmbeddingService embeddingService;
    @Mock private SkillMatchingService skillMatchingServiceMock;
    @Mock private MatchResultRepository matchResultRepository;

    private ScoringProperties scoringProperties;
    private MatchService matchService;

    @BeforeEach
    void setUp() {
        scoringProperties = new ScoringProperties(0.50, 0.30, 0.20, 0.60);

        matchService = new MatchService(
                resumeService,
                jobDescriptionService,
                llmAnalysisService,
                embeddingService,
                new SimilarityService(scoringProperties),
                new SkillMatchingService(),
                matchResultRepository,
                scoringProperties);

        Resume resume = Resume.builder()
                .id(RESUME_ID).fileName("resume.pdf").extractedText(RESUME_TEXT).build();
        JobDescription job = JobDescription.builder()
                .id(JOB_ID)
                .description("Java Spring Boot developer needed. SQL required. Docker is a plus.")
                .build();

        when(resumeService.getResumeOrThrow(RESUME_ID)).thenReturn(resume);
        when(jobDescriptionService.getJobDescriptionOrThrow(JOB_ID)).thenReturn(job);
        when(matchResultRepository.save(any(MatchResult.class)))
                .thenAnswer(invocation -> {
                    MatchResult toSave = invocation.getArgument(0);
                    toSave.setId(42L);
                    return toSave;
                });
    }

    /** Two identical unit vectors give cosine 1.0, hence a semantic score of exactly 100. */
    private void embeddingsAreIdentical() {
        float[] vector = {1f, 0f, 0f};
        when(embeddingService.embedPair(anyString(), anyString()))
                .thenReturn(new float[][]{vector, vector});
    }

    /** Cosine 0.80 with floor 0.60 rescales to exactly 50.0. */
    private void embeddingsGiveCosine080() {
        float[] a = {1f, 0f};
        float[] b = {0.8f, 0.6f};
        when(embeddingService.embedPair(anyString(), anyString()))
                .thenReturn(new float[][]{a, b});
    }

    private void jobRequires(List<String> required, List<String> preferred, List<String> keywords) {
        when(llmAnalysisService.analyseJobDescription(anyString())).thenReturn(new JobAnalysis(
                required, preferred, List.of(), List.of(), List.of(), keywords));
    }

    private void resumeHasSkills(List<String> skills) {
        when(resumeService.extractNormalisedSkills(any(Resume.class))).thenReturn(skills);
    }

    @Test
    @DisplayName("Applies the weighted formula exactly: 100 semantic, 100 skills, 100 keywords -> 100")
    void perfectMatchScores100() {
        embeddingsAreIdentical();
        jobRequires(List.of("Java", "Spring Boot"), List.of(), List.of("REST API"));
        resumeHasSkills(List.of("Java", "Spring Boot", "REST API"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        assertThat(response.semanticScore()).isEqualTo(100.0);
        assertThat(response.skillScore()).isEqualTo(100.0);
        assertThat(response.keywordScore()).isEqualTo(100.0);
        assertThat(response.finalScore()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Worked example: semantic 50, skills 50, keywords 0 -> 40.0")
    void weightedFormulaIsCorrect() {
        embeddingsGiveCosine080();                       // -> semantic 50.0
        jobRequires(List.of("Java", "Docker"),           // resume has Java only -> 50.0
                List.of(),
                List.of("Kubernetes"));                  // absent -> 0.0
        resumeHasSkills(List.of("Java"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        assertThat(response.semanticScore()).isCloseTo(50.0, within(0.01));
        assertThat(response.skillScore()).isCloseTo(50.0, within(0.01));
        assertThat(response.keywordScore()).isEqualTo(0.0);

        // 50 * 0.50 + 50 * 0.30 + 0 * 0.20 = 25 + 15 + 0 = 40
        assertThat(response.finalScore()).isCloseTo(40.0, within(0.01));
    }

    @Test
    @DisplayName("Separates matching skills, missing required, and missing preferred")
    void categorisesSkillsCorrectly() {
        embeddingsAreIdentical();
        jobRequires(
                List.of("Java", "Spring Boot", "SQL", "Kubernetes"),
                List.of("Docker", "AWS", "Selenium"),
                List.of("REST API", "Microservices"));
        resumeHasSkills(List.of("Java", "Spring Boot", "SQL", "Selenium", "MySQL"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        assertThat(response.matchingSkills())
                .containsExactly("Java", "Spring Boot", "SQL", "Selenium");
        assertThat(response.missingRequiredSkills()).containsExactly("Kubernetes");
        assertThat(response.missingPreferredSkills()).containsExactly("Docker", "AWS");

        // REST API is in the resume prose; Microservices is not.
        assertThat(response.matchingKeywords()).containsExactly("REST API");
        assertThat(response.missingKeywords()).containsExactly("Microservices");

        // Only required skills feed the skill score: 3 of 4.
        assertThat(response.skillScore()).isCloseTo(75.0, within(0.01));
    }

    @Test
    @DisplayName("Preferred skills do not inflate the skill score")
    void preferredSkillsDoNotAffectScore() {
        embeddingsAreIdentical();
        jobRequires(List.of("Java", "Kubernetes"), List.of("Docker", "AWS", "Terraform"),
                List.of());
        resumeHasSkills(List.of("Java"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        assertThat(response.skillScore()).isCloseTo(50.0, within(0.01));
        assertThat(response.missingPreferredSkills())
                .containsExactly("Docker", "AWS", "Terraform");
    }

    @Test
    @DisplayName("The breakdown shows the working, including raw cosine and counts")
    void breakdownExplainsTheScore() {
        embeddingsGiveCosine080();
        jobRequires(List.of("Java", "Docker"), List.of(), List.of("Agile", "Kubernetes"));
        resumeHasSkills(List.of("Java"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        assertThat(response.breakdown().rawCosineSimilarity()).isCloseTo(0.80, within(0.001));
        assertThat(response.breakdown().cosineFloor()).isEqualTo(0.60);
        assertThat(response.breakdown().requiredSkillsMatched()).isEqualTo(1);
        assertThat(response.breakdown().requiredSkillsTotal()).isEqualTo(2);
        assertThat(response.breakdown().keywordsTotal()).isEqualTo(2);
        assertThat(response.breakdown().semanticWeight()).isEqualTo(0.50);
        assertThat(response.breakdown().formula())
                .contains("x 0.50")
                .contains("x 0.30")
                .contains("x 0.20");
    }

    @Test
    @DisplayName("The four scores are persisted to the database")
    void persistsTheResult() {
        embeddingsGiveCosine080();
        jobRequires(List.of("Java", "Docker"), List.of(), List.of());
        resumeHasSkills(List.of("Java"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        ArgumentCaptor<MatchResult> captor = ArgumentCaptor.forClass(MatchResult.class);
        verify(matchResultRepository).save(captor.capture());
        MatchResult saved = captor.getValue();

        assertThat(saved.getResumeId()).isEqualTo(RESUME_ID);
        assertThat(saved.getJobDescriptionId()).isEqualTo(JOB_ID);
        assertThat(saved.getSemanticScore()).isEqualTo(response.semanticScore());
        assertThat(saved.getSkillScore()).isEqualTo(response.skillScore());
        assertThat(saved.getKeywordScore()).isEqualTo(response.keywordScore());
        assertThat(saved.getFinalScore()).isEqualTo(response.finalScore());
        assertThat(response.matchId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("The same inputs always produce the same score")
    void isDeterministic() {
        embeddingsGiveCosine080();
        jobRequires(List.of("Java", "Docker", "SQL"), List.of(), List.of("Agile"));
        resumeHasSkills(List.of("Java", "SQL"));

        double first = matchService.match(new MatchRequest(RESUME_ID, JOB_ID)).finalScore();
        double second = matchService.match(new MatchRequest(RESUME_ID, JOB_ID)).finalScore();

        assertThat(first).isEqualTo(second);
    }

    @Test
    @DisplayName("A completely unrelated resume scores 0 rather than a flattering number")
    void unrelatedResumeScoresZero() {
        float[] a = {1f, 0f};
        float[] b = {0f, 1f};                            // cosine 0 -> semantic 0
        when(embeddingService.embedPair(anyString(), anyString()))
                .thenReturn(new float[][]{a, b});
        jobRequires(List.of("Kubernetes", "Terraform"), List.of(), List.of("DevOps"));
        resumeHasSkills(List.of("Photoshop"));

        MatchResponse response = matchService.match(new MatchRequest(RESUME_ID, JOB_ID));

        assertThat(response.finalScore()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("A missing resume raises 404 before any AI call is made")
    void missingResumeThrowsBeforeCallingAi() {
        when(resumeService.getResumeOrThrow(99L))
                .thenThrow(ResourceNotFoundException.of("Resume", 99L));

        assertThatThrownBy(() -> matchService.match(new MatchRequest(99L, JOB_ID)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(llmAnalysisService, never()).analyseJobDescription(anyString());
        verify(embeddingService, never()).embedPair(anyString(), anyString());
        verify(matchResultRepository, never()).save(any());
    }

    @Test
    @DisplayName("An AI failure propagates and nothing is persisted")
    void aiFailureIsNotPersisted() {
        when(llmAnalysisService.analyseJobDescription(anyString()))
                .thenThrow(new AiServiceException("The AI service could not analyse the job description."));

        assertThatThrownBy(() -> matchService.match(new MatchRequest(RESUME_ID, JOB_ID)))
                .isInstanceOf(AiServiceException.class);

        verify(matchResultRepository, never()).save(any());
    }

    @Test
    @DisplayName("Retrieving a stored match returns the persisted scores")
    void getMatchReturnsStoredScores() {
        MatchResult stored = MatchResult.builder()
                .id(5L).resumeId(RESUME_ID).jobDescriptionId(JOB_ID)
                .semanticScore(84.0).skillScore(90.0).keywordScore(70.0).finalScore(82.0)
                .build();
        when(matchResultRepository.findById(5L)).thenReturn(java.util.Optional.of(stored));

        var summary = matchService.getMatch(5L);

        assertThat(summary.matchId()).isEqualTo(5L);
        assertThat(summary.finalScore()).isEqualTo(82.0);
        assertThat(summary.semanticScore()).isEqualTo(84.0);
    }

    @Test
    @DisplayName("Retrieving a match that does not exist raises 404")
    void getMatchThrowsWhenMissing() {
        when(matchResultRepository.findById(404L)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> matchService.getMatch(404L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("404");
    }

    @Test
    @DisplayName("Worked example from the brief: 84, 90, 70 -> 83.0")
    void reproducesSpecExample() {
        // The brief's worked example states 82, but the arithmetic it specifies gives 83:
        //   84 x 0.50 = 42
        //   90 x 0.30 = 27
        //   70 x 0.20 = 14
        //   total     = 83
        // The formula is implemented exactly as specified; only the brief's total was off.
        double semantic = 84.0;
        double skills = 90.0;
        double keywords = 70.0;

        double expected = semantic * scoringProperties.semanticWeight()
                + skills * scoringProperties.skillWeight()
                + keywords * scoringProperties.keywordWeight();

        assertThat(expected).isCloseTo(83.0, within(0.001));
    }
}
