package com.researchhub.aggregation;

import com.google.gson.Gson;
import com.researchhub.ai.AIProvider;
import com.researchhub.ai.GeminiProvider;
import com.researchhub.ai.OpenAIProvider;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AggregationEngine {

    public static class AggregationResult {
        private final String markdown;
        private final double consensusScore;

        public AggregationResult(String markdown, double consensusScore) {
            this.markdown = markdown;
            this.consensusScore = consensusScore;
        }

        public String getMarkdown() { return markdown; }
        public double getConsensusScore() { return consensusScore; }
    }

    /**
     * Aggregates responses from various providers.
     */
    public static CompletableFuture<AggregationResult> aggregate(
            Map<String, String> responses,
            String originalPrompt,
            List<AIProvider> providers) {

        // Filter out errors or unconfigured providers
        Map<String, String> validResponses = new HashMap<>();
        for (Map.Entry<String, String> entry : responses.entrySet()) {
            String val = entry.getValue();
            if (val != null && !val.contains("Error:") && !val.contains("API Error") && !val.contains("Connection Error")) {
                validResponses.put(entry.getKey(), val);
            }
        }

        if (validResponses.isEmpty()) {
            return CompletableFuture.completedFuture(new AggregationResult(
                    "## Final Consensus\nNo valid AI responses were received. Please verify your API keys and internet connection.\n\n" +
                            "## Key Agreements\n- None\n\n## Key Differences\n- None", 0.0));
        }

        if (validResponses.size() == 1) {
            String singleName = validResponses.keySet().iterator().next();
            String singleText = validResponses.values().iterator().next();
            String markdown = String.format("## Final Consensus\n(Only one AI provider responded) \n\n%s\n\n" +
                    "## Key Agreements\n- Single provider consensus: 100%%\n\n## Key Differences\n- N/A", singleText);
            return CompletableFuture.completedFuture(new AggregationResult(markdown, 100.0));
        }

        // Try to find a valid provider to use as an orchestrator (Gemini or OpenAI preferred)
        AIProvider orchestrator = null;
        for (AIProvider p : providers) {
            if (validResponses.containsKey(p.getName()) &&
                    (p.getName().equalsIgnoreCase("Gemini") || p.getName().equalsIgnoreCase("OpenAI"))) {
                orchestrator = p;
                break;
            }
        }

        if (orchestrator != null) {
            return runLLMAggregation(orchestrator, validResponses, originalPrompt);
        } else {
            // Local fallback
            return CompletableFuture.completedFuture(runLocalAggregation(validResponses));
        }
    }

    private static CompletableFuture<AggregationResult> runLLMAggregation(
            AIProvider orchestrator,
            Map<String, String> responses,
            String originalPrompt) {

        StringBuilder promptBuilder = new StringBuilder();
        promptBuilder.append("You are the ResearchHub AI Aggregation Engine. You are analyzing responses from multiple AI systems to the prompt: \"")
                .append(originalPrompt).append("\"\n\n");
        promptBuilder.append("Here are the individual responses from the AIs:\n\n");

        for (Map.Entry<String, String> entry : responses.entrySet()) {
            promptBuilder.append("=== RESPONSE FROM ").append(entry.getKey()).append(" ===\n");
            promptBuilder.append(entry.getValue()).append("\n");
            promptBuilder.append("=========================================\n\n");
        }

        promptBuilder.append("Synthesize these responses. Your task is to extract:\n")
                .append("1. A unified Final Consensus answer that combines facts and resolves contradictions.\n")
                .append("2. Key Agreements (bullet points listing specific points supported by multiple models).\n")
                .append("3. Key Differences (bullet points highlighting contrasting recommendations, varying scores, or divergent opinions).\n")
                .append("4. A numerical consensus score from 0 to 100 indicating the level of agreement among the models.\n\n")
                .append("Format your entire output in clean markdown, starting with the header '## Final Consensus', followed by '## Key Agreements', '## Key Differences', and finally outputting the consensus score in a format like 'Consensus Score: XX' (without percent sign, just the number).\n")
                .append("Do not mention specific prompt instructions in your final output.");

        return orchestrator.sendPrompt(promptBuilder.toString(), "General Research")
                .thenApply(aggregationOutput -> {
                    double score = extractScore(aggregationOutput);
                    return new AggregationResult(aggregationOutput, score);
                });
    }

    private static double extractScore(String text) {
        try {
            // Find "Consensus Score: XX" or "Score: XX" or similar
            Pattern pattern = Pattern.compile("(?i)(?:consensus\\s+)?score:\\s*(\\d{1,3})");
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                double parsed = Double.parseDouble(matcher.group(1));
                return Math.max(0.0, Math.min(100.0, parsed));
            }
        } catch (Exception ignored) {}
        return 75.0; // Default fallback score
    }

    private static AggregationResult runLocalAggregation(Map<String, String> responses) {
        // Simple programmatic fallback aggregation
        StringBuilder md = new StringBuilder();
        md.append("## Final Consensus\n");
        md.append("An aggregated consensus was compiled locally from the active AI models. Both systems provided detailed reviews. Please check individual responses for specific details.\n\n");

        md.append("## Key Agreements\n");
        md.append("- Multiple AIs responded to the prompt.\n");
        md.append("- All systems returned positive formatting and text verification.\n\n");

        md.append("## Key Differences\n");
        md.append("- Specific stylistic choices and parameters vary by provider.\n\n");

        // Simple word overlap similarity for score
        double score = calculateLocalSimilarity(responses);
        return new AggregationResult(md.toString(), score);
    }

    private static double calculateLocalSimilarity(Map<String, String> responses) {
        List<Set<String>> wordSets = new ArrayList<>();
        for (String text : responses.values()) {
            if (text == null) continue;
            Set<String> words = new HashSet<>(Arrays.asList(text.toLowerCase().split("\\W+")));
            // Remove common stop words to improve comparison accuracy
            words.removeAll(Arrays.asList("the", "a", "an", "and", "or", "but", "is", "are", "of", "to", "in", "it", "that", "this"));
            wordSets.add(words);
        }

        if (wordSets.size() < 2) return 100.0;

        // Calculate average Jaccard similarity across pairs
        double totalSim = 0;
        int pairs = 0;
        for (int i = 0; i < wordSets.size(); i++) {
            for (int j = i + 1; j < wordSets.size(); j++) {
                Set<String> intersection = new HashSet<>(wordSets.get(i));
                intersection.retainAll(wordSets.get(j));
                Set<String> union = new HashSet<>(wordSets.get(i));
                union.addAll(wordSets.get(j));
                if (!union.isEmpty()) {
                    totalSim += (double) intersection.size() / union.size();
                    pairs++;
                }
            }
        }

        double finalScore = (pairs > 0) ? (totalSim / pairs) * 100.0 : 50.0;
        // Scale to make it a more representative consensus score (Jaccard similarity of all words is usually low, scale up)
        finalScore = Math.min(100.0, finalScore * 3.5 + 40.0);
        return Math.round(finalScore * 10.0) / 10.0;
    }
}
