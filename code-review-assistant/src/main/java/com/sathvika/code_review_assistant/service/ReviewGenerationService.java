package com.sathvika.code_review_assistant.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sathvika.code_review_assistant.dto.AIReviewOutput;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ReviewGenerationService {

    private static final Pattern JSON_BLOCK = Pattern.compile(
            "```(?:json)?\\s*\\n?(\\{[\\s\\S]*?\\})\\n?```", Pattern.MULTILINE);
    private static final Pattern JSON_OBJECT = Pattern.compile(
            "\\{[\\s\\S]*\\}", Pattern.DOTALL);

    private final ObjectMapper objectMapper;

    public ReviewGenerationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AIReviewOutput parseAndValidate(String rawResponse, String correlationId) {
        long startTime = System.currentTimeMillis();

        if (rawResponse == null || rawResponse.isBlank()) {
            log.warn("[{}] Empty AI response", correlationId);
            return AIReviewOutput.fallback("Empty response from AI model");
        }

        String json = extractJson(rawResponse);
        if (json == null) {
            log.warn("[{}] No JSON found in AI response - ResponseLength: {}", correlationId, rawResponse.length());
            log.debug("[{}] Raw AI response:\n{}", correlationId, rawResponse);
            return AIReviewOutput.fallback("Could not parse AI response as JSON");
        }

        try {
            AIReviewOutput review = objectMapper.readValue(json, AIReviewOutput.class);

            if (!review.isValid()) {
                log.warn("[{}] AI response missing required fields", correlationId);

                if (review.getIssues() != null && !review.getIssues().isEmpty()) {
                    log.info("[{}] Partial review with {} issues recovered", correlationId, review.getIssues().size());
                    if (review.getSummary() == null) {
                        review.setSummary("AI review generated with partial data");
                    }
                    if (review.getOverallScore() == null) {
                        review.setOverallScore(5.0);
                    }
                    return review;
                }

                return AIReviewOutput.fallback("AI response missing required fields (summary, overallScore)");
            }

            long duration = System.currentTimeMillis() - startTime;
            log.info("[{}] Review parsed - Issues: {}, Score: {}, Duration: {}ms",
                    correlationId,
                    review.hasIssues() ? review.getIssues().size() : 0,
                    review.getOverallScore(),
                    duration);
            return review;

        } catch (JsonProcessingException e) {
            log.warn("[{}] Failed to parse AI JSON response: {}", correlationId, e.getMessage());
            log.debug("[{}] Extracted JSON:\n{}", correlationId, json);
            return AIReviewOutput.fallback("Failed to parse AI response: " + e.getMessage());
        }
    }

    public AIReviewOutput parseRawResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) return null;

        String json = extractJson(rawResponse);
        if (json == null) return null;

        try {
            return objectMapper.readValue(json, AIReviewOutput.class);
        } catch (JsonProcessingException e) {
            log.debug("Failed to parse raw AI response: {}", e.getMessage());
            return null;
        }
    }

    public String formatReviewComment(AIReviewOutput review, String correlationId) {
        StringBuilder sb = new StringBuilder();

        sb.append("## 🤖 AI Code Review\n\n");
        sb.append("**Overall Score:** ").append(formatScore(review.getOverallScore())).append("/10\n\n");

        sb.append(review.getSummary()).append("\n\n");

        if (review.hasIssues()) {
            sb.append("### Issues Found (").append(review.getIssues().size()).append(")\n\n");

            java.util.Map<String, java.util.List<AIReviewOutput.ReviewIssue>> bySeverity =
                    review.getIssues().stream()
                            .collect(Collectors.groupingBy(
                                    i -> i.getSeverity() != null ? i.getSeverity() : "info",
                                    java.util.LinkedHashMap::new,
                                    Collectors.toList()));

            for (var entry : bySeverity.entrySet()) {
                String severityLabel = entry.getKey().toUpperCase();
                String emoji = switch (entry.getKey().toLowerCase()) {
                    case "critical" -> "🔴";
                    case "major" -> "🟠";
                    case "minor" -> "🟡";
                    default -> "⚪";
                };
                sb.append(emoji).append(" **").append(severityLabel).append("**\n\n");

                for (AIReviewOutput.ReviewIssue issue : entry.getValue()) {
                    sb.append("- **").append(issue.getFile()).append("**");
                    if (issue.getLine() != null && issue.getLine() > 0) {
                        sb.append(":").append(issue.getLine());
                    }
                    sb.append(" — ").append(issue.getMessage()).append("\n");
                    if (issue.getSuggestion() != null && !issue.getSuggestion().isBlank()) {
                        sb.append("  - *Suggestion:* ").append(issue.getSuggestion()).append("\n");
                    }
                    sb.append("\n");
                }
            }
        }

        if (review.getStrengths() != null && !review.getStrengths().isEmpty()) {
            sb.append("### ✅ Strengths\n\n");
            for (String strength : review.getStrengths()) {
                sb.append("- ").append(strength).append("\n");
            }
            sb.append("\n");
        }

        if (review.getConcerns() != null && !review.getConcerns().isEmpty()) {
            sb.append("### ⚠️ Concerns\n\n");
            for (String concern : review.getConcerns()) {
                sb.append("- ").append(concern).append("\n");
            }
            sb.append("\n");
        }

        sb.append("---\n");
        sb.append("> 🤖 *This review was generated by AI Code Review Assistant using local inference.*\n");

        return sb.toString();
    }

    private String extractJson(String rawResponse) {
        Matcher blockMatcher = JSON_BLOCK.matcher(rawResponse);
        if (blockMatcher.find()) {
            return blockMatcher.group(1).strip();
        }

        Matcher objectMatcher = JSON_OBJECT.matcher(rawResponse);
        if (objectMatcher.find()) {
            return objectMatcher.group().strip();
        }

        return null;
    }

    private String formatScore(Double score) {
        if (score == null) return "N/A";
        return String.format("%.1f", score);
    }
}
