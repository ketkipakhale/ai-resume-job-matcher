package com.example.aimatcher.controller;

import com.example.aimatcher.dto.request.InterviewQuestionsRequest;
import com.example.aimatcher.dto.response.ApiError;
import com.example.aimatcher.dto.response.InterviewQuestionsResponse;
import com.example.aimatcher.service.InterviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/interview")
@RequiredArgsConstructor
@Tag(name = "Interview", description = "Generate interview questions from a job description")
public class InterviewController {

    private final InterviewService interviewService;

    @Operation(
            summary = "Generate interview questions",
            description = "Uses the LLM to generate 5 technical, 3 scenario, and 2 HR questions "
                    + "based on the technologies and responsibilities the job description actually "
                    + "names. Each question carries a difficulty of EASY, MEDIUM, or HARD. "
                    + "If the model returns fewer than requested, fewer are returned; the list is "
                    + "never padded with invented questions."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Questions generated",
                    content = @Content(schema = @Schema(implementation = InterviewQuestionsResponse.class))),
            @ApiResponse(responseCode = "400", description = "jobDescriptionId missing or invalid",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such job description",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "502", description = "AI service failed or returned an unparsable response",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping(value = "/questions",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<InterviewQuestionsResponse> questions(
            @Valid @RequestBody InterviewQuestionsRequest request) {
        return ResponseEntity.ok(interviewService.generateQuestions(request));
    }
}
