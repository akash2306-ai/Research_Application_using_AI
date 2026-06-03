package com.researchhub.ui;

import com.researchhub.storage.DatabaseManager;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

public class OnboardingWizard extends Stage {
    private boolean onboardingCompleted = false;
    private final String stylesheetUrl;

    public OnboardingWizard(Stage owner) {
        initOwner(owner);
        initModality(Modality.APPLICATION_MODAL);
        initStyle(StageStyle.UTILITY);
        setTitle("Welcome to ResearchHub AI");

        this.stylesheetUrl = getClass().getResource("styles.css").toExternalForm();

        VBox root = new VBox(20);
        root.setPadding(new Insets(30));
        root.setAlignment(Pos.CENTER);
        root.getStylesheets().add(stylesheetUrl);
        root.setStyle("-fx-background-color: #ffffff;");

        Label logo = new Label("ResearchHub AI");
        logo.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #1a73e8;");

        Label subtitle = new Label("Enter your email to initialize your local research environment.");
        subtitle.setStyle("-fx-font-size: 13px; -fx-text-fill: #5f6368; -fx-text-alignment: center;");
        subtitle.setWrapText(true);

        TextField emailField = new TextField();
        emailField.setPromptText("Enter your email address");
        emailField.getStyleClass().add("search-field");
        emailField.setPrefWidth(300);

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #d93025; -fx-font-size: 12px;");
        errorLabel.setWrapText(true);

        Button startButton = new Button("Get Started");
        startButton.getStyleClass().add("btn-primary");
        startButton.setPrefWidth(300);

        startButton.setOnAction(e -> {
            String email = emailField.getText().trim();
            if (email.isEmpty()) {
                errorLabel.setText("Email address is required.");
            } else if (!email.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
                errorLabel.setText("Please enter a valid email address.");
            } else {
                try {
                    DatabaseManager.saveUserEmail(email);
                    onboardingCompleted = true;
                    close();
                } catch (Exception ex) {
                    errorLabel.setText("Error saving profile: " + ex.getMessage());
                }
            }
        });

        root.getChildren().addAll(logo, subtitle, emailField, errorLabel, startButton);

        Scene scene = new Scene(root, 400, 320);
        setScene(scene);
    }

    public boolean isOnboardingCompleted() {
        return onboardingCompleted;
    }
}
