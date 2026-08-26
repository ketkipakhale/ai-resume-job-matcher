package com.example.aimatcher.ai;

import java.util.List;

/**
 * The structure the LLM is asked to return when extracting skills from a resume.
 */
public record ResumeSkills(
        List<String> skills
) {
}
