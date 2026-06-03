package com.researchhub;

import com.researchhub.security.EncryptionUtils;
import com.researchhub.storage.DatabaseManager;
import com.researchhub.ui.ChatAreaView;
import com.researchhub.ui.DashboardView;
import com.researchhub.ui.MainController;
import com.researchhub.ui.OnboardingWizard;
import com.researchhub.ui.SidebarView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

import java.io.File;

public class App extends Application {
    private MainController mainController;

    @Override
    public void start(Stage stage) {
        try {
            // Establish app data directory: user.home/.researchhub
            String userHome = System.getProperty("user.home");
            File appDataDir = new File(userHome, ".researchhub");
            if (!appDataDir.exists()) {
                appDataDir.mkdirs();
            }

            String appDataPath = appDataDir.getAbsolutePath();

            // Initialize encryption and DB
            EncryptionUtils.initialize(appDataPath);
            DatabaseManager.initialize(appDataPath);

            // Check if user is onboarded
            String email = DatabaseManager.getUserEmail();
            if (email == null || email.isBlank()) {
                OnboardingWizard wizard = new OnboardingWizard(stage);
                wizard.showAndWait();

                if (!wizard.isOnboardingCompleted()) {
                    // Closed without completing onboarding, exit app
                    System.exit(0);
                }
            }

            // Onboarded! Build main dashboard workspace
            mainController = new MainController(stage);

            SidebarView sidebarView = new SidebarView(mainController);
            ChatAreaView chatAreaView = new ChatAreaView(mainController);
            DashboardView dashboardView = new DashboardView(mainController);

            mainController.setViews(sidebarView, chatAreaView, dashboardView);

            BorderPane mainLayout = new BorderPane();
            mainLayout.setLeft(sidebarView);
            mainLayout.setCenter(chatAreaView);
            mainLayout.setRight(dashboardView);

            Scene scene = new Scene(mainLayout, 1150, 700);
            scene.getStylesheets().add(getClass().getResource("/com/researchhub/ui/styles.css").toExternalForm());

            stage.setScene(scene);
            stage.setTitle("ResearchHub AI - Multi-Model Workspace");
            stage.show();

        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Fatal Application Startup Error: " + e.getMessage());
            System.exit(1);
        }
    }

    @Override
    public void stop() {
        if (mainController != null) {
            mainController.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
