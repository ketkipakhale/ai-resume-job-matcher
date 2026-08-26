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

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The ChatModel is mocked, but the real ChatClient and the real structured-output
 * converter run. These tests therefore exercise the production binding path rather
 * than a stand-in for it, without ever calling a paid API.
 */
@ExtendWith(MockitoExtension.class)
class LlmAnalysisServiceTest {

    private static final String SAMPLE_JD =
            "We need a Java developer with Spring Boot and SQL experience for our platform team.";

    @Mock
    private ChatModel chatModel;

    private LlmAnalysisService service;

    @BeforeEach
    void setUp() {
        service = new SpringAiLlmAnalysisService(ChatClient.builder(chatModel));
    }

    private void modelReturns(String json) {
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        when(chatModel.call(any(Prompt.class))).thenReturn(response);
    }

    @Test
    @DisplayName("Binds the model JSON onto the JobAnalysis record")
    void bindsJobAnalysis() {
        modelReturns("""
                {
                  "requiredSkills": ["Java", "Spring Boot", "SQL"],
                  "preferredSkills": ["Docker", "AWS"],
                  "technologies": ["MySQL"],
                  "tools": ["Maven", "Git"],
                  "testingSkills": ["Selenium", "JUnit"],
                  "keywords": ["REST API", "Microservices", "Agile"]
                }
                """);

        JobAnalysis analysis = service.analyseJobDescription(SAMPLE_JD);

        assertThat(analysis.requiredSkills()).containsExactly("Java", "Spring Boot", "SQL");
        assertThat(analysis.preferredSkills()).containsExactly("Docker", "AWS");
        assertThat(analysis.testingSkills()).containsExactly("Selenium", "JUnit");
        assertThat(analysis.keywords()).containsExactly("REST API", "Microservices", "Agile");
    }

    @Test
    @DisplayName("Trims entries, drops blanks, and removes case-insensitive duplicates")
    void cleansModelOutput() {
        modelReturns("""
                {
                  "requiredSkills": ["  Java  ", "java", "JAVA", "", "   ", "Spring Boot"],
                  "preferredSkills": [],
                  "technologies": [],
                  "tools": [],
                  "testingSkills": [],
                  "keywords": ["REST API", "rest api"]
                }
                """);

        JobAnalysis analysis = service.analyseJobDescription(SAMPLE_JD);

        assertThat(analysis.requiredSkills()).containsExactly("Java", "Spring Boot");
        assertThat(analysis.keywords()).containsExactly("REST API");
    }

    @Test
    @DisplayName("Missing lists in the model response become empty lists, never null")
    void handlesMissingLists() {
        modelReturns("""
                {"requiredSkills": ["Java"]}
                """);

        JobAnalysis analysis = service.analyseJobDescription(SAMPLE_JD);

        assertThat(analysis.requiredSkills()).containsExactly("Java");
        assertThat(analysis.preferredSkills()).isEmpty();
        assertThat(analysis.technologies()).isEmpty();
        assertThat(analysis.tools()).isEmpty();
        assertThat(analysis.testingSkills()).isEmpty();
        assertThat(analysis.keywords()).isEmpty();
    }

    @Test
    @DisplayName("Extracts resume skills into the ResumeSkills record")
    void bindsResumeSkills() {
        modelReturns("""
                {"skills": ["Java", "Spring Boot", "MySQL", "REST API", "Selenium"]}
                """);

        ResumeSkills skills = service.extractResumeSkills(
                "Developed backend applications using Java and Spring Boot. Worked with MySQL.");

        assertThat(skills.skills())
                .containsExactly("Java", "Spring Boot", "MySQL", "REST API", "Selenium");
    }

    @Test
    @DisplayName("A malformed AI response surfaces as AiServiceException, not a raw parse error")
    void malformedResponseBecomesAiServiceException() {
        modelReturns("I am sorry, I cannot help with that request.");

        assertThatThrownBy(() -> service.analyseJobDescription(SAMPLE_JD))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("could not");
    }

    @Test
    @DisplayName("A provider outage surfaces as AiServiceException with no provider detail leaked")
    void providerFailureBecomesAiServiceException() {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new RuntimeException(
                        "401 Unauthorized: Incorrect API key provided sk-abc123secret"));

        assertThatThrownBy(() -> service.analyseJobDescription(SAMPLE_JD))
                .isInstanceOf(AiServiceException.class)
                .hasMessageNotContainingAny("sk-", "401", "Unauthorized");
    }

    @Test
    @DisplayName("Blank input is rejected before any AI call is made")
    void blankInputIsRejectedWithoutCallingTheModel() {
        assertThatThrownBy(() -> service.analyseJobDescription("   "))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("no text");

        Mockito.verify(chatModel, Mockito.never()).call(any(Prompt.class));
    }

    @Test
    @DisplayName("The prompt actually carries the source text and the system rules to the model")
    void promptContainsTheSourceText() {
        modelReturns("""
                {"requiredSkills": ["Java"], "preferredSkills": [], "technologies": [],
                 "tools": [], "testingSkills": [], "keywords": []}
                """);

        service.analyseJobDescription("We need a Senior Java Developer who knows Spring Boot well.");

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        Mockito.verify(chatModel).call(captor.capture());

        String promptText = captor.getValue().getContents();
        assertThat(promptText).contains("Senior Java Developer");
        assertThat(promptText).contains("technical recruiter");
    }

    @Test
    @DisplayName("Oversized input is truncated before being sent to the model")
    void longInputIsTruncated() {
        modelReturns("""
                {"requiredSkills": [], "preferredSkills": [], "technologies": [],
                 "tools": [], "testingSkills": [], "keywords": []}
                """);

        char[] filler = new char[20_000];
        Arrays.fill(filler, 'a');

        service.analyseJobDescription(new String(filler));

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        Mockito.verify(chatModel).call(captor.capture());

        assertThat(captor.getValue().getContents().length()).isLessThan(20_000);
    }
}
