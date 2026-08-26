package com.example.aimatcher.ai;

/**
 * Turns text into an embedding: a numeric vector whose direction encodes meaning.
 *
 * This is the second, quite different, use of AI in the project. The LLM reads text and
 * writes structured facts; the embedding model instead maps a whole document into vector
 * space so two texts can be compared by meaning rather than by shared words.
 *
 * Implementations only produce vectors. They never compare them - that arithmetic lives
 * in SimilarityService as plain, testable Java. As with {@link LlmAnalysisService}, the
 * rest of the application depends on this interface rather than on a provider.
 */
public interface EmbeddingService {

    /**
     * Embeds one piece of text.
     *
     * @throws com.example.aimatcher.exception.AiServiceException if the text is blank or
     *                                                            the provider fails
     */
    float[] embed(String text);

    /**
     * Embeds a resume and a job description together.
     *
     * Both vectors must come from the same model to be comparable, and implementations
     * should send them in one request where the provider allows it.
     *
     * @return a two element array: index 0 is the resume vector, index 1 the job vector
     */
    float[][] embedPair(String resumeText, String jobDescriptionText);
}
