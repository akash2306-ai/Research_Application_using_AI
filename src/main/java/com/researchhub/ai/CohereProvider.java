package com.researchhub.ai;

import com.google.gson.Gson;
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

public class CohereProvider implements AIProvider {
    private static final String API_URL = "https://api.cohere.com/v1/chat";
    private static final String DEFAULT_MODEL = "command-a-plus-05-2026";
    private final HttpClient httpClient;
    private final Gson gson;

    public CohereProvider() {
        this.httpClient = HttpClient.newBuilder().build();
        this.gson = new Gson();
    }

    @Override
    public String getName() {
        return "Cohere";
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
            return callCohere(key, prompt);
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
                return callCohere(key, fullPrompt);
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
            // Cohere chat model doesn't support vision/images natively
            return callCohere(key, "[Image Uploaded - Cohere provider does not support images natively. Analyzing prompt only] " + prompt);
        });
    }

    private CompletableFuture<String> callCohere(String key, String textPrompt) {
        try {
            JsonObject requestBody = new JsonObject();
            requestBody.addProperty("model", DEFAULT_MODEL);
            requestBody.addProperty("message", textPrompt);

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
                                if (resObj.has("text")) {
                                    return resObj.get("text").getAsString();
                                }
                                return getName() + " returned empty text content.";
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
            requestBody.addProperty("message", "ping");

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
