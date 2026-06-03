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

public class ClaudeProvider implements AIProvider {
    private static final String API_URL = "https://api.anthropic.com/v1/messages";
    private static final String DEFAULT_MODEL = "claude-3-5-sonnet-20240620";
    private final HttpClient httpClient;
    private final Gson gson;

    public ClaudeProvider() {
        this.httpClient = HttpClient.newBuilder().build();
        this.gson = new Gson();
    }

    @Override
    public String getName() {
        return "Claude";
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
            return callClaude(key, prompt, null, null);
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
                return callClaude(key, fullPrompt, null, null);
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
            try {
                String base64Image = FileParser.encodeImageToBase64(image);
                String mimeType = FileParser.getMimeType(image);
                return callClaude(key, prompt, base64Image, mimeType);
            } catch (Exception e) {
                return CompletableFuture.completedFuture(getName() + " Error encoding image: " + e.getMessage());
            }
        });
    }

    private CompletableFuture<String> callClaude(String key, String textPrompt, String base64Image, String mimeType) {
        try {
            JsonObject requestBody = new JsonObject();
            requestBody.addProperty("model", DEFAULT_MODEL);
            requestBody.addProperty("max_tokens", 2048);

            JsonArray messages = new JsonArray();
            JsonObject userMsg = new JsonObject();
            userMsg.addProperty("role", "user");

            JsonArray contentArray = new JsonArray();

            if (base64Image != null) {
                JsonObject imagePart = new JsonObject();
                imagePart.addProperty("type", "image");
                JsonObject source = new JsonObject();
                source.addProperty("type", "base64");
                source.addProperty("media_type", mimeType);
                source.addProperty("data", base64Image);
                imagePart.add("source", source);
                contentArray.add(imagePart);
            }

            JsonObject textPart = new JsonObject();
            textPart.addProperty("type", "text");
            textPart.addProperty("text", textPrompt);
            contentArray.add(textPart);

            userMsg.add("content", contentArray);
            messages.add(userMsg);
            requestBody.add("messages", messages);

            String jsonPayload = gson.toJson(requestBody);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .header("x-api-key", key)
                    .header("anthropic-version", "2023-06-01")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        if (response.statusCode() == 200) {
                            try {
                                JsonObject resObj = gson.fromJson(response.body(), JsonObject.class);
                                JsonArray contentArr = resObj.getAsJsonArray("content");
                                if (contentArr != null && contentArr.size() > 0) {
                                    return contentArr.get(0).getAsJsonObject().get("text").getAsString();
                                }
                                return getName() + " returned empty content.";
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
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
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
