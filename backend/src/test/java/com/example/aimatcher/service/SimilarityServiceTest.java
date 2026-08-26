package com.example.aimatcher.service;

import com.example.aimatcher.config.ScoringProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Cosine similarity is the one piece of maths the score depends on, so it is tested
 * against values that can be worked out by hand rather than against another
 * implementation of the same formula.
 */
class SimilarityServiceTest {

    private static final double TOLERANCE = 1e-6;

    /** semantic 50%, skill 30%, keyword 20%, cosine floor 0.60 - the shipped defaults. */
    private final SimilarityService service =
            new SimilarityService(new ScoringProperties(0.50, 0.30, 0.20, 0.60));

    @Nested
    @DisplayName("Cosine similarity")
    class Cosine {

        @Test
        @DisplayName("Identical vectors give exactly 1")
        void identicalVectors() {
            float[] v = {1f, 2f, 3f, 4f};

            assertThat(service.cosineSimilarity(v, v)).isCloseTo(1.0, within(TOLERANCE));
        }

        @Test
        @DisplayName("A scaled copy still gives 1, because only direction matters")
        void magnitudeIsIgnored() {
            float[] a = {1f, 2f, 3f};
            float[] b = {10f, 20f, 30f};

            assertThat(service.cosineSimilarity(a, b)).isCloseTo(1.0, within(TOLERANCE));
        }

        @Test
        @DisplayName("Perpendicular vectors give 0")
        void orthogonalVectors() {
            float[] a = {1f, 0f};
            float[] b = {0f, 1f};

            assertThat(service.cosineSimilarity(a, b)).isCloseTo(0.0, within(TOLERANCE));
        }

        @Test
        @DisplayName("Opposite vectors give -1")
        void oppositeVectors() {
            float[] a = {1f, 2f, 3f};
            float[] b = {-1f, -2f, -3f};

            assertThat(service.cosineSimilarity(a, b)).isCloseTo(-1.0, within(TOLERANCE));
        }

        @Test
        @DisplayName("Worked example: [1,2,3] and [4,5,6] give 32 / (sqrt(14) * sqrt(77))")
        void knownWorkedExample() {
            float[] a = {1f, 2f, 3f};
            float[] b = {4f, 5f, 6f};

            // dot = 1*4 + 2*5 + 3*6 = 32
            // |a| = sqrt(1 + 4 + 9)  = sqrt(14)
            // |b| = sqrt(16 + 25 + 36) = sqrt(77)
            double expected = 32.0 / (Math.sqrt(14) * Math.sqrt(77));

            assertThat(service.cosineSimilarity(a, b))
                    .isCloseTo(expected, within(TOLERANCE))
                    .isCloseTo(0.974631846, within(1e-6));
        }

        @Test
        @DisplayName("The result is symmetric")
        void isSymmetric() {
            float[] a = {0.2f, -0.5f, 0.9f, 0.1f};
            float[] b = {0.7f, 0.3f, -0.2f, 0.6f};

            assertThat(service.cosineSimilarity(a, b))
                    .isCloseTo(service.cosineSimilarity(b, a), within(TOLERANCE));
        }

        @Test
        @DisplayName("The result never falls outside [-1, 1]")
        void staysInRange() {
            float[] a = {1e20f, -1e20f, 1e20f};
            float[] b = {1e20f, 1e20f, -1e20f};

            double result = service.cosineSimilarity(a, b);

            assertThat(result).isBetween(-1.0, 1.0);
        }

