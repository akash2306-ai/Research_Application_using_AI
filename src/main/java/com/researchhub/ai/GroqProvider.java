package com.researchhub.ai;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.researchhub.storage.DatabaseManager;
import com.researchhub.uploads.FileParser;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;

public class GroqProvider implements AIProvider {
    private static final String API_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String DEFAULT_MODEL = "llama-3.3-70b-versatile";
    private final HttpClient httpClient;
    private final Gson gson;

    public GroqProvider() {
        this.httpClient = HttpClient.newBuilder().build();
        this.gson = new Gson();
    }

    @Override
    public String getName() {
        return "Groq";
    }

    private CompletableFuture<String> getApiKey() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                AIAccount acc = DatabaseManager.getAIAccount(getName());
                return (acc != null) ? acc.getApiKey() : "";
            } catch (Exception e) {
                return "";
            }
        });
    }

    @Override
    public CompletableFuture<String> sendPrompt(String prompt, String researchMode) {
        return getApiKey().thenCompose(key -> {
            if (key == null || key.isBlank()) {
                return CompletableFuture.completedFuture(getName() + " Error: API Key not configured.");
            }
            return callGroq(key, prompt);
        });
    }

    @Override
    public CompletableFuture<String> uploadFile(File file, String prompt, String researchMode) {
        return getApiKey().thenCompose(key -> {
            if (key == null || key.isBlank()) {
                return CompletableFuture.completedFuture(getName() + " Error: API Key not configured.");
            }
            try {
                String fileText = FileParser.extractText(file);
                String fullPrompt = "Uploaded File Content:\n---\n" + fileText + "\n---\nPrompt: " + prompt;
                return callGroq(key, fullPrompt);
            } catch (Exception e) {
                return CompletableFuture.completedFuture(getName() + " Error reading file: " + e.getMessage());
            }
        });
    }

    @Override
    public CompletableFuture<String> uploadImage(File image, String prompt, String researchMode) {
        return getApiKey().thenCompose(key -> {
            if (key == null || key.isBlank()) {
                return CompletableFuture.completedFuture(getName() + " Error: API Key not configured.");
            }
            // Standard text Llama models on Groq do not support vision in typical endpoints.
            return callGroq(key, "[Image Uploaded - Groq text-only model in use. Analyzing prompt text only] " + prompt);
        });
    }

    private CompletableFuture<String> callGroq(String key, String textPrompt) {
        try {
            JsonObject requestBody = new JsonObject();
            requestBody.addProperty("model", DEFAULT_MODEL);

            JsonArray messages = new JsonArray();
            JsonObject userMessage = new JsonObject();
            userMessage.addProperty("role", "user");
            userMessage.addProperty("content", textPrompt);
            messages.add(userMessage);
            requestBody.add("messages", messages);

            String jsonPayload = gson.toJson(requestBody);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + key)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        if (response.statusCode() == 200) {
                            try {
                                JsonObject resObj = gson.fromJson(response.body(), JsonObject.class);
                                return resObj.getAsJsonArray("choices")
                                        .get(0).getAsJsonObject()
                                        .getAsJsonObject("message")
                                        .get("content").getAsString();
                            } catch (Exception e) {
                                return getName() + " Error parsing response: " + e.getMessage();
                            }
                        } else {
                            return getName() + " API Error: Received HTTP " + response.statusCode() + "\n" + response.body();
                        }
                    }).exceptionally(ex -> getName() + " Connection Error: " + ex.getMessage());

        } catch (Exception e) {
            return CompletableFuture.completedFuture(getName() + " Request Error: " + e.getMessage());
        }
    }

    @Override
    public CompletableFuture<AIAccount> checkAccountStatus(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return CompletableFuture.completedFuture(new AIAccount(0, getName(), "", "Expired", 0, "N/A", ""));
        }

        try {
            JsonObject requestBody = new JsonObject();
            requestBody.addProperty("model", DEFAULT_MODEL);
            requestBody.addProperty("max_tokens", 5);

            JsonArray messages = new JsonArray();
            JsonObject msg = new JsonObject();
            msg.addProperty("role", "user");
            msg.addProperty("content", "ping");
            messages.add(msg);
            requestBody.add("messages", messages);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(requestBody)))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        String status = "Expired";
                        if (response.statusCode() == 200) {
                            status = "Paid";
                        }
                        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                        return new AIAccount(0, getName(), apiKey, status, -1.0, "N/A", now);
                    }).exceptionally(ex -> new AIAccount(0, getName(), apiKey, "Expired", 0.0, "N/A", ""));
        } catch (Exception e) {
            return CompletableFuture.completedFuture(new AIAccount(0, getName(), apiKey, "Expired", 0.0, "N/A", ""));
        }
    }
}
