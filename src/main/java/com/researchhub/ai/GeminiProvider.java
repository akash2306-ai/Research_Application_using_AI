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

public class GeminiProvider implements AIProvider {
    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1/models/gemini-3.5-flash:generateContent";
    private final HttpClient httpClient;
    private final Gson gson;

    public GeminiProvider() {
        this.httpClient = HttpClient.newBuilder().build();
        this.gson = new Gson();
    }

    @Override
    public String getName() {
        return "Gemini";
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
            return callGemini(key, prompt, null, null);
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
                return callGemini(key, fullPrompt, null, null);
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
                return callGemini(key, prompt, base64Image, mimeType);
            } catch (Exception e) {
                return CompletableFuture.completedFuture(getName() + " Error encoding image: " + e.getMessage());
            }
        });
    }

    private CompletableFuture<String> callGemini(String key, String textPrompt, String base64Image, String mimeType) {
        try {
            JsonObject requestBody = new JsonObject();
            JsonArray contents = new JsonArray();
            JsonObject contentObj = new JsonObject();
            JsonArray parts = new JsonArray();

            // Add text part
            JsonObject textPart = new JsonObject();
            textPart.addProperty("text", textPrompt);
            parts.add(textPart);

            // Add image inline data if present
            if (base64Image != null) {
                JsonObject inlineDataPart = new JsonObject();
                JsonObject inlineData = new JsonObject();
                inlineData.addProperty("mimeType", mimeType);
                inlineData.addProperty("data", base64Image);
                inlineDataPart.add("inlineData", inlineData);
                parts.add(inlineDataPart);
            }

            contentObj.add("parts", parts);
            contents.add(contentObj);
            requestBody.add("contents", contents);

            String jsonPayload = gson.toJson(requestBody);
            String url = BASE_URL + "?key=" + key;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        if (response.statusCode() == 200) {
                            try {
                                JsonObject resObj = gson.fromJson(response.body(), JsonObject.class);
                                JsonArray candidates = resObj.getAsJsonArray("candidates");
                                if (candidates != null && candidates.size() > 0) {
                                    JsonObject content = candidates.get(0).getAsJsonObject().getAsJsonObject("content");
                                    JsonArray partsArr = content.getAsJsonArray("parts");
                                    if (partsArr != null && partsArr.size() > 0) {
                                        return partsArr.get(0).getAsJsonObject().get("text").getAsString();
                                    }
                                }
                                return getName() + " did not return text content.";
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

        try {
            // Test with a quick query
            JsonObject requestBody = new JsonObject();
            JsonArray contents = new JsonArray();
            JsonObject contentObj = new JsonObject();
            JsonArray parts = new JsonArray();
            JsonObject textPart = new JsonObject();
            textPart.addProperty("text", "ping");
            parts.add(textPart);
            contentObj.add("parts", parts);
            contents.add(contentObj);
            requestBody.add("contents", contents);

            String url = BASE_URL + "?key=" + apiKey;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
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
