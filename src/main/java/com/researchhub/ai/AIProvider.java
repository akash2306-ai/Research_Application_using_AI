package com.researchhub.ai;

import java.io.File;
import java.util.concurrent.CompletableFuture;

public interface AIProvider {
    String getName();
    CompletableFuture<String> sendPrompt(String prompt, String researchMode);
    CompletableFuture<String> uploadFile(File file, String prompt, String researchMode);
    CompletableFuture<String> uploadImage(File image, String prompt, String researchMode);
    
    // Checks status of the account using the stored API key (either checks quota, makes a test ping, or uses local metadata)
    CompletableFuture<AIAccount> checkAccountStatus(String apiKey);
}
