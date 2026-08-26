package com.example.aimatcher.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkillNormalizerTest {

    @Nested
    @DisplayName("Canonical display names")
    class Display {

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "java,                  Java",
                "JAVA,                  Java",
                "  Java  ,              Java",
                "Core Java,             Java",
                "Java 17,               Java",
                "Java 8,                Java",
                "spring boot,           Spring Boot",
                "SpringBoot,            Spring Boot",
                "Spring Framework,      Spring",
                "restful api,           REST API",
                "RESTful APIs,          REST API",
                "REST,                  REST API",
                "RESTful Web Services,  REST API",
                "Micro Services,        Microservices",
                "my sql,                MySQL",
                "Postgres,              PostgreSQL",
                "React.js,              React",
                "ReactJS,               React",
                "Node.js,               Node.js",
                "JUnit 5,               JUnit",
                "Selenium WebDriver,    Selenium",
                "K8s,                   Kubernetes",
                "Amazon Web Services,   AWS",
                "html5,                 HTML",
                "CI/CD,                 CI/CD",
                "Continuous Integration,CI/CD",
                "Agile Methodologies,   Agile"
        })
        @DisplayName("Maps known variations onto one canonical name")
        void mapsKnownVariations(String input, String expected) {
            assertThat(SkillNormalizer.display(input)).isEqualTo(expected);
        }

        @Test
        @DisplayName("Leaves an unknown skill untouched rather than guessing")
        void preservesUnknownSkills() {
            assertThat(SkillNormalizer.display("Quarkus")).isEqualTo("Quarkus");
            assertThat(SkillNormalizer.display("  Apache Camel  ")).isEqualTo("Apache Camel");
            assertThat(SkillNormalizer.display("S3")).isEqualTo("S3");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "\t"})
        @DisplayName("Blank input yields an empty string, never null")
        void handlesBlankInput(String input) {
            assertThat(SkillNormalizer.display(input)).isEmpty();
        }

        @Test
        @DisplayName("Null input is safe")
        void handlesNull() {
            assertThat(SkillNormalizer.display(null)).isEmpty();
            assertThat(SkillNormalizer.key(null)).isEmpty();
        }
    }

    @Nested
    @DisplayName("Skill equivalence")
    class Equivalence {

        @Test
        @DisplayName("Recognises genuine synonyms as the same skill")
        void recognisesSynonyms() {
            assertThat(SkillNormalizer.sameSkill("REST API", "RESTful APIs")).isTrue();
            assertThat(SkillNormalizer.sameSkill("Java 17", "core java")).isTrue();
            assertThat(SkillNormalizer.sameSkill("SpringBoot", "Spring Boot")).isTrue();
            assertThat(SkillNormalizer.sameSkill("k8s", "Kubernetes")).isTrue();
        }

        @Test
        @DisplayName("Does not treat Spring and Spring Boot as the same skill")
        void keepsSpringAndSpringBootDistinct() {
            assertThat(SkillNormalizer.sameSkill("Spring", "Spring Boot")).isFalse();
            assertThat(SkillNormalizer.sameSkill("Spring Framework", "Spring Boot")).isFalse();
        }

        @Test
        @DisplayName("Does not treat unrelated technologies as matches")
        void doesNotCreateFalseMatches() {
            assertThat(SkillNormalizer.sameSkill("Java", "JavaScript")).isFalse();
            assertThat(SkillNormalizer.sameSkill("MySQL", "PostgreSQL")).isFalse();
            assertThat(SkillNormalizer.sameSkill("Angular", "React")).isFalse();
            assertThat(SkillNormalizer.sameSkill("Unit Testing", "Integration Testing")).isFalse();
            assertThat(SkillNormalizer.sameSkill("Docker", "Kubernetes")).isFalse();
            assertThat(SkillNormalizer.sameSkill("Agile", "Scrum")).isFalse();
        }

        @Test
        @DisplayName("Two blank values are not a match")
        void blanksDoNotMatch() {
            assertThat(SkillNormalizer.sameSkill("", "")).isFalse();
            assertThat(SkillNormalizer.sameSkill(null, null)).isFalse();
        }
    }

    @Nested
    @DisplayName("List normalisation")
    class Normalisation {

        @Test
        @DisplayName("Collapses duplicates and variations, preserving first-seen order")
        void collapsesDuplicates() {
            List<String> result = SkillNormalizer.normalizeAll(Arrays.asList(
                    "Java", "JAVA", "java 17", "Spring Boot", "springboot",
                    "RESTful API", "REST", "MySQL"));

            assertThat(result).containsExactly("Java", "Spring Boot", "REST API", "MySQL");
        }

        @Test
        @DisplayName("Drops blank and null entries")
        void dropsBlanks() {
            List<String> result = SkillNormalizer.normalizeAll(
                    Arrays.asList("Java", "", "   ", null, "MySQL"));

            assertThat(result).containsExactly("Java", "MySQL");
        }

        @Test
        @DisplayName("Empty and null lists yield an empty list")
        void handlesEmptyInput() {
            assertThat(SkillNormalizer.normalizeAll(List.of())).isEmpty();
            assertThat(SkillNormalizer.normalizeAll(null)).isEmpty();
        }

        @Test
        @DisplayName("Normalisation is deterministic across repeated runs")
        void isDeterministic() {
            List<String> input = Arrays.asList("restful apis", "Java 17", "K8S", "Quarkus");

            List<String> first = SkillNormalizer.normalizeAll(input);
            List<String> second = SkillNormalizer.normalizeAll(input);

            assertThat(first).isEqualTo(second);
            assertThat(first).containsExactly("REST API", "Java", "Kubernetes", "Quarkus");
        }
    }
}
