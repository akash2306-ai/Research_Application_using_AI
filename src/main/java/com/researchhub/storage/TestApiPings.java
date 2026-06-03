package com.researchhub.storage;

import com.researchhub.ai.AIProvider;
import com.researchhub.ai.GeminiProvider;
import com.researchhub.ai.GroqProvider;
import com.researchhub.ai.CohereProvider;
import com.researchhub.security.EncryptionUtils;

import java.io.File;

public class TestApiPings {
    public static void main(String[] args) {
        try {
            String userHome = System.getProperty("user.home");
            File appDataDir = new File(userHome, ".researchhub");
            String appDataPath = appDataDir.getAbsolutePath();

            EncryptionUtils.initialize(appDataPath);
            DatabaseManager.initialize(appDataPath);

            System.out.println("=== API PING DIAGNOSTICS ===");

            AIProvider gemini = new GeminiProvider();
            AIProvider groq = new GroqProvider();
            AIProvider cohere = new CohereProvider();

            System.out.println("\nTesting Gemini...");
            String geminiRes = gemini.sendPrompt("Say 'Gemini OK'", "General Research").join();
            System.out.println("Gemini Response:\n" + geminiRes);

            System.out.println("\nTesting Groq...");
            String groqRes = groq.sendPrompt("Say 'Groq OK'", "General Research").join();
            System.out.println("Groq Response:\n" + groqRes);

            System.out.println("\nTesting Cohere...");
            String cohereRes = cohere.sendPrompt("Say 'Cohere OK'", "General Research").join();
            System.out.println("Cohere Response:\n" + cohereRes);

            System.out.println("============================");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