        @Test
        @DisplayName("A zero vector yields 0 rather than NaN")
        void zeroVectorDoesNotProduceNaN() {
            float[] zero = {0f, 0f, 0f};
            float[] other = {1f, 2f, 3f};

            double result = service.cosineSimilarity(zero, other);

            assertThat(Double.isNaN(result)).isFalse();
            assertThat(result).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Mismatched dimensions are rejected rather than silently truncated")
        void rejectsMismatchedDimensions() {
            assertThatThrownBy(() -> service.cosineSimilarity(new float[]{1f, 2f}, new float[]{1f}))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("same number of dimensions");
        }

        @Test
        @DisplayName("Null and empty vectors are rejected")
        void rejectsNullAndEmpty() {
            float[] valid = {1f, 2f};

            assertThatThrownBy(() -> service.cosineSimilarity(null, valid))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> service.cosineSimilarity(valid, null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> service.cosineSimilarity(new float[0], new float[0]))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Semantic score")
    class SemanticScore {

        @ParameterizedTest(name = "cosine {0} -> {1}%")
        @CsvSource({
                "1.00,  100.0",
                "0.90,  75.0",
                "0.84,  60.0",
                "0.80,  50.0",
                "0.70,  25.0",
                "0.60,  0.0",
                "0.50,  0.0",
                "0.00,  0.0",
                "-1.00, 0.0"
        })
        @DisplayName("Rescales cosine onto 0-100 using the configured floor")
        void rescalesCosine(double cosine, double expected) {
            assertThat(service.rescale(cosine)).isCloseTo(expected, within(0.01));
        }

        @Test
        @DisplayName("Identical documents score 100")
        void identicalDocumentsScore100() {
            float[] v = {0.4f, 0.1f, -0.3f, 0.8f};

            assertThat(service.semanticScore(v, v)).isCloseTo(100.0, within(0.01));
        }

        @Test
        @DisplayName("Unrelated directions score 0 rather than a misleading 70")
        void unrelatedDocumentsScoreZero() {
            float[] a = {1f, 0f};
            float[] b = {0f, 1f};

            assertThat(service.semanticScore(a, b)).isEqualTo(0.0);
        }

        @Test
        @DisplayName("The score is always a valid percentage")
        void scoreIsAlwaysAPercentage() {
            float[] a = {0.9f, -0.4f, 0.2f};
            float[] b = {-0.9f, 0.4f, -0.2f};

            assertThat(service.semanticScore(a, b)).isBetween(0.0, 100.0);
            assertThat(service.semanticScore(a, a)).isBetween(0.0, 100.0);
        }

        @Test
        @DisplayName("Clamping handles NaN and out-of-range input")
        void clampHandlesEdgeCases() {
            assertThat(SimilarityService.clampToPercentage(Double.NaN)).isEqualTo(0.0);
            assertThat(SimilarityService.clampToPercentage(-42.0)).isEqualTo(0.0);
            assertThat(SimilarityService.clampToPercentage(140.0)).isEqualTo(100.0);
            assertThat(SimilarityService.clampToPercentage(63.5)).isEqualTo(63.5);
        }

        @Test
        @DisplayName("Scoring the same pair twice gives an identical result")
        void isDeterministic() {
            float[] a = {0.12f, 0.44f, -0.67f, 0.90f, 0.05f};
            float[] b = {0.20f, 0.41f, -0.55f, 0.88f, 0.11f};

            assertThat(service.semanticScore(a, b)).isEqualTo(service.semanticScore(a, b));
        }
    }

    @Nested
    @DisplayName("Scoring configuration")
    class Configuration {

        @Test
        @DisplayName("Weights that do not add up to 1.0 are rejected at startup")
        void rejectsBadWeights() {
            assertThatThrownBy(() -> new ScoringProperties(0.5, 0.3, 0.5, 0.6))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("must add up to 1.0");
        }

        @Test
        @DisplayName("An out-of-range cosine floor is rejected at startup")
        void rejectsBadFloor() {
            assertThatThrownBy(() -> new ScoringProperties(0.5, 0.3, 0.2, 1.5))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("cosine-floor");
        }

        @Test
        @DisplayName("The shipped defaults are valid")
        void defaultsAreValid() {
            ScoringProperties properties = new ScoringProperties(0.50, 0.30, 0.20, 0.60);

            assertThat(properties.semanticWeight()).isEqualTo(0.50);
            assertThat(properties.skillWeight()).isEqualTo(0.30);
            assertThat(properties.keywordWeight()).isEqualTo(0.20);
        }
    }
}
