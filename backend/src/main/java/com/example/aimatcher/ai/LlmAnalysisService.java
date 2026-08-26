package com.example.aimatcher.ai;

/**
 * Everything the application asks a large language model to do.
 *
 * The rest of the application depends on this interface and never on a provider.
 * Swapping OpenAI for Gemini, or for a locally hosted model, means supplying a
 * different implementation - no controller, service, or scoring code changes.
 *
 * Two rules hold for every implementation:
 *   1. The model is asked to READ and to WRITE, never to SCORE. Scoring is done in
 *      Java so it stays deterministic and explainable.
 *   2. A failure, or a reply that cannot be understood, must raise
 *      {@link com.example.aimatcher.exception.AiServiceException} rather than return
 *      empty data. Silent emptiness would look like a working feature that found
 *      nothing, which is worse than an honest error.
 */
public interface LlmAnalysisService {

    /**
     * Extracts required skills, preferred skills, technologies, tools, testing skills,
     * and keywords from a job description. Only items present in the text are returned.
     */
    JobAnalysis analyseJobDescription(String jobDescription);

    /**
     * Extracts the technical skills a resume explicitly claims. Nothing is inferred.
     */
    ResumeSkills extractResumeSkills(String resumeText);

    /**
     * Writes 3 to 5 typed resume recommendations from an already-computed analysis.
     *
     * @param promptContext the facts Java worked out - which skills the resume evidences
     *                      and which the job wants that it does not
     */
    RecommendationSet generateRecommendations(String promptContext);

    /**
     * Generates interview questions for a job description: technical, scenario, and HR.
     */
    InterviewQuestionSet generateInterviewQuestions(String jobDescription);
}
