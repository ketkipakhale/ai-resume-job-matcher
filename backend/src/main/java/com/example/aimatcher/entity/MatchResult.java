package com.example.aimatcher.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * The outcome of one resume-to-job comparison.
 *
 * Every score here is computed in Java from AI-extracted facts - the LLM is never
 * asked to produce a score directly. See MatchService for the weighting formula.
 *
 * resumeId / jobDescriptionId are plain columns rather than JPA associations to keep
 * serialization simple and avoid lazy-loading surprises.
 */
@Entity
@Table(name = "match_result")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MatchResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "resume_id", nullable = false)
    private Long resumeId;

    @Column(name = "job_description_id", nullable = false)
    private Long jobDescriptionId;

    /** Cosine similarity of the two embeddings, rescaled to 0-100. */
    @Column(name = "semantic_score", nullable = false)
    private Double semanticScore;

    /** Percentage of the job's required skills found in the resume. */
    @Column(name = "skill_score", nullable = false)
    private Double skillScore;

    /** Percentage of the job's important keywords found in the resume. */
    @Column(name = "keyword_score", nullable = false)
    private Double keywordScore;

    /** Weighted combination of the three scores above. */
    @Column(name = "final_score", nullable = false)
    private Double finalScore;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
