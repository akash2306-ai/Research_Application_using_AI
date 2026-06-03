package com.researchhub.ui;

import com.researchhub.chat.Chat;
import com.researchhub.chat.Message;
import com.researchhub.storage.DatabaseManager;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import java.io.File;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class ChatAreaView extends VBox {
    private final MainController mainController;
    private Chat currentChat;
    private final List<File> attachedFiles = new ArrayList<>();

    // UI elements
    private final ComboBox<String> modeSelector;
    private final VBox messagesContainer;
    private final ScrollPane scrollPane;
    private final VBox statusPanel;
    private final HBox attachmentsBox;
    private final TextArea promptField;
    private final Button sendButton;
    private final Button recordButton;

    public ChatAreaView(MainController mainController) {
        this.mainController = mainController;
        setSpacing(0);
        VBox.setVgrow(this, Priority.ALWAYS);

        // --- 1. Top Header (Research Mode) ---
        HBox header = new HBox(12);
        header.getStyleClass().add("workspace-header");
        header.setAlignment(Pos.CENTER_LEFT);

        Label modeLabel = new Label("Research Mode:");
        modeLabel.setStyle("-fx-font-weight: 600; -fx-text-fill: #3c4043;");

        modeSelector = new ComboBox<>();
        modeSelector.getItems().addAll("General Research", "Product Review", "Resume Review", "Document Review", "Image Review");
        modeSelector.setValue("General Research");
        modeSelector.getStyleClass().add("mode-selector");
        modeSelector.setOnAction(e -> handleModeChange());

        header.getChildren().addAll(modeLabel, modeSelector);

        // --- 2. Chat Feed Scroll Area ---
        messagesContainer = new VBox(20);
        messagesContainer.setPadding(new Insets(20));
        messagesContainer.getStyleClass().add("chat-area");

        scrollPane = new ScrollPane(messagesContainer);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("scroll-pane");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        // Add Drag and Drop file support
        setupDragAndDrop();

        // --- 3. Parallel Processing Status Panel ---
        statusPanel = new VBox(8);
        statusPanel.setPadding(new Insets(10, 20, 10, 20));
        statusPanel.setStyle("-fx-background-color: #ffffff; -fx-border-color: #eef2f5 transparent transparent transparent; -fx-border-width: 1px;");
        statusPanel.setVisible(false);
        statusPanel.setManaged(false);

        // --- 4. Input Area (Attachments + Prompt box + Buttons) ---
        VBox inputArea = new VBox(10);
        inputArea.setPadding(new Insets(16, 20, 20, 20));
        inputArea.setStyle("-fx-background-color: #ffffff; -fx-border-color: #eef2f5 transparent transparent transparent; -fx-border-width: 1px;");

        attachmentsBox = new HBox(8);
        attachmentsBox.setAlignment(Pos.CENTER_LEFT);
        attachmentsBox.setPadding(new Insets(0, 0, 4, 0));

        HBox inputBox = new HBox(12);
        inputBox.getStyleClass().add("input-box-container");
        inputBox.setAlignment(Pos.CENTER_LEFT);

        Button attachBtn = new Button("📎");
        attachBtn.setStyle("-fx-background-color: transparent; -fx-font-size: 16px; -fx-cursor: hand;");
        attachBtn.setOnAction(e -> handleAttachFile());

        promptField = new TextArea();
        promptField.setPromptText("Type your prompt or drop files here...");
        promptField.setPrefRowCount(2);
        promptField.getStyleClass().add("prompt-textarea");
        HBox.setHgrow(promptField, Priority.ALWAYS);

        recordButton = new Button("🎙️");
        recordButton.setStyle("-fx-background-color: transparent; -fx-font-size: 16px; -fx-cursor: hand;");
        recordButton.setOnAction(e -> handleRecordAudio());

        sendButton = new Button("➤");
        sendButton.getStyleClass().add("btn-primary");
        sendButton.setStyle("-fx-background-radius: 50%; -fx-min-width: 36px; -fx-min-height: 36px; -fx-padding: 0;");
        sendButton.setOnAction(e -> handleSendPrompt());

        inputBox.getChildren().addAll(attachBtn, promptField, recordButton, sendButton);
        inputArea.getChildren().addAll(attachmentsBox, inputBox);

        getChildren().addAll(header, scrollPane, statusPanel, inputArea);
    }

    public void setChat(Chat chat) {
        this.currentChat = chat;
        if (chat != null) {
            modeSelector.setValue(chat.getResearchMode());
            loadMessages();
        } else {
            messagesContainer.getChildren().clear();
        }
    }

    private void handleModeChange() {
        if (currentChat == null) return;
        try {
            DatabaseManager.updateChatResearchMode(currentChat.getId(), modeSelector.getValue());
            currentChat.setResearchMode(modeSelector.getValue());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void loadMessages() {
        messagesContainer.getChildren().clear();
        if (currentChat == null) return;

        try {
            List<Message> msgs = DatabaseManager.getMessages(currentChat.getId());
            // Filter messages: display USER prompts and SYSTEM_AGGREGATION reports.
            // Under SYSTEM_AGGREGATION we will build cards + accordion of individual model responses.
            for (int i = 0; i < msgs.size(); i++) {
                Message m = msgs.get(i);
                if (m.getSender().equals("USER")) {
                    appendUserBubble(m.getContent());
                } else if (m.getSender().equals("SYSTEM_AGGREGATION")) {
                    // Gather individual responses that immediately followed this aggregation message in DB
                    List<Message> individuals = new ArrayList<>();
                    int nextIdx = i + 1;
                    while (nextIdx < msgs.size() && !msgs.get(nextIdx).getSender().equals("USER") && !msgs.get(nextIdx).getSender().equals("SYSTEM_AGGREGATION")) {
                        individuals.add(msgs.get(nextIdx));
                        nextIdx++;
                    }
                    i = nextIdx - 1; // Advance main loop index

                    appendAggregationBubble(m, individuals);
                }
            }
            Platform.runLater(() -> scrollPane.setVvalue(1.0));
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void appendUserBubble(String text) {
        HBox container = new HBox();
        container.setAlignment(Pos.CENTER_RIGHT);

        VBox bubble = new VBox(new Label(text));
        bubble.getStyleClass().addAll("message-bubble", "user-bubble");
        bubble.getChildren().get(0).setStyle("-fx-text-fill: white; -fx-font-size: 13px;");
        ((Label) bubble.getChildren().get(0)).setWrapText(true);

        container.getChildren().add(bubble);
        messagesContainer.getChildren().add(container);
    }

    private void appendAggregationBubble(Message aggMsg, List<Message> individualMsgs) {
        HBox container = new HBox();
        container.setAlignment(Pos.CENTER_LEFT);

        VBox bubble = new VBox(12);
        bubble.getStyleClass().addAll("message-bubble", "system-bubble");

        // Header: Consensus score
        HBox scoreHeader = new HBox(8);
        scoreHeader.getStyleClass().add("consensus-header");
        scoreHeader.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("RESEARCH AI CONSENSUS");
        title.setStyle("-fx-font-weight: bold; -fx-text-fill: #1a73e8; -fx-font-size: 12px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label scoreBadge = new Label(String.format("Agreement Score: %.1f%%", aggMsg.getConsensusScore()));
        scoreBadge.setStyle("-fx-background-color: #e8f0fe; -fx-text-fill: #1a73e8; -fx-font-weight: bold; -fx-padding: 3px 8px; -fx-background-radius: 4px; -fx-font-size: 11px;");

        scoreHeader.getChildren().addAll(title, spacer, scoreBadge);
        bubble.getChildren().add(scoreHeader);

        // Core text parsing (Consensus, Agreements, Differences)
        String raw = aggMsg.getContent();
        String consensus = parseSection(raw, "## Final Consensus", "## Key Agreements");
        String agreements = parseSection(raw, "## Key Agreements", "## Key Differences");
        String differences = parseSection(raw, "## Key Differences", "Consensus Score");

        // Tabbed Panel
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.setStyle("-fx-background-color: transparent;");

        Tab tab1 = new Tab("Consensus", createScrollableTextCard(consensus));
        Tab tab2 = new Tab("Agreements", createScrollableTextCard(agreements));
        Tab tab3 = new Tab("Differences", createScrollableTextCard(differences));

        tabPane.getTabs().addAll(tab1, tab2, tab3);
        bubble.getChildren().add(tabPane);

        // Individual Expandable Section
        if (!individualMsgs.isEmpty()) {
            Accordion acc = new Accordion();
            acc.setStyle("-fx-padding: 10px 0 0 0;");

            for (Message ind : individualMsgs) {
                TextArea body = new TextArea(ind.getContent());
                body.setEditable(false);
                body.setWrapText(true);
                body.setPrefHeight(150);
                body.setStyle("-fx-background-color: #f8fafc; -fx-text-fill: #5f6368; -fx-font-family: monospace;");

                TitledPane pane = new TitledPane(ind.getSender() + " Response", body);
                pane.setStyle("-fx-font-weight: bold;");
                acc.getPanes().add(pane);
            }
            bubble.getChildren().add(acc);
        }

        container.getChildren().add(bubble);
        messagesContainer.getChildren().add(container);
    }

    private ScrollPane createScrollableTextCard(String content) {
        Label lbl = new Label(content.isEmpty() ? "No findings reported for this section." : content);
        lbl.setWrapText(true);
        lbl.setStyle("-fx-font-size: 13px; -fx-text-fill: #3c4043; -fx-padding: 10px;");

        ScrollPane sp = new ScrollPane(lbl);
        sp.setFitToWidth(true);
        sp.setPrefHeight(180);
        sp.setStyle("-fx-background-color: #ffffff; -fx-border-color: #eef2f5; -fx-border-radius: 6px; -fx-background-radius: 6px;");
        return sp;
    }

    private String parseSection(String fullText, String startHeader, String endHeader) {
        int start = fullText.indexOf(startHeader);
        if (start == -1) return "";
        start += startHeader.length();

        int end = fullText.indexOf(endHeader, start);
        if (end == -1) {
            // Find end of score if looking for final section
            int scoreIndex = fullText.toLowerCase().indexOf("consensus score", start);
            end = (scoreIndex != -1) ? scoreIndex : fullText.length();
        }

        return fullText.substring(start, end).trim();
    }

    // --- Dynamic Status Reporting ---
    public void showStatusPanel(List<String> activeProviders) {
        statusPanel.getChildren().clear();
        statusPanel.setVisible(true);
        statusPanel.setManaged(true);

        Label title = new Label("Executing Asynchronous AI Queries...");
        title.setStyle("-fx-font-weight: bold; -fx-text-fill: #1a73e8; -fx-font-size: 11px;");
        statusPanel.getChildren().add(title);

        for (String prov : activeProviders) {
            HBox row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setId("status-row-" + prov.toLowerCase());

            Label name = new Label(prov + ":");
            name.setPrefWidth(80);
            name.setStyle("-fx-font-weight: bold; -fx-font-size: 11px;");

            Label status = new Label("Processing...");
            status.setStyle("-fx-text-fill: #f39c12; -fx-font-weight: bold; -fx-font-size: 11px;");

            ProgressIndicator pi = new ProgressIndicator();
            pi.setPrefSize(14, 14);

            row.getChildren().addAll(name, status, pi);
            statusPanel.getChildren().add(row);
        }
    }

    public void updateProviderStatus(String providerName, String state) {
        Platform.runLater(() -> {
            for (var node : statusPanel.getChildren()) {
                if (node instanceof HBox row && row.getId() != null && row.getId().endsWith(providerName.toLowerCase())) {
                    Label status = (Label) row.getChildren().get(1);
                    status.setText(state);
                    row.getChildren().remove(2); // Remove progress indicator

                    if (state.equalsIgnoreCase("Completed")) {
                        status.setStyle("-fx-text-fill: #2ecc71; -fx-font-weight: bold; -fx-font-size: 11px;");
                    } else {
                        status.setStyle("-fx-text-fill: #e74c3c; -fx-font-weight: bold; -fx-font-size: 11px;");
                    }
                    break;
                }
            }
        });
    }

    public void hideStatusPanel() {
        Platform.runLater(() -> {
            statusPanel.setVisible(false);
            statusPanel.setManaged(false);
        });
    }

    // --- Audio implementation ---
    private void handleRecordAudio() {
        mainController.toggleRecording(recordButton, promptField);
    }

    // --- Attachment Handler ---
    private void handleAttachFile() {
        mainController.showFileChooser(attachedFiles, this::renderAttachments);
    }

    private void setupDragAndDrop() {
        setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
            }
            e.consume();
        });

        setOnDragDropped(e -> {
            Dragboard db = e.getDragboard();
            boolean success = false;
            if (db.hasFiles()) {
                for (File file : db.getFiles()) {
                    String ext = file.getName().toLowerCase();
                    if (ext.endsWith(".pdf") || ext.endsWith(".docx") || ext.endsWith(".txt") ||
                            ext.endsWith(".png") || ext.endsWith(".jpg") || ext.endsWith(".jpeg")) {
                        attachedFiles.add(file);
                        success = true;
                    }
                }
                renderAttachments();
            }
            e.setDropCompleted(success);
            e.consume();
        });
    }

    private void renderAttachments() {
        attachmentsBox.getChildren().clear();
        for (File f : attachedFiles) {
            HBox badge = new HBox(4);
            badge.setAlignment(Pos.CENTER_LEFT);
            badge.setStyle("-fx-background-color: #f1f3f4; -fx-padding: 4px 8px; -fx-background-radius: 12px; -fx-border-color: #dadce0; -fx-border-width: 1px; -fx-border-radius: 12px;");

            Label name = new Label(f.getName());
            name.setStyle("-fx-font-size: 11px; -fx-text-fill: #3c4043;");

            Button remove = new Button("×");
            remove.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-font-size: 12px; -fx-cursor: hand; -fx-text-fill: #5f6368;");
            remove.setOnAction(e -> {
                attachedFiles.remove(f);
                renderAttachments();
            });

            badge.getChildren().addAll(name, remove);
            attachmentsBox.getChildren().add(badge);
        }
    }

    // --- Prompt dispatch ---
    private void handleSendPrompt() {
        String prompt = promptField.getText().trim();
        if (prompt.isEmpty() && attachedFiles.isEmpty()) return;

        promptField.clear();
        sendButton.setDisable(true);

        List<File> filesToSend = new ArrayList<>(attachedFiles);
        attachedFiles.clear();
        renderAttachments();

        mainController.submitPrompt(prompt, filesToSend).thenRun(() -> Platform.runLater(() -> {
            sendButton.setDisable(false);
            loadMessages();
        }));
    }
}
