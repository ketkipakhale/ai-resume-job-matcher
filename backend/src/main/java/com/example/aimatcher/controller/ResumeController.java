package com.example.aimatcher.controller;

import com.example.aimatcher.dto.response.ApiError;
import com.example.aimatcher.dto.response.ResumeUploadResponse;
import com.example.aimatcher.service.ResumeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/resume")
@RequiredArgsConstructor
@Tag(name = "Resume", description = "Upload a resume PDF and extract its text")
public class ResumeController {

    private final ResumeService resumeService;

    @Operation(
            summary = "Upload a resume PDF",
            description = "Accepts a PDF file, extracts its text with Apache PDFBox, stores it, "
                    + "and returns the generated resume id together with the extracted text. "
                    + "The text is returned exactly as it appears in the PDF."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Resume uploaded and parsed",
                    content = @Content(schema = @Schema(implementation = ResumeUploadResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing file, non-PDF, corrupt, "
                    + "password protected, or no extractable text",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "413", description = "File exceeds the 5MB limit",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeUploadResponse> upload(
            @RequestParam("file") MultipartFile file) {

        ResumeUploadResponse response = resumeService.uploadResume(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
