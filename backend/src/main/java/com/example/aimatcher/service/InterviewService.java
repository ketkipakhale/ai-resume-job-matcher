package com.example.aimatcher.service;

import com.example.aimatcher.ai.InterviewQuestionSet;
import com.example.aimatcher.ai.LlmAnalysisService;
import com.example.aimatcher.dto.request.InterviewQuestionsRequest;
import com.example.aimatcher.dto.response.InterviewQuestionDto;
import com.example.aimatcher.dto.response.InterviewQuestionsResponse;
import com.example.aimatcher.entity.JobDescription;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Generates interview questions for a stored job description.
 *
 * Purely a pass through to the LLM plus mapping: there is no scoring here, so there is
 * nothing for Java to decide beyond validating the input and shaping the response.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewService {

    private final JobDescriptionService jobDescriptionService;
    private final LlmAnalysisService llmAnalysisService;

    @Transactional(readOnly = true)
    public InterviewQuestionsResponse generateQuestions(InterviewQuestionsRequest request) {
        JobDescription job =
                jobDescriptionService.getJobDescriptionOrThrow(request.jobDescriptionId());

        InterviewQuestionSet questions =
                llmAnalysisService.generateInterviewQuestions(job.getDescription());

        log.info("Generated interview questions for job description id={}", job.getId());

        return new InterviewQuestionsResponse(
                job.getId(),
                toDtos(questions.technical()),
                toDtos(questions.scenario()),
                toDtos(questions.hr()));
    }

    private List<InterviewQuestionDto> toDtos(List<InterviewQuestionSet.Item> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .map(item -> new InterviewQuestionDto(item.question(), item.difficulty()))
                .toList();
    }
}
