package com.example.aimatcher.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns the many ways a skill can be written into one canonical form, so that a resume
 * saying "RESTful APIs" is recognised as matching a job asking for "REST API".
 *
 * This is deliberately plain Java, not an AI call. Skill matching has to be
 * deterministic and reviewable: the same inputs must always produce the same score,
 * and anyone reading the code must be able to see exactly why two terms were treated
 * as equal. An LLM asked to judge equivalence would be neither.
 *
 * Two operations matter:
 *   key(...)     - the comparison key. Two skills match only if their keys are equal.
 *   display(...) - the canonical name to show the user.
 *
 * Deliberate non-goal: near-miss guessing. Only genuine synonyms are collapsed.
 * "Spring" and "Spring Boot" stay distinct, because treating them as the same skill
 * would credit a candidate for experience they never claimed.
 */
public final class SkillNormalizer {

    private SkillNormalizer() {
    }

    /**
     * alias (already lowercased and squashed) -> canonical display name.
     * Only true synonyms belong here.
     */
    private static final Map<String, String> ALIASES = buildAliases();

    private static Map<String, String> buildAliases() {
        Map<String, String> map = new LinkedHashMap<>();

        // --- Languages ---
        alias(map, "Java", "java", "core java", "java se", "j2se");
        alias(map, "JavaScript", "javascript", "java script", "js", "ecmascript", "es6");
        alias(map, "TypeScript", "typescript", "type script", "ts");
        alias(map, "Python", "python");
        alias(map, "C#", "c#", "c sharp", "csharp");
        alias(map, "SQL", "sql", "structured query language");
        alias(map, "HTML", "html", "html5");
        alias(map, "CSS", "css", "css3");

        // --- Java frameworks. Spring and Spring Boot are intentionally separate. ---
        alias(map, "Spring", "spring", "spring framework");
        alias(map, "Spring Boot", "spring boot", "springboot");
        alias(map, "Spring MVC", "spring mvc", "springmvc");
        alias(map, "Spring Data JPA", "spring data jpa", "spring data");
        alias(map, "Spring Security", "spring security");
        alias(map, "Hibernate", "hibernate", "hibernate orm");
        alias(map, "JPA", "jpa", "java persistence api");
        alias(map, "JDBC", "jdbc");
        alias(map, ".NET", ".net", "dotnet", "dot net");

        // --- Web / architecture ---
        alias(map, "REST API", "rest", "rest api", "rest apis", "restful",
                "restful api", "restful apis", "restful web services", "rest web services",
                "restful services", "rest services");
        alias(map, "Microservices", "microservices", "microservice",
                "micro services", "microservice architecture", "microservices architecture");
        alias(map, "GraphQL", "graphql");
        alias(map, "SOAP", "soap");
        alias(map, "Swagger", "swagger", "openapi", "open api", "swagger ui", "springdoc");

        // --- Databases ---
        alias(map, "MySQL", "mysql", "my sql");
        alias(map, "PostgreSQL", "postgresql", "postgres", "post gres");
        alias(map, "MongoDB", "mongodb", "mongo", "mongo db");
        alias(map, "Oracle", "oracle", "oracle db", "oracle database");
        alias(map, "Redis", "redis");

        // --- Frontend ---
        alias(map, "React", "react", "react js", "reactjs", "react.js");
        alias(map, "Angular", "angular", "angularjs", "angular js");
        alias(map, "Vue.js", "vue", "vuejs", "vue js", "vue.js");
        alias(map, "Node.js", "node", "nodejs", "node js", "node.js");

        // --- Testing ---
        alias(map, "JUnit", "junit", "j unit");
        alias(map, "Mockito", "mockito");
        alias(map, "Selenium", "selenium", "selenium webdriver", "webdriver");
        alias(map, "TestNG", "testng", "test ng");
        alias(map, "Cucumber", "cucumber");
        alias(map, "API Testing", "api testing", "api test", "rest api testing");
        alias(map, "Unit Testing", "unit testing", "unit test", "unit tests");
        alias(map, "Integration Testing", "integration testing", "integration test",
                "integration tests");
        alias(map, "Postman", "postman");

        // --- Build, VCS, ops ---
        alias(map, "Maven", "maven", "apache maven");
        alias(map, "Gradle", "gradle");
        alias(map, "Git", "git");
        alias(map, "Docker", "docker", "containerization", "containerisation");
        alias(map, "Kubernetes", "kubernetes", "k8s");
        alias(map, "Jenkins", "jenkins");
        alias(map, "CI/CD", "ci/cd", "cicd", "ci cd", "continuous integration",
                "continuous delivery", "continuous deployment",
                "continuous integration and continuous delivery");
        alias(map, "Linux", "linux");

        // --- Cloud ---
        alias(map, "AWS", "aws", "amazon web services");
        alias(map, "Azure", "azure", "microsoft azure");
        alias(map, "GCP", "gcp", "google cloud", "google cloud platform");

        // --- Messaging ---
        alias(map, "Apache Kafka", "kafka", "apache kafka");
        alias(map, "RabbitMQ", "rabbitmq", "rabbit mq");

        // --- Process ---
        alias(map, "Agile", "agile", "agile methodology", "agile methodologies");
        alias(map, "Scrum", "scrum");
        alias(map, "Jira", "jira");

        return Map.copyOf(map);
    }

