package com.example.aimatcher.ai;

import com.example.aimatcher.exception.AiServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * The only class that talks to the LLM.
 *
 * Responsibilities are deliberately narrow: build a prompt, ask for a typed result,
 * and hand back clean data. It never scores anything and never decides whether a
 * candidate matches a job - that logic lives in plain Java so it stays explainable.
 *
 * Structured output is done with Spring AI's entity() binding, which appends JSON
 * schema instructions to the prompt and maps the reply onto a record. There is no
 * manual JSON string parsing in this project.
 */
@Slf4j
@Service
public class SpringAiLlmAnalysisService implements LlmAnalysisService {

    /** Guards against one oversized input blowing up cost and latency. */
    private static final int MAX_INPUT_CHARS = 12_000;

    private final ChatClient chatClient;

    public SpringAiLlmAnalysisService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * Extracts required skills, preferred skills, technologies, tools, testing skills,
     * and keywords from a job description.
     */
    @Override
    public JobAnalysis analyseJobDescription(String jobDescription) {
        String input = truncate(jobDescription);
        log.info("Sending job description to the LLM for analysis ({} chars)", input.length());

        JobAnalysis raw = call(
                PromptTemplates.JOB_ANALYSIS_SYSTEM,
                PromptTemplates.JOB_ANALYSIS_USER.replace("{jobDescription}", input),
                JobAnalysis.class,
                "analyse the job description");

        JobAnalysis cleaned = new JobAnalysis(
                clean(raw.requiredSkills()),
                clean(raw.preferredSkills()),
                clean(raw.technologies()),
                clean(raw.tools()),
                clean(raw.testingSkills()),
                clean(raw.keywords()));

        log.info("Job analysis complete: {} required, {} preferred, {} keywords",
                cleaned.requiredSkills().size(),
                cleaned.preferredSkills().size(),
                cleaned.keywords().size());
        return cleaned;
    }

    /**
     * Extracts the technical skills a resume explicitly claims.
     */
    @Override
    public ResumeSkills extractResumeSkills(String resumeText) {
        String input = truncate(resumeText);
        log.info("Sending resume to the LLM for skill extraction ({} chars)", input.length());

        ResumeSkills raw = call(
                PromptTemplates.RESUME_SKILLS_SYSTEM,
                PromptTemplates.RESUME_SKILLS_USER.replace("{resumeText}", input),
                ResumeSkills.class,
                "extract skills from the resume");

        ResumeSkills cleaned = new ResumeSkills(clean(raw.skills()));
        log.info("Resume skill extraction complete: {} skills", cleaned.skills().size());
        return cleaned;
    }

    /**
     * Asks for resume recommendations, given the match analysis Java has already done.
     *
     * The model is handed facts rather than asked to work them out: which skills the
     * resume evidences, and which the job wants that it does not. That keeps the advice
     * anchored to the deterministic analysis instead of the model's own impression, and
     * it is what makes the honest/dishonest distinction enforceable.
     */
    @Override
    public RecommendationSet generateRecommendations(String promptContext) {
        log.info("Requesting resume recommendations from the LLM");

        RecommendationSet raw = call(
                PromptTemplates.RECOMMENDATIONS_SYSTEM,
                promptContext,
                RecommendationSet.class,
                "generate resume recommendations");

        List<RecommendationSet.Item> items = new ArrayList<>();
        if (raw.recommendations() != null) {
            for (RecommendationSet.Item item : raw.recommendations()) {
                if (item == null || item.recommendation() == null || item.recommendation().isBlank()) {
                    continue;
                }
                items.add(new RecommendationSet.Item(
                        normaliseRecommendationType(item.type()),
                        item.recommendation().trim(),
                        item.rationale() == null ? "" : item.rationale().trim()));
            }
        }

        if (items.isEmpty()) {
            throw new AiServiceException(
                    "The AI service did not return any usable recommendations. Please try again.");
        }

        log.info("Received {} recommendations", items.size());
        return new RecommendationSet(List.copyOf(items));
    }

