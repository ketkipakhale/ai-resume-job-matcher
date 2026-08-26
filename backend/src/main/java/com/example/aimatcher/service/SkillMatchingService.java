package com.example.aimatcher.service;

import com.example.aimatcher.util.SkillNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides which of the skills and keywords a job asks for are actually present in a
 * resume.
 *
 * Entirely deterministic, entirely plain Java. Two rules govern the whole class:
 *
 *  1. A skill counts as present only when the canonical forms are equal. There is no
 *     fuzzy matching and no "close enough", because crediting a candidate with a skill
 *     they never claimed is the single worst failure mode this tool could have.
 *  2. Every decision is reproducible and can be explained by pointing at code. The LLM
 *     supplies the lists; it never decides what matches.
 */
@Slf4j
@Service
public class SkillMatchingService {

    /**
     * The outcome of comparing one list from the job against the resume.
     *
     * @param matched items the resume genuinely evidences
     * @param missing items the job asks for that the resume does not show
     * @param score   percentage of the job list that was matched, 0-100
     */
    public record Outcome(List<String> matched, List<String> missing, double score) {

        public int total() {
            return matched.size() + missing.size();
        }
    }

    /**
     * Compares a list of skills the job asks for against the skills extracted from the
     * resume. Both sides are canonicalised first, so "RESTful APIs" on one side matches
     * "REST API" on the other.
     */
    public Outcome matchSkills(List<String> jobSkills, List<String> resumeSkills) {
        List<String> wanted = SkillNormalizer.normalizeAll(jobSkills);
        Set<String> resumeKeys = toKeySet(resumeSkills);

        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        for (String skill : wanted) {
            if (resumeKeys.contains(SkillNormalizer.key(skill))) {
                matched.add(skill);
            } else {
                missing.add(skill);
            }
        }

        double score = percentage(matched.size(), wanted.size(), "skills");
        return new Outcome(List.copyOf(matched), List.copyOf(missing), score);
    }

    /**
     * Compares the job keywords against the resume.
     *
     * Keywords such as "Microservices" or "Agile" often appear in the prose of a resume
     * without being listed as a skill, so a keyword counts as present if it is either in
     * the extracted skill list or appears in the resume text as a whole word.
     *
     * Whole-word matching matters: a plain substring search would let "Java" match inside
     * "JavaScript" and quietly inflate the score.
     */
    public Outcome matchKeywords(List<String> jobKeywords, List<String> resumeSkills, String resumeText) {
        List<String> wanted = SkillNormalizer.normalizeAll(jobKeywords);
        Set<String> resumeKeys = toKeySet(resumeSkills);
        String text = resumeText == null ? "" : resumeText;

        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        for (String keyword : wanted) {
            if (resumeKeys.contains(SkillNormalizer.key(keyword)) || containsWord(text, keyword)) {
                matched.add(keyword);
            } else {
                missing.add(keyword);
            }
        }

        double score = percentage(matched.size(), wanted.size(), "keywords");
        return new Outcome(List.copyOf(matched), List.copyOf(missing), score);
    }

    /**
     * True when the term appears in the text as a whole word, ignoring case.
     *
     * Three things this has to get right:
     *  - whole words only, so "Java" does not match inside "JavaScript"
     *  - any run of whitespace inside a multi-word term, since PDFs break lines anywhere
     *  - singular and plural, because a job asks for "REST API" while a resume almost
     *    always says "REST APIs"
     */
    public static boolean containsWord(String text, String term) {
        if (text == null || text.isBlank() || term == null || term.isBlank()) {
            return false;
        }
        String[] parts = term.trim().split("\\s+");
        StringBuilder pattern = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                pattern.append("\\s+");
            }
            if (i == parts.length - 1) {
                pattern.append(pluralTolerant(parts[i]));
            } else {
                pattern.append(Pattern.quote(parts[i]));
            }
        }

        // \b behaves oddly next to characters like "#" or ".", so only apply a word
        // boundary where the term itself starts or ends with a word character.
        String prefix = startsWithWordChar(term) ? "\\b" : "";
        String suffix = endsWithWordChar(term) ? "\\b" : "";

        Matcher matcher = Pattern
                .compile(prefix + pattern + suffix, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                .matcher(text);
        return matcher.find();
    }

    /**
     * Builds a fragment matching the final word of a term in either singular or plural
     * form, so "REST API" finds "REST APIs" and "Microservices" finds "microservice".
     *
     * Acronyms are never stemmed. Stripping the S from "AWS" would leave "AW", which
     * would then happily match the word "awe" and credit a skill nobody claimed.
     */
    private static String pluralTolerant(String word) {
        String stem = word;
        String lower = word.toLowerCase(Locale.ROOT);

        if (!isAcronym(word)) {
            if (lower.endsWith("es") && word.length() >= 6) {
                stem = word.substring(0, word.length() - 2);
            } else if (lower.endsWith("s") && word.length() >= 5) {
                stem = word.substring(0, word.length() - 1);
            }
        }
        // Matches the stem followed by nothing, "e", "s", or "es".
        return Pattern.quote(stem) + "(?:e?s?)?";
    }

    /** Treats an all-uppercase token such as AWS, API, or SQL as an acronym. */
    private static boolean isAcronym(String word) {
        boolean hasLetter = false;
        for (char c : word.toCharArray()) {
            if (Character.isLetter(c)) {
                hasLetter = true;
                if (Character.isLowerCase(c)) {
                    return false;
                }
            }
        }
        return hasLetter;
    }

    private static boolean startsWithWordChar(String term) {
        return Character.isLetterOrDigit(term.trim().charAt(0));
    }

    private static boolean endsWithWordChar(String term) {
        String trimmed = term.trim();
        return Character.isLetterOrDigit(trimmed.charAt(trimmed.length() - 1));
    }

    private Set<String> toKeySet(List<String> skills) {
        Set<String> keys = new LinkedHashSet<>();
        if (skills == null) {
            return keys;
        }
        for (String skill : skills) {
            String key = SkillNormalizer.key(skill);
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        return keys;
    }

    /**
     * When a job description lists nothing in a category there is nothing to fail, so the
     * category scores 100. It is logged, because an empty required-skills list usually
     * means the job description was vague rather than that the candidate is perfect.
     */
    private double percentage(int matched, int total, String category) {
        if (total == 0) {
            log.warn("The job description listed no {}, so that component scores 100 by default",
                    category);
            return 100.0;
        }
        return round1((double) matched / total * 100.0);
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /** Lowercase helper kept for readability at call sites. */
    static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
