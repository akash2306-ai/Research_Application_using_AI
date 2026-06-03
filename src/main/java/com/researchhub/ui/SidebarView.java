package com.researchhub.ui;

import com.researchhub.chat.Chat;
import com.researchhub.storage.DatabaseManager;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class SidebarView extends VBox {
    private final MainController mainController;
    private final ListView<Chat> chatListView;
    private final ObservableList<Chat> chatList;
    private final TextField searchField;

    public SidebarView(MainController mainController) {
        this.mainController = mainController;
        this.chatList = FXCollections.observableArrayList();
        this.chatListView = new ListView<>(chatList);

        getStyleClass().add("sidebar");
        setPrefWidth(260);
        setSpacing(12);

        Label title = new Label("ResearchHub AI");
        title.getStyleClass().add("sidebar-title");

        Button newChatBtn = new Button("+ New Chat");
        newChatBtn.getStyleClass().add("btn-primary");
        newChatBtn.setMaxWidth(Double.MAX_VALUE);
        newChatBtn.setOnAction(e -> handleNewChat());

        searchField = new TextField();
        searchField.setPromptText("Search chats...");
        searchField.getStyleClass().add("search-field");
        searchField.textProperty().addListener((obs, oldVal, newVal) -> filterChats(newVal));

        chatListView.getStyleClass().add("sidebar-list");
        VBox.setVgrow(chatListView, Priority.ALWAYS);

        // Customize list cell rendering
        chatListView.setCellFactory(lv -> new ChatListCell());

        chatListView.getSelectionModel().selectedItemProperty().addListener((obs, oldSelection, newSelection) -> {
            if (newSelection != null) {
                mainController.selectChat(newSelection);
            }
        });

        getChildren().addAll(title, newChatBtn, searchField, chatListView);
        loadChats();
    }

    public void loadChats() {
        try {
            List<Chat> chats = DatabaseManager.getChats();
            chatList.setAll(chats);
            filterChats(searchField.getText());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void filterChats(String query) {
        if (query == null || query.isBlank()) {
            chatListView.setItems(chatList);
            return;
        }
        String lowerQuery = query.toLowerCase();
        ObservableList<Chat> filtered = chatList.stream()
                .filter(c -> c.getTitle().toLowerCase().contains(lowerQuery))
                .collect(Collectors.toCollection(FXCollections::observableArrayList));
        chatListView.setItems(filtered);
    }

    private void handleNewChat() {
        try {
            int chatId = DatabaseManager.createNewChat("New Chat", "General Research");
            loadChats();
            // Select newly created chat
            for (Chat c : chatList) {
                if (c.getId() == chatId) {
                    chatListView.getSelectionModel().select(c);
                    break;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private class ChatListCell extends ListCell<Chat> {
        @Override
        protected void updateItem(Chat chat, boolean empty) {
            super.updateItem(chat, empty);
            if (empty || chat == null) {
                setText(null);
                setGraphic(null);
                setContextMenu(null);
            } else {
                HBox box = new HBox(8);
                box.setAlignment(Pos.CENTER_LEFT);

                Label iconLabel = new Label(chat.isPinned() ? "📌" : "💬");
                iconLabel.setStyle("-fx-font-size: 12px;");

                Label titleLabel = new Label(chat.getTitle());
                titleLabel.setStyle("-fx-font-size: 13px;");
                HBox.setHgrow(titleLabel, Priority.ALWAYS);

                String formattedTime = "";
                try {
                    LocalDateTime dt = LocalDateTime.parse(chat.getUpdatedAt(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                    formattedTime = dt.format(DateTimeFormatter.ofPattern("HH:mm"));
                } catch (Exception ignored) {}

                Label timeLabel = new Label(formattedTime);
                timeLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #95a5a6;");

                box.getChildren().addAll(iconLabel, titleLabel, timeLabel);
                setGraphic(box);

                // Right click context menu
                ContextMenu menu = new ContextMenu();

                MenuItem pinItem = new MenuItem(chat.isPinned() ? "Unpin Chat" : "Pin Chat");
                pinItem.setOnAction(e -> {
                    try {
                        DatabaseManager.pinChat(chat.getId(), !chat.isPinned());
                        loadChats();
                    } catch (SQLException ex) {
                        ex.printStackTrace();
                    }
                });

                MenuItem renameItem = new MenuItem("Rename");
                renameItem.setOnAction(e -> handleRename(chat));

                MenuItem deleteItem = new MenuItem("Delete");
                deleteItem.setStyle("-fx-text-fill: #d93025;");
                deleteItem.setOnAction(e -> {
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Are you sure you want to delete this chat?", ButtonType.YES, ButtonType.NO);
                    confirm.setHeaderText(null);
                    confirm.initOwner(getScene().getWindow());
                    confirm.showAndWait().ifPresent(response -> {
                        if (response == ButtonType.YES) {
                            try {
                                DatabaseManager.deleteChat(chat.getId());
                                loadChats();
                                mainController.clearWorkspaceIfDeleted(chat.getId());
                            } catch (SQLException ex) {
                                ex.printStackTrace();
                            }
                        }
                    });
                });

                menu.getItems().addAll(pinItem, renameItem, new SeparatorMenuItem(), deleteItem);
                setContextMenu(menu);
            }
        }

        private void handleRename(Chat chat) {
            TextInputDialog dialog = new TextInputDialog(chat.getTitle());
            dialog.setTitle("Rename Chat");
            dialog.setHeaderText(null);
            dialog.setContentText("Enter new name:");
            dialog.initOwner(getScene().getWindow());
            Optional<String> result = dialog.showAndWait();
            result.ifPresent(newName -> {
                if (!newName.trim().isEmpty()) {
                    try {
                        DatabaseManager.renameChat(chat.getId(), newName.trim());
                        loadChats();
                    } catch (SQLException ex) {
                        ex.printStackTrace();
                    }
                }
            });
        }
    }
}