    private static void alias(Map<String, String> map, String canonical, String... variants) {
        map.put(squash(canonical), canonical);
        for (String variant : variants) {
            map.put(squash(variant), canonical);
        }
    }

    /**
     * The comparison key for a skill. Two skills are considered the same skill if and
     * only if their keys are equal.
     */
    public static String key(String raw) {
        return squash(display(raw)).toLowerCase(Locale.ROOT);
    }

    /**
     * The canonical name to display. Unknown skills are returned trimmed but otherwise
     * untouched, so a niche technology is never renamed into something it is not.
     */
    public static String display(String raw) {
        if (raw == null) {
            return "";
        }
        String squashed = squash(raw);
        if (squashed.isEmpty()) {
            return "";
        }

        String direct = ALIASES.get(squashed);
        if (direct != null) {
            return direct;
        }

        // "Java 17", "JUnit 5", "HTML5" all reduce to a known alias once the version
        // is removed. Only accept the stripped form if it is actually a known skill,
        // so an unknown term like "S3" is never mangled into "S".
        String versionless = stripVersion(squashed);
        if (!versionless.equals(squashed)) {
            String viaVersion = ALIASES.get(versionless);
            if (viaVersion != null) {
                return viaVersion;
            }
        }

        return raw.trim();
    }

    /** True when both terms refer to the same skill. */
    public static boolean sameSkill(String a, String b) {
        String keyA = key(a);
        return !keyA.isEmpty() && keyA.equals(key(b));
    }

    /**
     * Canonicalises a list, dropping blanks and duplicates while preserving order.
     * "Java", "JAVA", "java 17" collapse to a single "Java".
     */
    public static List<String> normalizeAll(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Map<String, String> byKey = new LinkedHashMap<>();
        for (String value : values) {
            String canonical = display(value);
            if (canonical.isEmpty()) {
                continue;
            }
            byKey.putIfAbsent(key(canonical), canonical);
        }
        return List.copyOf(new ArrayList<>(byKey.values()));
    }

    /**
     * Lowercases, collapses whitespace, and removes decorative punctuation, while
     * keeping characters that carry meaning in a technology name such as # + / . -
     */
    private static String squash(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.toLowerCase(Locale.ROOT)
                .replace('‑', '-')
                .replace('–', '-')
                .replaceAll("[(),;:\"']", " ")
                .replaceAll("[\\s_]+", " ")
                .trim();
        // Trim leading and trailing separators left behind by the cleanup.
        return cleaned.replaceAll("^[-./]+", "").replaceAll("[-./]+$", "").trim();
    }

    /** Removes a trailing version, whether spaced ("java 17") or attached ("html5"). */
    private static String stripVersion(String squashed) {
        String withoutSpaced = squashed.replaceAll("\\s+v?\\d+(\\.\\d+)*$", "");
        if (!withoutSpaced.equals(squashed)) {
            return withoutSpaced.trim();
        }
        return squashed.replaceAll("(?<=[a-z])\\d+(\\.\\d+)*$", "").trim();
    }
}
