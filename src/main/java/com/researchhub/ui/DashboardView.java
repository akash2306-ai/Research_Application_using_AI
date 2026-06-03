package com.researchhub.ui;

import com.researchhub.ai.AIAccount;
import com.researchhub.ai.AIProvider;
import com.researchhub.storage.DatabaseManager;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public class DashboardView extends VBox {
    private final VBox providerContainer;
    private final Label emailLabel;
    private final MainController mainController;

    public DashboardView(MainController mainController) {
        this.mainController = mainController;
        getStyleClass().add("dashboard");
        setPrefWidth(260);
        setSpacing(20);

        Label title = new Label("AI PROVIDERS");
        title.getStyleClass().add("dashboard-title");

        emailLabel = new Label("User: N/A");
        emailLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #80868b; -fx-padding: 0 0 10 0;");

        providerContainer = new VBox(12);
        providerContainer.setPrefHeight(400);

        Button manageKeysBtn = new Button("Manage API Keys");
        manageKeysBtn.getStyleClass().add("btn-secondary");
        manageKeysBtn.setMaxWidth(Double.MAX_VALUE);
        manageKeysBtn.setOnAction(e -> openManageKeysDialog());

        getChildren().addAll(title, emailLabel, providerContainer, manageKeysBtn);
        refreshData();
    }

    public void refreshData() {
        providerContainer.getChildren().clear();
        try {
            String email = DatabaseManager.getUserEmail();
            emailLabel.setText("User: " + (email != null ? email : "N/A"));

            for (AIProvider provider : mainController.getProviders()) {
                AIAccount acc = DatabaseManager.getAIAccount(provider.getName());
                providerContainer.getChildren().add(createProviderRow(provider.getName(), acc));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private VBox createProviderRow(String name, AIAccount acc) {
        VBox row = new VBox(4);
        row.setStyle("-fx-background-color: #f8fafc; -fx-padding: 10px; -fx-background-radius: 8px; -fx-border-color: #eef2f5; -fx-border-width: 1px;");

        HBox header = new HBox();
        header.setAlignment(Pos.CENTER_LEFT);

        Label nameLabel = new Label(name);
        nameLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #2c3e50; -fx-font-size: 13px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label statusLabel = new Label("Unconfigured");
        statusLabel.getStyleClass().add("status-expired");

        if (acc != null) {
            String status = acc.getStatus();
            statusLabel.setText(status);
            statusLabel.getStyleClass().clear();
            if (status.equalsIgnoreCase("Paid")) {
                statusLabel.getStyleClass().add("status-paid");
            } else if (status.equalsIgnoreCase("Free")) {
                statusLabel.getStyleClass().add("status-free");
            } else {
                statusLabel.getStyleClass().add("status-expired");
            }
        }

        header.getChildren().addAll(nameLabel, spacer, statusLabel);

        VBox details = new VBox(2);
        if (acc != null && !acc.getApiKey().isEmpty()) {
            Label renewal = new Label("Expires: " + acc.getExpirationDate());
            renewal.setStyle("-fx-font-size: 10px; -fx-text-fill: #7f8c8d;");
            Label quota = new Label("Quota: " + (acc.getQuotaRemaining() < 0 ? "Unlimited" : acc.getQuotaRemaining()));
            quota.setStyle("-fx-font-size: 10px; -fx-text-fill: #7f8c8d;");
            details.getChildren().addAll(renewal, quota);
        } else {
            Label notice = new Label("No API Key configured.");
            notice.setStyle("-fx-font-size: 10px; -fx-text-fill: #95a5a6; -fx-font-style: italic;");
            details.getChildren().add(notice);
        }

        row.getChildren().addAll(header, details);
        return row;
    }

    private void openManageKeysDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initOwner(getScene().getWindow());
        dialog.setTitle("Manage API Keys");

        VBox layout = new VBox(15);
        layout.setPadding(new Insets(20));
        layout.setStyle("-fx-background-color: #ffffff;");
        layout.getStylesheets().add(getClass().getResource("styles.css").toExternalForm());

        Label header = new Label("Configure Provider Keys");
        header.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1a73e8;");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);

        List<AIProvider> providers = mainController.getProviders();
        TextField[] keyFields = new TextField[providers.size()];
        ComboBox<String>[] statusCombos = new ComboBox[providers.size()];

        for (int i = 0; i < providers.size(); i++) {
            String name = providers.get(i).getName();
            Label nameLabel = new Label(name);
            nameLabel.setStyle("-fx-font-weight: bold;");

            TextField keyField = new TextField();
            keyField.setPromptText("Enter API Key");
            keyField.getStyleClass().add("search-field");
            keyField.setPrefWidth(220);
            keyFields[i] = keyField;

            ComboBox<String> statusCombo = new ComboBox<>();
            statusCombo.getItems().addAll("Paid", "Free", "Expired");
            statusCombo.setValue("Free");
            statusCombos[i] = statusCombo;

            // Load existing
            try {
                AIAccount acc = DatabaseManager.getAIAccount(name);
                if (acc != null) {
                    keyField.setText(acc.getApiKey());
                    statusCombo.setValue(acc.getStatus());
                }
            } catch (Exception ignored) {}

            grid.add(nameLabel, 0, i);
            grid.add(keyField, 1, i);
            grid.add(statusCombo, 2, i);
        }

        Button saveBtn = new Button("Save and Test Keys");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setPrefWidth(Double.MAX_VALUE);

        Label feedbackLabel = new Label();
        feedbackLabel.setWrapText(true);
        feedbackLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #5f6368;");

        saveBtn.setOnAction(e -> {
            saveBtn.setDisable(true);
            feedbackLabel.setText("Saving keys and pinging APIs... please wait.");
            
            CompletableFuture.runAsync(() -> {
                try {
                    for (int i = 0; i < providers.size(); i++) {
                        AIProvider provider = providers.get(i);
                        String key = keyFields[i].getText().trim();
                        String manualStatus = statusCombos[i].getValue();

                        AIAccount account = provider.checkAccountStatus(key).join();
                        // Overwrite with manual status if verification failed but user designated it as active,
                        // or default to paid/free check.
                        if (!key.isEmpty() && account.getStatus().equals("Expired") && !manualStatus.equals("Expired")) {
                            account.setStatus(manualStatus);
                        }
                        
                        DatabaseManager.saveOrUpdateAIAccount(account);
                    }
                    
                    javafx.application.Platform.runLater(() -> {
                        refreshData();
                        mainController.refreshChatList();
                        dialog.close();
                    });
                } catch (Exception ex) {
                    javafx.application.Platform.runLater(() -> {
                        feedbackLabel.setText("Error: " + ex.getMessage());
                        saveBtn.setDisable(false);
                    });
                }
            });
        });

        layout.getChildren().addAll(header, grid, saveBtn, feedbackLabel);
        Scene scene = new Scene(layout, 460, 400);
        dialog.setScene(scene);
        dialog.showAndWait();
    }
}
