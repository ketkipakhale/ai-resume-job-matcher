package com.example.aimatcher.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SkillMatchingServiceTest {

    private final SkillMatchingService service = new SkillMatchingService();

    @Nested
    @DisplayName("Skill matching")
    class Skills {

        @Test
        @DisplayName("Splits the job skills into matched and missing, and scores the ratio")
        void matchesAndScores() {
            SkillMatchingService.Outcome outcome = service.matchSkills(
                    List.of("Java", "Spring Boot", "SQL", "Docker"),
                    List.of("Java", "Spring Boot", "MySQL", "SQL", "Selenium"));

            assertThat(outcome.matched()).containsExactly("Java", "Spring Boot", "SQL");
            assertThat(outcome.missing()).containsExactly("Docker");
            assertThat(outcome.score()).isCloseTo(75.0, within(0.01));
        }

        @Test
        @DisplayName("Matches across wording variations on either side")
        void matchesAcrossVariations() {
            SkillMatchingService.Outcome outcome = service.matchSkills(
                    List.of("REST API", "Java", "Kubernetes"),
                    List.of("RESTful APIs", "core java 17", "k8s"));

            assertThat(outcome.matched()).containsExactly("REST API", "Java", "Kubernetes");
            assertThat(outcome.missing()).isEmpty();
            assertThat(outcome.score()).isEqualTo(100.0);
        }

        @Test
        @DisplayName("Does not credit a related but different technology")
        void doesNotCreditRelatedTechnologies() {
            SkillMatchingService.Outcome outcome = service.matchSkills(
                    List.of("Spring Boot", "PostgreSQL", "JavaScript"),
                    List.of("Spring", "MySQL", "Java"));

            assertThat(outcome.matched()).isEmpty();
            assertThat(outcome.missing())
                    .containsExactly("Spring Boot", "PostgreSQL", "JavaScript");
            assertThat(outcome.score()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("An empty resume skill list matches nothing")
        void emptyResumeMatchesNothing() {
            SkillMatchingService.Outcome outcome =
                    service.matchSkills(List.of("Java", "SQL"), List.of());

            assertThat(outcome.matched()).isEmpty();
            assertThat(outcome.missing()).containsExactly("Java", "SQL");
            assertThat(outcome.score()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("A job listing no skills scores 100, since there is nothing to fail")
        void emptyJobListScores100() {
            SkillMatchingService.Outcome outcome =
                    service.matchSkills(List.of(), List.of("Java"));

            assertThat(outcome.score()).isEqualTo(100.0);
            assertThat(outcome.total()).isZero();
        }

        @Test
        @DisplayName("Duplicate job skills are counted once")
        void deduplicatesJobSkills() {
            SkillMatchingService.Outcome outcome = service.matchSkills(
                    List.of("Java", "java", "JAVA 17", "SQL"),
                    List.of("Java"));

            assertThat(outcome.matched()).containsExactly("Java");
            assertThat(outcome.missing()).containsExactly("SQL");
            assertThat(outcome.score()).isCloseTo(50.0, within(0.01));
        }

        @Test
        @DisplayName("Null lists are handled safely")
        void handlesNulls() {
            assertThat(service.matchSkills(null, null).score()).isEqualTo(100.0);
            assertThat(service.matchSkills(List.of("Java"), null).missing())
                    .containsExactly("Java");
        }
    }

    @Nested
    @DisplayName("Keyword matching")
    class Keywords {

        private static final String RESUME_TEXT = """
                Built REST APIs with Spring Boot in an Agile team.
                Designed a microservices architecture for the billing platform.
                Wrote unit tests and performed manual QA.
                """;

        @Test
        @DisplayName("Finds keywords mentioned in the resume prose, not just in the skill list")
        void findsKeywordsInProse() {
            SkillMatchingService.Outcome outcome = service.matchKeywords(
                    List.of("Agile", "Microservices", "CI/CD"),
                    List.of("Java", "Spring Boot"),
                    RESUME_TEXT);

            assertThat(outcome.matched()).contains("Agile", "Microservices");
            assertThat(outcome.missing()).containsExactly("CI/CD");
        }

        @Test
        @DisplayName("Finds a keyword present only in the extracted skill list")
        void findsKeywordInSkillList() {
            SkillMatchingService.Outcome outcome = service.matchKeywords(
                    List.of("REST API"),
                    List.of("RESTful APIs"),
                    "No relevant prose here at all.");

            assertThat(outcome.matched()).containsExactly("REST API");
            assertThat(outcome.score()).isEqualTo(100.0);
        }

        @Test
        @DisplayName("Scores the proportion of keywords found")
        void scoresProportion() {
            SkillMatchingService.Outcome outcome = service.matchKeywords(
                    List.of("Agile", "Microservices", "CI/CD", "Kubernetes"),
                    List.of(),
                    RESUME_TEXT);

            assertThat(outcome.score()).isCloseTo(50.0, within(0.01));
        }

        @Test
        @DisplayName("A missing resume text is handled without error")
        void handlesNullText() {
            SkillMatchingService.Outcome outcome =
                    service.matchKeywords(List.of("Agile"), List.of(), null);

            assertThat(outcome.missing()).containsExactly("Agile");
        }
    }

    @Nested
    @DisplayName("Whole-word text search")
    class WordSearch {

        @Test
        @DisplayName("Java does not match inside JavaScript")
        void doesNotMatchInsideLongerWord() {
            assertThat(SkillMatchingService.containsWord(
                    "Strong JavaScript and TypeScript developer.", "Java")).isFalse();
        }

        @Test
        @DisplayName("Matches a whole word regardless of case")
        void matchesWholeWordIgnoringCase() {
            assertThat(SkillMatchingService.containsWord(
                    "Worked extensively with JAVA and SQL.", "Java")).isTrue();
        }

        @Test
        @DisplayName("Matches a multi-word term across any whitespace")
        void matchesMultiWordTerms() {
            assertThat(SkillMatchingService.containsWord(
                    "Designed several REST   API endpoints.", "REST API")).isTrue();
            assertThat(SkillMatchingService.containsWord(
                    "Designed several REST\nAPI endpoints.", "REST API")).isTrue();
        }

        @Test
        @DisplayName("Handles terms containing punctuation such as CI/CD and C#")
        void handlesPunctuatedTerms() {
            assertThat(SkillMatchingService.containsWord(
                    "Owned the CI/CD pipeline.", "CI/CD")).isTrue();
            assertThat(SkillMatchingService.containsWord(
                    "Built services in C# and Java.", "C#")).isTrue();
            assertThat(SkillMatchingService.containsWord(
                    "No pipeline experience listed.", "CI/CD")).isFalse();
        }

        @Test
        @DisplayName("A singular term matches the plural a resume actually writes")
        void matchesPluralInText() {
            assertThat(SkillMatchingService.containsWord(
                    "Built REST APIs for the billing platform.", "REST API")).isTrue();
            assertThat(SkillMatchingService.containsWord(
                    "Wrote unit tests for every service.", "Unit Test")).isTrue();
        }

        @Test
        @DisplayName("A plural term matches the singular a resume actually writes")
        void matchesSingularInText() {
            assertThat(SkillMatchingService.containsWord(
                    "Designed a microservice for payments.", "Microservices")).isTrue();
        }

        @Test
        @DisplayName("Acronyms are never stemmed, so AWS cannot match the word awe")
        void doesNotStemAcronyms() {
            assertThat(SkillMatchingService.containsWord(
                    "An awe-inspiring codebase with no cloud experience.", "AWS")).isFalse();
            assertThat(SkillMatchingService.containsWord(
                    "Deployed onto AWS and Azure.", "AWS")).isTrue();
        }

        @Test
        @DisplayName("Plural tolerance does not let Java match JavaScript")
        void pluralToleranceKeepsWordBoundaries() {
            assertThat(SkillMatchingService.containsWord(
                    "Expert in JavaScript frameworks.", "Java")).isFalse();
            assertThat(SkillMatchingService.containsWord(
                    "Expert in JavaScript and Java.", "Java")).isTrue();
        }

        @Test
        @DisplayName("Blank and null inputs return false")
        void handlesBlanks() {
            assertThat(SkillMatchingService.containsWord(null, "Java")).isFalse();
            assertThat(SkillMatchingService.containsWord("Some text", null)).isFalse();
            assertThat(SkillMatchingService.containsWord("", "Java")).isFalse();
            assertThat(SkillMatchingService.containsWord("Some text", "  ")).isFalse();
        }
    }
}