    /**
     * Generates interview questions for a job description.
     */
    @Override
    public InterviewQuestionSet generateInterviewQuestions(String jobDescription) {
        String input = truncate(jobDescription);
        log.info("Requesting interview questions from the LLM ({} chars)", input.length());

        InterviewQuestionSet raw = call(
                PromptTemplates.INTERVIEW_QUESTIONS_SYSTEM,
                PromptTemplates.INTERVIEW_QUESTIONS_USER.replace("{jobDescription}", input),
                InterviewQuestionSet.class,
                "generate interview questions");

        InterviewQuestionSet cleaned = new InterviewQuestionSet(
                cleanQuestions(raw.technical()),
                cleanQuestions(raw.scenario()),
                cleanQuestions(raw.hr()));

        if (cleaned.technical().isEmpty() && cleaned.scenario().isEmpty() && cleaned.hr().isEmpty()) {
            throw new AiServiceException(
                    "The AI service did not return any usable interview questions. Please try again.");
        }

        // The counts are requested in the prompt but not guaranteed. Report a shortfall
        // rather than padding the list with invented questions.
        log.info("Received interview questions: {} technical, {} scenario, {} HR",
                cleaned.technical().size(), cleaned.scenario().size(), cleaned.hr().size());
        return cleaned;
    }

    private List<InterviewQuestionSet.Item> cleanQuestions(List<InterviewQuestionSet.Item> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<InterviewQuestionSet.Item> result = new ArrayList<>();
        for (InterviewQuestionSet.Item item : items) {
            if (item == null || item.question() == null || item.question().isBlank()) {
                continue;
            }
            result.add(new InterviewQuestionSet.Item(
                    item.question().trim(),
                    normaliseDifficulty(item.difficulty())));
        }
        return List.copyOf(result);
    }

    /**
     * The model returns free text, so the value is normalised here rather than bound
     * straight onto an enum. Anything unrecognised becomes SKILL_TO_LEARN, the cautious
     * choice: it never claims the candidate already has a skill.
     */
    private String normaliseRecommendationType(String rawType) {
        if (rawType == null) {
            return "SKILL_TO_LEARN";
        }
        String cleaned = rawType.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        if (cleaned.contains("HIGHLIGHT") || cleaned.contains("EXISTING")) {
            return "HIGHLIGHT_EXISTING";
        }
        if (cleaned.contains("LEARN") || cleaned.contains("MISSING") || cleaned.contains("GAP")) {
            return "SKILL_TO_LEARN";
        }
        log.warn("Unrecognised recommendation type '{}', defaulting to SKILL_TO_LEARN", rawType);
        return "SKILL_TO_LEARN";
    }

    /** Anything unrecognised becomes MEDIUM, the neutral default. */
    private String normaliseDifficulty(String rawDifficulty) {
        if (rawDifficulty == null) {
            return "MEDIUM";
        }
        String cleaned = rawDifficulty.trim().toUpperCase(Locale.ROOT);
        return switch (cleaned) {
            case "EASY", "BEGINNER", "BASIC" -> "EASY";
            case "HARD", "DIFFICULT", "ADVANCED", "EXPERT" -> "HARD";
            case "MEDIUM", "MODERATE", "INTERMEDIATE" -> "MEDIUM";
            default -> {
                log.warn("Unrecognised difficulty '{}', defaulting to MEDIUM", rawDifficulty);
                yield "MEDIUM";
            }
        };
    }

    /**
     * Single place where AI failures are translated into a domain exception, so no
     * provider-specific error text ever escapes towards the client.
     */
    private <T> T call(String systemPrompt, String userPrompt, Class<T> type, String action) {
        try {
            T result = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userPrompt)
                    .call()
                    .entity(type);

            if (result == null) {
                throw new AiServiceException(
                        "The AI service returned an empty response when asked to " + action + ".");
            }
            return result;

        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            // Full detail goes to the server log only. The client sees a generic message.
            log.error("AI call failed while trying to {}", action, e);
            throw new AiServiceException(
                    "The AI service could not " + action + " right now. Please try again.", e);
        }
    }

    /**
     * Trims entries, drops blanks, and removes case-insensitive duplicates while keeping
     * the model's ordering. Deterministic tidying only - no item is renamed or added.
     */
    private List<String> clean(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (seen.add(trimmed.toLowerCase(Locale.ROOT))) {
                result.add(trimmed);
            }
        }
        return List.copyOf(result);
    }

    private String truncate(String text) {
        if (text == null || text.isBlank()) {
            throw new AiServiceException("There is no text to analyse.");
        }
        String trimmed = text.trim();
        if (trimmed.length() <= MAX_INPUT_CHARS) {
            return trimmed;
        }
        log.warn("Input of {} chars truncated to {} before the AI call",
                trimmed.length(), MAX_INPUT_CHARS);
        return trimmed.substring(0, MAX_INPUT_CHARS);
    }
}
