package com.researchhub.ui;

import com.researchhub.aggregation.AggregationEngine;
import com.researchhub.ai.*;
import com.researchhub.audio.AudioService;
import com.researchhub.chat.Chat;
import com.researchhub.storage.DatabaseManager;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainController {
    private final Stage primaryStage;
    private SidebarView sidebarView;
    private ChatAreaView chatAreaView;
    private DashboardView dashboardView;

    private final List<AIProvider> providers;
    private final AudioService audioService;
    private final ExecutorService executorService;
    private Chat selectedChat;
    private File tempAudioFile;

    public MainController(Stage primaryStage) {
        this.primaryStage = primaryStage;
        this.audioService = new AudioService();
        this.executorService = Executors.newFixedThreadPool(10);

        // Instantiate top 5 AI providers
        this.providers = Arrays.asList(
                new GeminiProvider(),
                new OpenAIProvider(),
                new ClaudeProvider(),
                new CohereProvider(),
                new GroqProvider()
        );
    }

    public void setViews(SidebarView sidebarView, ChatAreaView chatAreaView, DashboardView dashboardView) {
        this.sidebarView = sidebarView;
        this.chatAreaView = chatAreaView;
        this.dashboardView = dashboardView;
    }

    public List<AIProvider> getProviders() {
        return providers;
    }

    public void refreshChatList() {
        if (sidebarView != null) sidebarView.loadChats();
    }

    public void selectChat(Chat chat) {
        this.selectedChat = chat;
        if (chatAreaView != null) {
            chatAreaView.setChat(chat);
        }
    }

    public void clearWorkspaceIfDeleted(int chatId) {
        if (selectedChat != null && selectedChat.getId() == chatId) {
            selectedChat = null;
            if (chatAreaView != null) {
                chatAreaView.setChat(null);
            }
        }
    }

    /**
     * Spawns parallel asynchronous AI requests for a prompt and optional file attachments.
     */
    public CompletableFuture<Void> submitPrompt(String prompt, List<File> files) {
        if (selectedChat == null) {
            showAlert("No Selected Chat", "Please create or select a chat first before submitting a prompt.");
            return CompletableFuture.completedFuture(null);
        }

        int chatId = selectedChat.getId();
        String mode = selectedChat.getResearchMode();

        // 1. Save user prompt to SQLite
        try {
            DatabaseManager.saveMessage(chatId, "USER", prompt + (files.isEmpty() ? "" : " [Attached: " + files.get(0).getName() + "]"), 0.0);
        } catch (SQLException e) {
            e.printStackTrace();
        }

        // 2. Identify configured providers with non-empty API keys
        List<AIProvider> activeProviders = new ArrayList<>();
        List<String> activeProviderNames = new ArrayList<>();
        for (AIProvider p : providers) {
            try {
                AIAccount acc = DatabaseManager.getAIAccount(p.getName());
                if (acc != null && acc.getApiKey() != null && !acc.getApiKey().isBlank()) {
                    activeProviders.add(p);
                    activeProviderNames.add(p.getName());
                }
            } catch (Exception ignored) {}
        }

        if (activeProviders.isEmpty()) {
            // Save local aggregate notice
            try {
                DatabaseManager.saveMessage(chatId, "SYSTEM_AGGREGATION",
                        "## Final Consensus\nNo AI providers are configured with active API keys. Please configure them in the right-side dashboard.\n\n" +
                                "## Key Agreements\n- None\n\n## Key Differences\n- None", 0.0);
            } catch (SQLException ignored) {}
            return CompletableFuture.completedFuture(null);
        }

        // 3. Show loading status indicator panel
        Platform.runLater(() -> chatAreaView.showStatusPanel(activeProviderNames));

        // 4. Dispatch async requests concurrently
        Map<String, String> responses = new Hashtable<>();
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        File targetFile = files.isEmpty() ? null : files.get(0);

        for (AIProvider provider : activeProviders) {
            CompletableFuture<String> callFuture;

            if (targetFile != null) {
                String mime = com.researchhub.uploads.FileParser.getMimeType(targetFile);
                if (mime.startsWith("image/")) {
                    callFuture = provider.uploadImage(targetFile, prompt, mode);
                } else {
                    callFuture = provider.uploadFile(targetFile, prompt, mode);
                }
            } else {
                callFuture = provider.sendPrompt(prompt, mode);
            }

            // Chain to handle status update and response logging
            CompletableFuture<Void> trackedFuture = callFuture.thenAccept(response -> {
                responses.put(provider.getName(), response);
                chatAreaView.updateProviderStatus(provider.getName(), "Completed");
            }).exceptionally(ex -> {
                responses.put(provider.getName(), "Connection Error: " + ex.getMessage());
                chatAreaView.updateProviderStatus(provider.getName(), "Failed");
                return null;
            });

            futures.add(trackedFuture);
        }

        // 5. Gather all responses and run Aggregation
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenComposeAsync(v -> {
                    // Hide status panel
                    chatAreaView.hideStatusPanel();

                    // Save individual responses in background
                    for (Map.Entry<String, String> res : responses.entrySet()) {
                        try {
                            DatabaseManager.saveMessage(chatId, res.getKey(), res.getValue(), 0.0);
                        } catch (SQLException e) {
                            e.printStackTrace();
                        }
                    }

                    // Run the aggregator
                    return AggregationEngine.aggregate(responses, prompt, providers);
                }, executorService)
                .thenAcceptAsync(aggResult -> {
                    // Save aggregation result to SQLite
                    try {
                        DatabaseManager.saveMessage(chatId, "SYSTEM_AGGREGATION", aggResult.getMarkdown(), aggResult.getConsensusScore());
                    } catch (SQLException e) {
                        e.printStackTrace();
                    }
                }, executorService)
                .exceptionally(ex -> {
                    ex.printStackTrace();
                    chatAreaView.hideStatusPanel();
                    return null;
                });
    }

    /**
     * Toggles recording state and transcribes audio on stop using Whisper API.
     */
    public void toggleRecording(Button recordButton, TextArea promptField) {
        if (!audioService.isRecording()) {
            // Start recording
            try {
                tempAudioFile = File.createTempFile("rh_audio_", ".wav");
                tempAudioFile.deleteOnExit();

                audioService.startRecording(tempAudioFile);
                recordButton.setText("🛑 Rec");
                recordButton.setStyle("-fx-background-color: #fce8e6; -fx-text-fill: #c5221f; -fx-font-weight: bold;");
            } catch (Exception e) {
                showAlert("Audio Error", "Could not initialize microphone: " + e.getMessage());
            }
        } else {
            // Stop recording & transcribe
            recordButton.setText("⏳ Processing...");
            recordButton.setDisable(true);
            
            CompletableFuture.runAsync(() -> {
                audioService.stopRecording();
            }).thenCompose(v -> audioService.transcribe(tempAudioFile))
              .thenAccept(transcription -> Platform.runLater(() -> {
                  if (transcription.startsWith("Error:") || transcription.startsWith("Transcription Connection")) {
                      showAlert("Transcription Failed", transcription);
                  } else {
                      promptField.appendText(transcription + " ");
                  }
                  recordButton.setText("🎙️");
                  recordButton.setStyle("-fx-background-color: transparent;");
                  recordButton.setDisable(false);
              }));
        }
    }

    /**
     * Shows a file chooser dialog.
     */
    public void showFileChooser(List<File> targetList, Runnable onComplete) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Attach Files");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Supported Files (*.pdf, *.docx, *.txt, *.png, *.jpg, *.jpeg)",
                        "*.pdf", "*.docx", "*.txt", "*.png", "*.jpg", "*.jpeg"),
                new FileChooser.ExtensionFilter("Documents (*.pdf, *.docx, *.txt)", "*.pdf", "*.docx", "*.txt"),
                new FileChooser.ExtensionFilter("Images (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg")
        );

        List<File> chosen = chooser.showOpenMultipleDialog(primaryStage);
        if (chosen != null) {
            targetList.addAll(chosen);
            onComplete.run();
        }
    }

    private void showAlert(String title, String content) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(content);
            alert.initOwner(primaryStage);
            alert.showAndWait();
        });
    }

    public void shutdown() {
        executorService.shutdown();
    }
}
