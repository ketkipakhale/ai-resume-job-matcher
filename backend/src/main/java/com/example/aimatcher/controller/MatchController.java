package com.example.aimatcher.controller;

import com.example.aimatcher.dto.request.MatchRequest;
import com.example.aimatcher.dto.response.ApiError;
import com.example.aimatcher.dto.response.MatchResponse;
import com.example.aimatcher.dto.response.MatchSummaryResponse;
import com.example.aimatcher.dto.response.RecommendationsResponse;
import com.example.aimatcher.service.MatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/match")
@RequiredArgsConstructor
@Tag(name = "Match", description = "Compare a resume against a job description")
public class MatchController {

    private final MatchService matchService;

    @Operation(
            summary = "Calculate the AI Job Match Score",
            description = "Analyses the job description and the resume with the LLM, embeds both "
                    + "documents, then calculates the score in Java as "
                    + "50% semantic similarity + 30% required skill match + 20% keyword match. "
                    + "The response includes the full arithmetic behind the score. "
                    + "This is an AI Job Match Score and is not an ATS score."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Match calculated and stored",
                    content = @Content(schema = @Schema(implementation = MatchResponse.class))),
            @ApiResponse(responseCode = "400", description = "resumeId or jobDescriptionId missing or invalid",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such resume or job description",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "502", description = "AI service failed or returned an unparsable response",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MatchResponse> match(@Valid @RequestBody MatchRequest request) {
        return ResponseEntity.ok(matchService.match(request));
    }

    @Operation(
            summary = "Generate resume recommendations",
            description = "Uses the LLM to suggest 3 to 5 concrete improvements, given the skill "
                    + "and keyword analysis. Each recommendation is typed: HIGHLIGHT_EXISTING for "
                    + "skills the resume already evidences, and SKILL_TO_LEARN for skills the "
                    + "candidate would need to acquire. The advice never suggests claiming a skill "
                    + "the candidate does not have."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recommendations generated",
                    content = @Content(schema = @Schema(implementation = RecommendationsResponse.class))),
            @ApiResponse(responseCode = "400", description = "resumeId or jobDescriptionId missing or invalid",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No such resume or job description",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "502", description = "AI service failed or returned an unparsable response",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping(value = "/recommendations",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RecommendationsResponse> recommendations(
            @Valid @RequestBody MatchRequest request) {
        return ResponseEntity.ok(matchService.recommendations(request));
    }

    @Operation(
            summary = "Retrieve a stored match result",
            description = "Returns the four scores recorded for a previous match. The skill and "
                    + "keyword lists are not stored, so they are not included here."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Match found",
                    content = @Content(schema = @Schema(implementation = MatchSummaryResponse.class))),
            @ApiResponse(responseCode = "404", description = "No match result with that id",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MatchSummaryResponse> getMatch(
            @Parameter(description = "Match result id", example = "1")
            @PathVariable Long id) {
        return ResponseEntity.ok(matchService.getMatch(id));
    }
}
