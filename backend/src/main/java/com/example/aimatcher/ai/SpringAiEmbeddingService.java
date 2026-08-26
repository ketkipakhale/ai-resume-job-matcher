package com.example.aimatcher.ai;

import com.example.aimatcher.exception.AiServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Turns text into an embedding: a numeric vector whose direction encodes meaning.
 *
 * This is the second, quite different, use of AI in the project. The LLM reads text and
 * writes structured facts; the embedding model instead maps a whole document into vector
 * space so that two texts can be compared by meaning rather than by shared words. That is
 * what lets "Developed backend services using Spring Boot" register as close to
 * "Experience developing Java Spring REST services" despite barely any wording overlap.
 *
 * This class only produces vectors. It never compares them - that arithmetic lives in
 * SimilarityService as plain, testable Java.
 */
@Slf4j
@Service
public class SpringAiEmbeddingService implements EmbeddingService {

    /**
     * Embedding models have a token limit, and a resume well past this length adds noise
     * rather than signal once averaged into a single vector.
     */
    private static final int MAX_INPUT_CHARS = 8_000;

    private final EmbeddingModel embeddingModel;

    public SpringAiEmbeddingService(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    /**
     * Embeds one piece of text.
     */
    @Override
    public float[] embed(String text) {
        String prepared = prepare(text);
        try {
            float[] vector = embeddingModel.embed(prepared);
            validate(vector);
            log.info("Generated an embedding with {} dimensions", vector.length);
            return vector;
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Embedding call failed", e);
            throw new AiServiceException(
                    "The AI service could not analyse the text for semantic similarity right now. "
                            + "Please try again.", e);
        }
    }

    /**
     * Embeds a resume and a job description in a single request.
     *
     * Both vectors must come from the same model to be comparable, and batching them costs
     * one round trip instead of two.
     *
     * @return a two element array: index 0 is the resume vector, index 1 the job vector
     */
    @Override
    public float[][] embedPair(String resumeText, String jobDescriptionText) {
        String preparedResume = prepare(resumeText);
        String preparedJob = prepare(jobDescriptionText);

        try {
            List<float[]> vectors = embeddingModel.embed(List.of(preparedResume, preparedJob));

            if (vectors == null || vectors.size() != 2) {
                throw new AiServiceException(
                        "The AI service returned an unexpected number of embeddings.");
            }
            float[] resumeVector = vectors.get(0);
            float[] jobVector = vectors.get(1);
            validate(resumeVector);
            validate(jobVector);

            if (resumeVector.length != jobVector.length) {
                throw new AiServiceException(
                        "The AI service returned embeddings of different sizes, which cannot be compared.");
            }

            log.info("Generated a resume and job embedding pair with {} dimensions each",
                    resumeVector.length);
            return new float[][]{resumeVector, jobVector};

        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Batch embedding call failed", e);
            throw new AiServiceException(
                    "The AI service could not analyse the text for semantic similarity right now. "
                            + "Please try again.", e);
        }
    }

    private void validate(float[] vector) {
        if (vector == null || vector.length == 0) {
            throw new AiServiceException("The AI service returned an empty embedding.");
        }
    }

    private String prepare(String text) {
        if (text == null || text.isBlank()) {
            throw new AiServiceException("There is no text to generate an embedding from.");
        }
        String trimmed = text.trim();
        if (trimmed.length() <= MAX_INPUT_CHARS) {
            return trimmed;
        }
        log.warn("Text of {} chars truncated to {} before embedding",
                trimmed.length(), MAX_INPUT_CHARS);
        return trimmed.substring(0, MAX_INPUT_CHARS);
    }
}
