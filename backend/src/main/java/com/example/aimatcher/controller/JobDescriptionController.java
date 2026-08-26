package com.example.aimatcher.controller;

import com.example.aimatcher.dto.request.JobAnalyzeRequest;
import com.example.aimatcher.dto.response.ApiError;
import com.example.aimatcher.dto.response.JobAnalysisResponse;
import com.example.aimatcher.service.JobDescriptionService;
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
@RequestMapping("/api/job")
@RequiredArgsConstructor
@Tag(name = "Job Description", description = "Analyse a job description with the LLM")
public class JobDescriptionController {

    private final JobDescriptionService jobDescriptionService;

    @Operation(
            summary = "Analyse a job description",
            description = "Stores the pasted job description and uses the LLM to extract required "
                    + "skills, preferred skills, technologies, tools, testing skills, and important "
                    + "keywords as structured JSON. Only items present in the text are returned, "
                    + "and the model is never asked to score anything."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Job description analysed",
                    content = @Content(schema = @Schema(implementation = JobAnalysisResponse.class))),
            @ApiResponse(responseCode = "400", description = "Description missing or outside the length limits",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "502", description = "AI service failed or returned an unparsable response",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping(value = "/analyze",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JobAnalysisResponse> analyze(@Valid @RequestBody JobAnalyzeRequest request) {
        return ResponseEntity.ok(jobDescriptionService.analyse(request));
    }
}
