package com.example.aimatcher.service;

import com.example.aimatcher.config.ScoringProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Compares two embeddings and turns the result into a percentage.
 *
 * Deliberately pure Java. Given the same two vectors this always returns the same
 * number, it can be unit tested against values worked out by hand, and there is no
 * point at which a model is asked how similar two things "feel". The AI produces the
 * vectors; the arithmetic that scores them is ordinary, inspectable code.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SimilarityService {

    private final ScoringProperties scoringProperties;

    /**
     * Cosine similarity: the cosine of the angle between two vectors.
     *
     *   cos(a, b) = (a . b) / (|a| * |b|)
     *
     * Magnitude is divided out, so only direction matters - which is what makes this the
     * right measure for text embeddings, where direction carries the meaning and length
     * mostly reflects document size.
     *
     * @return a value in [-1, 1]: 1 identical direction, 0 unrelated, -1 opposite
     * @throws IllegalArgumentException if the vectors are null, empty, or different sizes
     */
    public double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("Cannot compare a null vector.");
        }
        if (a.length == 0 || b.length == 0) {
            throw new IllegalArgumentException("Cannot compare an empty vector.");
        }
        if (a.length != b.length) {
            throw new IllegalArgumentException(
                    "Vectors must have the same number of dimensions but were "
                            + a.length + " and " + b.length + ".");
        }

        double dotProduct = 0.0;
        double magnitudeA = 0.0;
        double magnitudeB = 0.0;

        for (int i = 0; i < a.length; i++) {
            dotProduct += (double) a[i] * b[i];
            magnitudeA += (double) a[i] * a[i];
            magnitudeB += (double) b[i] * b[i];
        }

        // A zero vector has no direction, so similarity is undefined. Report 0 rather
        // than dividing by zero and producing NaN further down the scoring chain.
        if (magnitudeA == 0.0 || magnitudeB == 0.0) {
            return 0.0;
        }

        double similarity = dotProduct / (Math.sqrt(magnitudeA) * Math.sqrt(magnitudeB));

        // Floating point error can nudge the result a hair outside the valid range.
        return Math.max(-1.0, Math.min(1.0, similarity));
    }

    /**
     * Converts a cosine similarity into the 0-100 semantic score shown to the user.
     *
     * Raw cosine is not reported directly. Embeddings of any two pieces of English prose
     * sit in a narrow band, typically 0.6 to 0.9, so a completely unrelated resume would
     * still show around 70% and the number would tell the user nothing. Rescaling
     * [cosineFloor, 1.0] onto [0, 100] restores the spread.
     *
     * The transform is a single documented constant, app.scoring.cosine-floor, and is
     * applied identically to every comparison, so scores stay comparable with each other.
     */
    public double semanticScore(float[] resumeVector, float[] jobVector) {
        double cosine = cosineSimilarity(resumeVector, jobVector);
        double score = rescale(cosine);

        log.info("Cosine similarity {} rescaled to a semantic score of {}",
                String.format("%.4f", cosine), String.format("%.1f", score));
        return score;
    }

    /**
     * Exposed separately so the transform can be tested directly, and so the raw cosine
     * can be logged alongside the reported percentage.
     */
    public double rescale(double cosine) {
        double floor = scoringProperties.cosineFloor();
        double scaled = (cosine - floor) / (1.0 - floor) * 100.0;
        return clampToPercentage(scaled);
    }

    /** Keeps any score inside 0-100 so a percentage is never nonsensical. */
    public static double clampToPercentage(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(100.0, value));
    }
}
