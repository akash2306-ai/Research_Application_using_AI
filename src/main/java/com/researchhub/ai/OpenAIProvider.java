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

public class OpenAIProvider implements AIProvider {
    private static final String API_URL = "https://api.openai.com/v1/chat/completions";
    private static final String DEFAULT_MODEL = "gpt-4o-mini";
    private final HttpClient httpClient;
    private final Gson gson;

    public OpenAIProvider() {
        this.httpClient = HttpClient.newBuilder().build();
        this.gson = new Gson();
    }

    @Override
    public String getName() {
        return "OpenAI";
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
            return callOpenAI(key, prompt, null, null);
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
                return callOpenAI(key, fullPrompt, null, null);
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
                return callOpenAI(key, prompt, base64Image, mimeType);
            } catch (Exception e) {
                return CompletableFuture.completedFuture(getName() + " Error encoding image: " + e.getMessage());
            }
        });
    }

    private CompletableFuture<String> callOpenAI(String key, String textPrompt, String base64Image, String mimeType) {
        try {
            JsonObject requestBody = new JsonObject();
            requestBody.addProperty("model", DEFAULT_MODEL);

            JsonArray messages = new JsonArray();
            JsonObject userMessage = new JsonObject();
            userMessage.addProperty("role", "user");

            JsonArray contentArray = new JsonArray();
            JsonObject textPart = new JsonObject();
            textPart.addProperty("type", "text");
            textPart.addProperty("text", textPrompt);
            contentArray.add(textPart);

            if (base64Image != null) {
                JsonObject imagePart = new JsonObject();
                imagePart.addProperty("type", "image_url");
                JsonObject imageUrl = new JsonObject();
                imageUrl.addProperty("url", "data:" + mimeType + ";base64," + base64Image);
                imagePart.add("image_url", imageUrl);
                contentArray.add(imagePart);
            }

            userMessage.add("content", contentArray);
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
                                // Log token usage
                                JsonObject usage = resObj.getAsJsonObject("usage");
                                if (usage != null) {
                                    int promptTokens = usage.get("prompt_tokens").getAsInt();
                                    int completionTokens = usage.get("completion_tokens").getAsInt();
                                    DatabaseManager.logUsage(getName(), promptTokens, completionTokens);
                                }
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
            AIAccount invalidAccount = new AIAccount(0, getName(), "", "Expired", 0, "N/A", "");
            return CompletableFuture.completedFuture(invalidAccount);
        }

        // Test credentials with a minimal prompt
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
                            status = "Paid"; // Verified successfully
                        }
                        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                        return new AIAccount(0, getName(), apiKey, status, -1.0, "N/A", now);
                    }).exceptionally(ex -> new AIAccount(0, getName(), apiKey, "Expired", 0.0, "N/A", ""));
        } catch (Exception e) {
            return CompletableFuture.completedFuture(new AIAccount(0, getName(), apiKey, "Expired", 0.0, "N/A", ""));
        }
    }
}
