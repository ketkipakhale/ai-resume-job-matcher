package com.example.aimatcher.ai;

import com.example.aimatcher.exception.AiServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Covers the two generative endpoints. As elsewhere, the ChatModel is mocked but the
 * real ChatClient and structured-output converter run.
 */
@ExtendWith(MockitoExtension.class)
class LlmGenerationTest {

    private static final String JOB =
            "We are hiring a Java Backend Developer with Spring Boot and SQL experience.";

    @Mock
    private ChatModel chatModel;

    private LlmAnalysisService service;

    @BeforeEach
    void setUp() {
        service = new SpringAiLlmAnalysisService(ChatClient.builder(chatModel));
    }

    private void modelReturns(String json) {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(json)))));
    }

    // ---------------------------------------------------------------- recommendations

    @Test
    @DisplayName("Binds typed recommendations from the model")
    void bindsRecommendations() {
        modelReturns("""
                {
                  "recommendations": [
                    {
                      "type": "HIGHLIGHT_EXISTING",
                      "recommendation": "Highlight your Spring Boot REST API experience.",
                      "rationale": "The job names REST API development as a core duty."
                    },
                    {
                      "type": "SKILL_TO_LEARN",
                      "recommendation": "Consider learning Docker.",
                      "rationale": "Docker is listed as a preferred skill."
                    }
                  ]
                }
                """);

        RecommendationSet result = service.generateRecommendations("some context");

        assertThat(result.recommendations()).hasSize(2);
        assertThat(result.recommendations().get(0).type()).isEqualTo("HIGHLIGHT_EXISTING");
        assertThat(result.recommendations().get(0).recommendation())
                .contains("Spring Boot REST API");
        assertThat(result.recommendations().get(1).type()).isEqualTo("SKILL_TO_LEARN");
    }

    @Test
    @DisplayName("Normalises loosely worded types onto the two canonical values")
    void normalisesRecommendationTypes() {
        modelReturns("""
                {
                  "recommendations": [
                    {"type": "highlight existing", "recommendation": "A", "rationale": "r"},
                    {"type": "Skill To Learn",     "recommendation": "B", "rationale": "r"},
                    {"type": "missing skill",      "recommendation": "C", "rationale": "r"},
                    {"type": "something odd",      "recommendation": "D", "rationale": "r"}
                  ]
                }
                """);

        RecommendationSet result = service.generateRecommendations("some context");

        assertThat(result.recommendations()).extracting(RecommendationSet.Item::type)
                .containsExactly("HIGHLIGHT_EXISTING", "SKILL_TO_LEARN",
                        "SKILL_TO_LEARN", "SKILL_TO_LEARN");
    }

    @Test
    @DisplayName("An unknown type defaults to SKILL_TO_LEARN, never to claiming an existing skill")
    void unknownTypeDefaultsToTheCautiousOption() {
        modelReturns("""
                {"recommendations": [
                    {"type": null, "recommendation": "Ambiguous advice.", "rationale": "r"}]}
                """);

        RecommendationSet result = service.generateRecommendations("some context");

        assertThat(result.recommendations().get(0).type()).isEqualTo("SKILL_TO_LEARN");
    }

    @Test
    @DisplayName("Blank recommendations are dropped")
    void dropsBlankRecommendations() {
        modelReturns("""
                {
                  "recommendations": [
                    {"type": "HIGHLIGHT_EXISTING", "recommendation": "  ", "rationale": "r"},
                    {"type": "SKILL_TO_LEARN", "recommendation": "Learn Docker.", "rationale": "r"}
                  ]
                }
                """);

        RecommendationSet result = service.generateRecommendations("some context");

        assertThat(result.recommendations()).hasSize(1);
        assertThat(result.recommendations().get(0).recommendation()).isEqualTo("Learn Docker.");
    }

    @Test
    @DisplayName("An empty recommendation list is treated as a failure, not returned as empty")
    void emptyRecommendationsIsAFailure() {
        modelReturns("{\"recommendations\": []}");

        assertThatThrownBy(() -> service.generateRecommendations("some context"))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("usable recommendations");
    }

    @Test
    @DisplayName("The honesty rules are actually sent to the model")
    void honestyRulesReachTheModel() {
        modelReturns("""
                {"recommendations": [
                    {"type": "SKILL_TO_LEARN", "recommendation": "Learn Docker.", "rationale": "r"}]}
                """);

        service.generateRecommendations("some context");

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        Mockito.verify(chatModel).call(captor.capture());

        String prompt = captor.getValue().getContents();
        assertThat(prompt).contains("NEVER advise the candidate to claim a skill");
        assertThat(prompt).contains("HIGHLIGHT_EXISTING");
        assertThat(prompt).contains("SKILL_TO_LEARN");
    }

    // ------------------------------------------------------------ interview questions

    @Test
    @DisplayName("Binds interview questions across the three categories")
    void bindsInterviewQuestions() {
        modelReturns("""
                {
                  "technical": [
                    {"question": "Explain dependency injection in Spring Boot.", "difficulty": "MEDIUM"},
                    {"question": "What is a database index?", "difficulty": "EASY"}
                  ],
                  "scenario": [
                    {"question": "How would you test a REST API returning HTTP 500?", "difficulty": "HARD"}
                  ],
                  "hr": [
                    {"question": "Why are you interested in this role?", "difficulty": "EASY"}
                  ]
                }
                """);

        InterviewQuestionSet result = service.generateInterviewQuestions(JOB);

        assertThat(result.technical()).hasSize(2);
        assertThat(result.scenario()).hasSize(1);
        assertThat(result.hr()).hasSize(1);
        assertThat(result.technical().get(0).question()).contains("dependency injection");
        assertThat(result.scenario().get(0).difficulty()).isEqualTo("HARD");
    }

    @Test
    @DisplayName("Normalises difficulty wording onto EASY, MEDIUM, or HARD")
    void normalisesDifficulty() {
        modelReturns("""
                {
                  "technical": [
                    {"question": "Q1", "difficulty": "easy"},
                    {"question": "Q2", "difficulty": "Intermediate"},
                    {"question": "Q3", "difficulty": "advanced"},
                    {"question": "Q4", "difficulty": "impossible"},
                    {"question": "Q5", "difficulty": null}
                  ],
                  "scenario": [],
                  "hr": []
                }
                """);

        InterviewQuestionSet result = service.generateInterviewQuestions(JOB);

        assertThat(result.technical()).extracting(InterviewQuestionSet.Item::difficulty)
                .containsExactly("EASY", "MEDIUM", "HARD", "MEDIUM", "MEDIUM");
    }

    @Test
    @DisplayName("Missing categories become empty lists rather than null")
    void handlesMissingCategories() {
        modelReturns("""
                {"technical": [{"question": "Q1", "difficulty": "EASY"}]}
                """);

        InterviewQuestionSet result = service.generateInterviewQuestions(JOB);

        assertThat(result.technical()).hasSize(1);
        assertThat(result.scenario()).isEmpty();
        assertThat(result.hr()).isEmpty();
    }

    @Test
    @DisplayName("A response with no questions at all is treated as a failure")
    void noQuestionsIsAFailure() {
        modelReturns("{\"technical\": [], \"scenario\": [], \"hr\": []}");

        assertThatThrownBy(() -> service.generateInterviewQuestions(JOB))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("usable interview questions");
    }

    @Test
    @DisplayName("Short counts are reported as they are, never padded with invented questions")
    void doesNotPadShortCounts() {
        modelReturns("""
                {
                  "technical": [{"question": "Only one technical question.", "difficulty": "EASY"}],
                  "scenario": [],
                  "hr": []
                }
                """);

        InterviewQuestionSet result = service.generateInterviewQuestions(JOB);

        assertThat(result.technical()).hasSize(1);
        assertThat(result.scenario()).isEmpty();
        assertThat(result.hr()).isEmpty();
    }

    @Test
    @DisplayName("The requested category counts are stated in the prompt")
    void promptRequestsTheRightCounts() {
        modelReturns("""
                {"technical": [{"question": "Q", "difficulty": "EASY"}], "scenario": [], "hr": []}
                """);

        service.generateInterviewQuestions(JOB);

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        Mockito.verify(chatModel).call(captor.capture());

        String prompt = captor.getValue().getContents();
        assertThat(prompt).contains("5 technical questions");
        assertThat(prompt).contains("3 scenario questions");
        assertThat(prompt).contains("2 HR questions");
        assertThat(prompt).contains("Java Backend Developer");
    }

    @Test
    @DisplayName("A provider failure leaks no key detail")
    void providerFailureIsWrapped() {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new RuntimeException("401 Unauthorized key sk-secret-value"));

        assertThatThrownBy(() -> service.generateInterviewQuestions(JOB))
                .isInstanceOf(AiServiceException.class)
                .hasMessageNotContainingAny("sk-", "401", "Unauthorized");
    }
}
