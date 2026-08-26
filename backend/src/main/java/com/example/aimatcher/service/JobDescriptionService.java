package com.example.aimatcher.service;

import com.example.aimatcher.ai.JobAnalysis;
import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.dto.request.JobAnalyzeRequest;
import com.example.aimatcher.dto.response.JobAnalysisResponse;
import com.example.aimatcher.entity.JobDescription;
import com.example.aimatcher.exception.ResourceNotFoundException;
import com.example.aimatcher.repository.JobDescriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobDescriptionService {

    private final JobDescriptionRepository jobDescriptionRepository;
    private final LlmAnalysisService llmAnalysisService;

    /**
     * Stores the job description, then asks the LLM to break it into structured parts.
     *
     * The description is saved before the AI call so that a transient AI outage does not
     * discard the text that was pasted.
     */
    @Transactional
    public JobAnalysisResponse analyse(JobAnalyzeRequest request) {
        JobDescription saved = jobDescriptionRepository.save(JobDescription.builder()
                .description(request.description().trim())
                .build());

        JobAnalysis analysis = llmAnalysisService.analyseJobDescription(saved.getDescription());

        log.info("Analysed job description id={}", saved.getId());

        return new JobAnalysisResponse(
                saved.getId(),
                analysis.requiredSkills(),
                analysis.preferredSkills(),
                analysis.technologies(),
                analysis.tools(),
                analysis.testingSkills(),
                analysis.keywords());
    }

    @Transactional(readOnly = true)
    public JobDescription getJobDescriptionOrThrow(Long id) {
        return jobDescriptionRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Job description", id));
    }
}
