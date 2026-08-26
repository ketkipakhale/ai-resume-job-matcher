package com.example.aimatcher.service;

import com.example.aimatcher.ai.EmbeddingService;
import com.example.aimatcher.ai.JobAnalysis;
import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.ai.PromptTemplates;
import com.example.aimatcher.ai.RecommendationSet;
import com.example.aimatcher.config.ScoringProperties;
import com.example.aimatcher.dto.request.MatchRequest;
import com.example.aimatcher.dto.response.MatchResponse;
import com.example.aimatcher.dto.response.MatchSummaryResponse;
import com.example.aimatcher.dto.response.RecommendationDto;
import com.example.aimatcher.dto.response.RecommendationsResponse;
import com.example.aimatcher.dto.response.ScoreBreakdown;
import com.example.aimatcher.entity.JobDescription;
import com.example.aimatcher.entity.MatchResult;
import com.example.aimatcher.entity.Resume;
import com.example.aimatcher.exception.ResourceNotFoundException;
import com.example.aimatcher.repository.MatchResultRepository;
import com.example.aimatcher.util.SkillNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Produces the final match report and the advice that follows from it.
 *
 * This class is where the split between AI and Java is easiest to see:
 *
 *   The AI is asked to READ.
 *     - the LLM turns a job description into structured lists, and a resume into a
 *       list of claimed skills
 *     - the embedding model turns both documents into vectors
 *
 *   Java is left to DECIDE.
 *     - cosine similarity, skill comparison, keyword comparison
 *     - the weighted final score
 *
 * The model is never asked "how good is this candidate". That question is answered by
 * a formula anyone can read, using inputs anyone can inspect, and it produces the same
 * answer every time for the same inputs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchService {

    private final ResumeService resumeService;
    private final JobDescriptionService jobDescriptionService;
    private final LlmAnalysisService llmAnalysisService;
    private final EmbeddingService embeddingService;
    private final SimilarityService similarityService;
    private final SkillMatchingService skillMatchingService;
    private final MatchResultRepository matchResultRepository;
    private final ScoringProperties scoringProperties;

    /**
     * Everything the analysis produced for one resume and job pair. Shared by the match
     * endpoint and the recommendations endpoint so both work from the same facts.
     */
    private record MatchContext(
            Resume resume,
            JobDescription job,
            JobAnalysis jobAnalysis,
            List<String> resumeSkills,
            SkillMatchingService.Outcome required,
            SkillMatchingService.Outcome preferred,
            SkillMatchingService.Outcome keywords
    ) {
    }

    @Transactional
    public MatchResponse match(MatchRequest request) {
        MatchContext context = analyse(request.resumeId(), request.jobDescriptionId());

        float[][] vectors = embeddingService.embedPair(
                context.resume().getExtractedText(), context.job().getDescription());

        double rawCosine = similarityService.cosineSimilarity(vectors[0], vectors[1]);
        double semanticScore = round1(similarityService.rescale(rawCosine));
        double skillScore = context.required().score();
        double keywordScore = context.keywords().score();
        double finalScore = calculateFinalScore(semanticScore, skillScore, keywordScore);

        MatchResult saved = matchResultRepository.save(MatchResult.builder()
                .resumeId(context.resume().getId())
                .jobDescriptionId(context.job().getId())
                .semanticScore(semanticScore)
                .skillScore(skillScore)
                .keywordScore(keywordScore)
                .finalScore(finalScore)
                .build());

        log.info("Match id={} scored {} (semantic {}, skills {}, keywords {})",
                saved.getId(), finalScore, semanticScore, skillScore, keywordScore);

        return new MatchResponse(
                saved.getId(),
                context.resume().getId(),
                context.job().getId(),
                finalScore,
                semanticScore,
                skillScore,
                keywordScore,
                buildBreakdown(rawCosine, context.required(), context.keywords(),
                        semanticScore, skillScore, keywordScore, finalScore),
                mergeMatched(context.required().matched(), context.preferred().matched()),
                context.required().missing(),
                context.preferred().missing(),
                context.keywords().matched(),
                context.keywords().missing(),
                saved.getCreatedAt());
    }

    /**
     * Generates resume recommendations for a resume and job pair.
     *
     * The analysis is recomputed rather than read back from the match result, because the
     * skill and keyword lists are not persisted. Recomputing costs two LLM calls; the
     * alternative would be inventing the lists, which is not an option.
     */
    @Transactional(readOnly = true)
    public RecommendationsResponse recommendations(MatchRequest request) {
        MatchContext context = analyse(request.resumeId(), request.jobDescriptionId());

        String prompt = PromptTemplates.RECOMMENDATIONS_USER
                .replace("{requiredSkills}", asList(context.jobAnalysis().requiredSkills()))
                .replace("{preferredSkills}", asList(context.jobAnalysis().preferredSkills()))
                .replace("{matchingSkills}",
                        asList(mergeMatched(context.required().matched(), context.preferred().matched())))
                .replace("{missingRequiredSkills}", asList(context.required().missing()))
                .replace("{missingPreferredSkills}", asList(context.preferred().missing()))
                .replace("{missingKeywords}", asList(context.keywords().missing()))
                .replace("{resumeText}", context.resume().getExtractedText())
                .replace("{jobDescription}", context.job().getDescription());

        RecommendationSet generated = llmAnalysisService.generateRecommendations(prompt);

        List<RecommendationDto> recommendations = generated.recommendations().stream()
                .map(item -> new RecommendationDto(
                        item.type(), item.recommendation(), item.rationale()))
                .toList();

        log.info("Generated {} recommendations for resume id={} and job id={}",
                recommendations.size(), context.resume().getId(), context.job().getId());

        return new RecommendationsResponse(
                context.resume().getId(), context.job().getId(), recommendations);
    }

    /**
     * Loads both documents, asks the AI to read them, and runs the deterministic
     * comparison. Everything downstream works from this.
     */
    private MatchContext analyse(Long resumeId, Long jobDescriptionId) {
        Resume resume = resumeService.getResumeOrThrow(resumeId);
        JobDescription job = jobDescriptionService.getJobDescriptionOrThrow(jobDescriptionId);

        log.info("Analysing resume id={} against job description id={}",
                resume.getId(), job.getId());

        JobAnalysis jobAnalysis = llmAnalysisService.analyseJobDescription(job.getDescription());
        List<String> resumeSkills = resumeService.extractNormalisedSkills(resume);

        return new MatchContext(
                resume,
                job,
                jobAnalysis,
                resumeSkills,
                skillMatchingService.matchSkills(jobAnalysis.requiredSkills(), resumeSkills),
                skillMatchingService.matchSkills(jobAnalysis.preferredSkills(), resumeSkills),
                skillMatchingService.matchKeywords(
                        jobAnalysis.keywords(), resumeSkills, resume.getExtractedText()));
    }

    /**
     * The scoring formula.
     *
     *   final = semantic x 0.50 + requiredSkills x 0.30 + keywords x 0.20
     *
     * Weights come from application.properties and are validated at startup to sum to 1.0.
     * Semantic similarity carries the most weight because it is the only component that
     * can recognise relevant experience described in words the job description never used.
     */
    private double calculateFinalScore(double semanticScore, double skillScore, double keywordScore) {
        double weighted = semanticScore * scoringProperties.semanticWeight()
                + skillScore * scoringProperties.skillWeight()
                + keywordScore * scoringProperties.keywordWeight();
        return round1(SimilarityService.clampToPercentage(weighted));
    }

    private ScoreBreakdown buildBreakdown(double rawCosine,
                                          SkillMatchingService.Outcome required,
                                          SkillMatchingService.Outcome keywords,
                                          double semanticScore,
                                          double skillScore,
                                          double keywordScore,
                                          double finalScore) {
        String formula = String.format(
                "%.1f = (%.1f x %.2f) + (%.1f x %.2f) + (%.1f x %.2f)",
                finalScore,
                semanticScore, scoringProperties.semanticWeight(),
                skillScore, scoringProperties.skillWeight(),
                keywordScore, scoringProperties.keywordWeight());

        return new ScoreBreakdown(
                round4(rawCosine),
                scoringProperties.cosineFloor(),
                required.matched().size(),
                required.total(),
                keywords.matched().size(),
                keywords.total(),
                scoringProperties.semanticWeight(),
                scoringProperties.skillWeight(),
                scoringProperties.keywordWeight(),
                formula);
    }

    /**
     * Combines the required and preferred skills the resume evidenced into one list for
     * display, without repeating a skill that appears in both.
     */
    private List<String> mergeMatched(List<String> requiredMatched, List<String> preferredMatched) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        List<String> merged = new ArrayList<>();
        for (String skill : requiredMatched) {
            if (keys.add(SkillNormalizer.key(skill))) {
                merged.add(skill);
            }
        }
        for (String skill : preferredMatched) {
            if (keys.add(SkillNormalizer.key(skill))) {
                merged.add(skill);
            }
        }
        return List.copyOf(merged);
    }

    /** Renders a list for a prompt, making an empty list explicit rather than blank. */
    private String asList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "(none)";
        }
        return String.join(", ", values);
    }

    @Transactional(readOnly = true)
    public MatchSummaryResponse getMatch(Long id) {
        MatchResult result = matchResultRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Match result", id));

        return new MatchSummaryResponse(
                result.getId(),
                result.getResumeId(),
                result.getJobDescriptionId(),
                result.getFinalScore(),
                result.getSemanticScore(),
                result.getSkillScore(),
                result.getKeywordScore(),
                result.getCreatedAt());
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private double round4(double value) {
        return Math.round(value * 10_000.0) / 10_000.0;
    }
}
