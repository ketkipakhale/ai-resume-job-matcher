package com.example.aimatcher.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger / OpenAPI metadata.
 *
 * The description doubles as the honest description of what this tool is and is not.
 * Anyone reading the API docs should understand that the score is computed here in Java,
 * and that it is not an ATS score.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI aiMatcherOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI Resume & Job Description Matcher API")
                        .version("0.0.1")
                        .description("""
                                Compares a resume against a job description and produces an
                                explainable match report.

                                How the work is divided:

                                * The LLM reads unstructured text. It extracts required skills,
                                  preferred skills, technologies, tools, testing skills, and
                                  keywords from a job description; extracts the skills a resume
                                  claims; writes recommendations; and generates interview questions.
                                * The embedding model turns the resume and the job description
                                  into vectors so they can be compared by meaning rather than by
                                  shared wording.
                                * Java does everything else: PDF text extraction, cosine
                                  similarity, skill normalisation and comparison, keyword
                                  matching, and the weighted final score.

                                The AI is never asked to grade a candidate. The final score is:

                                    50% semantic similarity
                                  + 30% required skill match
                                  + 20% keyword match

                                Every response from POST /api/match includes the full arithmetic
                                behind its score.

                                This is an AI Job Match Score. It is not an ATS score and makes no
                                claim about what any particular employer's screening software
                                would do.

                                Typical flow:
                                  1. POST /api/resume/upload    - upload the resume PDF
                                  2. POST /api/job/analyze      - paste the job description
                                  3. POST /api/match            - calculate the score
                                  4. POST /api/match/recommendations
                                  5. POST /api/interview/questions
                                """)
                        .contact(new Contact().name("AI Resume & Job Matcher"))
                        .license(new License().name("MIT")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local development")));
    }
}
