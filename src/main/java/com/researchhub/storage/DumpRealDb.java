package com.researchhub.storage;

import com.researchhub.chat.Chat;
import com.researchhub.chat.Message;
import com.researchhub.security.EncryptionUtils;

import java.io.File;
import java.util.List;

public class DumpRealDb {
    public static void main(String[] args) {
        try {
            String userHome = System.getProperty("user.home");
            File appDataDir = new File(userHome, ".researchhub");
            String appDataPath = appDataDir.getAbsolutePath();

            System.out.println("=== INITIALIZING DIAGNOSTICS ===");
            System.out.println("Path: " + appDataPath);

            EncryptionUtils.initialize(appDataPath);
            DatabaseManager.initialize(appDataPath);

            System.out.println("\n=== USER PROFILE ===");
            System.out.println("Email: " + DatabaseManager.getUserEmail());

            System.out.println("\n=== AI ACCOUNTS IN DATABASE ===");
            var accounts = DatabaseManager.getAllAIAccounts();
            if (accounts.isEmpty()) {
                System.out.println("No accounts found in DB.");
            } else {
                for (var acc : accounts) {
                    String key = acc.getApiKey();
                    System.out.println("Provider: " + acc.getProviderName());
                    System.out.println("  Status: " + acc.getStatus());
                    System.out.println("  Key Length: " + (key != null ? key.length() : 0));
                    System.out.println("  Key Preview: " + (key != null && key.length() > 6 ? key.substring(0, 6) + "..." : "empty"));
                }
            }

            System.out.println("\n=== RECENT MESSAGES ===");
            List<Chat> chats = DatabaseManager.getChats();
            if (chats.isEmpty()) {
                System.out.println("No chats found.");
            } else {
                Chat lastChat = chats.get(0);
                System.out.println("Chat Title: " + lastChat.getTitle() + " (ID: " + lastChat.getId() + ")");
                List<Message> messages = DatabaseManager.getMessages(lastChat.getId());
                for (Message msg : messages) {
                    System.out.println("----------------------------------------");
                    System.out.println("Sender: " + msg.getSender());
                    System.out.println("Content:\n" + msg.getContent());
                }
            }
            System.out.println("=========================================");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
