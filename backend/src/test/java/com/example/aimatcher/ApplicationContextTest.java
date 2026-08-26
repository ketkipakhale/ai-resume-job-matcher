package com.example.aimatcher;

import com.example.aimatcher.entity.JobDescription;
import com.example.aimatcher.entity.MatchResult;
import com.example.aimatcher.entity.Resume;
import com.example.aimatcher.repository.JobDescriptionRepository;
import com.example.aimatcher.repository.MatchResultRepository;
import com.example.aimatcher.repository.ResumeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 1 smoke test: the Spring context starts, the three entities map to real
 * tables, and Spring AI has wired up both a chat model and an embedding model.
 */
@SpringBootTest
@ActiveProfiles("test")
class ApplicationContextTest {

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private JobDescriptionRepository jobDescriptionRepository;

    @Autowired
    private MatchResultRepository matchResultRepository;

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Test
    @DisplayName("Spring AI provides both an LLM and an embedding model")
    void aiBeansAreWired() {
        assertThat(chatModel).isNotNull();
        assertThat(embeddingModel).isNotNull();
    }

    @Test
    @DisplayName("All three entities persist and read back with generated ids and timestamps")
    void entitiesPersist() {
        Resume resume = resumeRepository.save(Resume.builder()
                .fileName("sample.pdf")
                .extractedText("Developed backend applications using Java and Spring Boot.")
                .build());

        JobDescription job = jobDescriptionRepository.save(JobDescription.builder()
                .description("Looking for a Java Spring Boot developer with SQL experience.")
                .build());

        MatchResult result = matchResultRepository.save(MatchResult.builder()
                .resumeId(resume.getId())
                .jobDescriptionId(job.getId())
                .semanticScore(84.0)
                .skillScore(90.0)
                .keywordScore(70.0)
                .finalScore(82.0)
                .build());

        assertThat(resume.getId()).isNotNull();
        assertThat(resume.getCreatedAt()).isNotNull();
        assertThat(job.getId()).isNotNull();
        assertThat(result.getId()).isNotNull();

        assertThat(matchResultRepository.findById(result.getId()))
                .get()
                .satisfies(saved -> {
                    assertThat(saved.getResumeId()).isEqualTo(resume.getId());
                    assertThat(saved.getFinalScore()).isEqualTo(82.0);
                });
    }
}
