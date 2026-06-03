package com.researchhub.storage;

import com.researchhub.ai.AIAccount;
import com.researchhub.chat.Chat;
import com.researchhub.chat.Message;
import com.researchhub.security.EncryptionUtils;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class DatabaseManager {
    private static String connectionUrl;

    public static synchronized void initialize(String dbDirectory) throws SQLException {
        // Build the connection string
        String dbPath = dbDirectory + "/researchhub.db";
        connectionUrl = "jdbc:sqlite:" + dbPath;

        try (Connection conn = getConnection()) {
            createTables(conn);
        }
    }

    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(connectionUrl);
    }

    private static void createTables(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            // Users Table
            stmt.execute("CREATE TABLE IF NOT EXISTS Users (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "email TEXT UNIQUE," +
                    "master_password_hash TEXT," +
                    "created_at TEXT" +
                    ");");

            // Chats Table
            stmt.execute("CREATE TABLE IF NOT EXISTS Chats (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "user_id INTEGER," +
                    "title TEXT," +
                    "research_mode TEXT," +
                    "created_at TEXT," +
                    "updated_at TEXT," +
                    "FOREIGN KEY(user_id) REFERENCES Users(id) ON DELETE CASCADE" +
                    ");");

            // PinnedChats Table
            stmt.execute("CREATE TABLE IF NOT EXISTS PinnedChats (" +
                    "chat_id INTEGER PRIMARY KEY," +
                    "user_id INTEGER," +
                    "pinned_at TEXT," +
                    "FOREIGN KEY(chat_id) REFERENCES Chats(id) ON DELETE CASCADE," +
                    "FOREIGN KEY(user_id) REFERENCES Users(id)" +
                    ");");

            // Messages Table
            stmt.execute("CREATE TABLE IF NOT EXISTS Messages (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "chat_id INTEGER," +
                    "sender TEXT," +
                    "content TEXT," +
                    "consensus_score REAL," +
                    "created_at TEXT," +
                    "FOREIGN KEY(chat_id) REFERENCES Chats(id) ON DELETE CASCADE" +
                    ");");

            // Files Table
            stmt.execute("CREATE TABLE IF NOT EXISTS Files (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "message_id INTEGER," +
                    "file_name TEXT," +
                    "file_type TEXT," +
                    "file_data BLOB," +
                    "uploaded_at TEXT," +
                    "FOREIGN KEY(message_id) REFERENCES Messages(id) ON DELETE CASCADE" +
                    ");");

            // AIAccounts Table
            stmt.execute("CREATE TABLE IF NOT EXISTS AIAccounts (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "user_id INTEGER," +
                    "provider_name TEXT UNIQUE," +
                    "api_key_encrypted TEXT," +
                    "status TEXT," +
                    "quota_remaining REAL," +
                    "expiration_date TEXT," +
                    "updated_at TEXT," +
                    "FOREIGN KEY(user_id) REFERENCES Users(id)" +
                    ");");

            // UsageLogs Table
            stmt.execute("CREATE TABLE IF NOT EXISTS UsageLogs (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "user_id INTEGER," +
                    "provider_name TEXT," +
                    "prompt_tokens INTEGER," +
                    "completion_tokens INTEGER," +
                    "timestamp TEXT," +
                    "FOREIGN KEY(user_id) REFERENCES Users(id)" +
                    ");");
        }
    }

    // --- Users Table operations ---
    public static void saveUserEmail(String email) throws SQLException {
        String sql = "INSERT OR REPLACE INTO Users (id, email, created_at) VALUES (1, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, email);
            pstmt.setString(2, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            pstmt.executeUpdate();
        }
    }

    public static String getUserEmail() throws SQLException {
        String sql = "SELECT email FROM Users WHERE id = 1";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                return rs.getString("email");
            }
        }
        return null;
    }

    // --- Chats & PinnedChats Operations ---
    public static int createNewChat(String title, String researchMode) throws SQLException {
        String sql = "INSERT INTO Chats (user_id, title, research_mode, created_at, updated_at) VALUES (1, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            pstmt.setString(1, title);
            pstmt.setString(2, researchMode);
            pstmt.setString(3, now);
            pstmt.setString(4, now);
            pstmt.executeUpdate();

            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return -1;
    }

    public static List<Chat> getChats() throws SQLException {
        List<Chat> chats = new ArrayList<>();
        // Select chats and check if they exist in PinnedChats
        String sql = "SELECT c.*, (p.chat_id IS NOT NULL) AS is_pinned " +
                "FROM Chats c LEFT JOIN PinnedChats p ON c.id = p.chat_id " +
                "ORDER BY is_pinned DESC, c.updated_at DESC";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                chats.add(new Chat(
                        rs.getInt("id"),
                        rs.getString("title"),
                        rs.getString("research_mode"),
                        rs.getString("created_at"),
                        rs.getString("updated_at"),
                        rs.getBoolean("is_pinned")
                ));
            }
        }
        return chats;
    }

    public static void deleteChat(int chatId) throws SQLException {
        String sql = "DELETE FROM Chats WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, chatId);
            pstmt.executeUpdate();
        }
    }

    public static void renameChat(int chatId, String newTitle) throws SQLException {
        String sql = "UPDATE Chats SET title = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, newTitle);
            pstmt.setString(2, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            pstmt.setInt(3, chatId);
            pstmt.executeUpdate();
        }
    }

    public static void updateChatResearchMode(int chatId, String researchMode) throws SQLException {
        String sql = "UPDATE Chats SET research_mode = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, researchMode);
            pstmt.setString(2, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            pstmt.setInt(3, chatId);
            pstmt.executeUpdate();
        }
    }

    public static void pinChat(int chatId, boolean pin) throws SQLException {
        if (pin) {
            String sql = "INSERT OR IGNORE INTO PinnedChats (chat_id, user_id, pinned_at) VALUES (?, 1, ?)";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, chatId);
                pstmt.setString(2, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
                pstmt.executeUpdate();
            }
        } else {
            String sql = "DELETE FROM PinnedChats WHERE chat_id = ?";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, chatId);
                pstmt.executeUpdate();
            }
        }
    }

    // --- Messages operations ---
    public static int saveMessage(int chatId, String sender, String content, double consensusScore) throws SQLException {
        String sql = "INSERT INTO Messages (chat_id, sender, content, consensus_score, created_at) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = getConnection()) {
            // Update the chat's updated_at timestamp
            try (PreparedStatement updateChatStmt = conn.prepareStatement("UPDATE Chats SET updated_at = ? WHERE id = ?")) {
                String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                updateChatStmt.setString(1, now);
                updateChatStmt.setInt(2, chatId);
                updateChatStmt.executeUpdate();
            }

            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, chatId);
                pstmt.setString(2, sender);
                pstmt.setString(3, content);
                pstmt.setDouble(4, consensusScore);
                pstmt.setString(5, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
                pstmt.executeUpdate();

                try (ResultSet rs = pstmt.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getInt(1);
                    }
                }
            }
        }
        return -1;
    }

    public static List<Message> getMessages(int chatId) throws SQLException {
        List<Message> messages = new ArrayList<>();
        String sql = "SELECT * FROM Messages WHERE chat_id = ? ORDER BY id ASC";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, chatId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    messages.add(new Message(
                            rs.getInt("id"),
                            rs.getInt("chat_id"),
                            rs.getString("sender"),
                            rs.getString("content"),
                            rs.getDouble("consensus_score"),
                            rs.getString("created_at")
                    ));
                }
            }
        }
        return messages;
    }

    // --- AIAccounts Operations with Encryption/Decryption ---
    public static void saveOrUpdateAIAccount(AIAccount account) throws Exception {
        String encryptedKey = EncryptionUtils.encrypt(account.getApiKey());
        String sql = "INSERT INTO AIAccounts (user_id, provider_name, api_key_encrypted, status, quota_remaining, expiration_date, updated_at) " +
                "VALUES (1, ?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT(provider_name) DO UPDATE SET " +
                "api_key_encrypted=excluded.api_key_encrypted, " +
                "status=excluded.status, " +
                "quota_remaining=excluded.quota_remaining, " +
                "expiration_date=excluded.expiration_date, " +
                "updated_at=excluded.updated_at";

        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            pstmt.setString(1, account.getProviderName());
            pstmt.setString(2, encryptedKey);
            pstmt.setString(3, account.getStatus());
            pstmt.setDouble(4, account.getQuotaRemaining());
            pstmt.setString(5, account.getExpirationDate());
            pstmt.setString(6, now);
            pstmt.executeUpdate();
        }
    }

    public static AIAccount getAIAccount(String providerName) throws Exception {
        String sql = "SELECT * FROM AIAccounts WHERE provider_name = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, providerName);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    String encryptedKey = rs.getString("api_key_encrypted");
                    String decryptedKey = EncryptionUtils.decrypt(encryptedKey);
                    return new AIAccount(
                            rs.getInt("id"),
                            rs.getString("provider_name"),
                            decryptedKey,
                            rs.getString("status"),
                            rs.getDouble("quota_remaining"),
                            rs.getString("expiration_date"),
                            rs.getString("updated_at")
                    );
                }
            }
        }
        return null;
    }

    public static List<AIAccount> getAllAIAccounts() throws Exception {
        List<AIAccount> accounts = new ArrayList<>();
        String sql = "SELECT * FROM AIAccounts";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                String encryptedKey = rs.getString("api_key_encrypted");
                String decryptedKey = EncryptionUtils.decrypt(encryptedKey);
                accounts.add(new AIAccount(
                        rs.getInt("id"),
                        rs.getString("provider_name"),
                        decryptedKey,
                        rs.getString("status"),
                        rs.getDouble("quota_remaining"),
                        rs.getString("expiration_date"),
                        rs.getString("updated_at")
                ));
            }
        }
        return accounts;
    }

    // --- UsageLogs Operations ---
    public static void logUsage(String providerName, int promptTokens, int completionTokens) throws SQLException {
        String sql = "INSERT INTO UsageLogs (user_id, provider_name, prompt_tokens, completion_tokens, timestamp) VALUES (1, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, providerName);
            pstmt.setInt(2, promptTokens);
            pstmt.setInt(3, completionTokens);
            pstmt.setString(4, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            pstmt.executeUpdate();
        }
    }
}
