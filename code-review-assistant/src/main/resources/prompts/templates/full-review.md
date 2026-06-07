{{systemPrompt}}

## Context
- Repository: {{repository}}
- Pull Request: #{{prNumber}}
- Branch: `{{branch}}`

{{#if hasSimilarPatterns}}
## Similar Issues from Historical Reviews
The following similar patterns were found in previous reviews:

{{similarPatterns}}
{{/if}}

## Code Changes

{{changes}}

## Instructions
Review the code changes above and provide structured feedback.

Rules:
1. Focus only on the changed lines (added/modified)
2. Do not comment on unchanged code unless directly relevant
3. Each issue must reference the specific file and line number
4. Provide a concrete code suggestion for each issue
5. Be concise — prioritize meaningful issues over nitpicks

## Output Format
Respond with valid JSON only:

{
  "summary": "string",
  "overallScore": number,
  "strengths": ["string"],
  "concerns": ["string"],
  "issues": [
    {
      "severity": "critical|major|minor|info",
      "category": "bug|security|performance|style|best_practice|documentation",
      "file": "string",
      "line": number,
      "message": "string",
      "suggestion": "string",
      "confidence": number
    }
  ]
}

Do not include markdown code fences or any text outside the JSON object.
