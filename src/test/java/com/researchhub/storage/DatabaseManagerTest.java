package com.researchhub.storage;

import com.researchhub.chat.Chat;
import com.researchhub.chat.Message;
import com.researchhub.security.EncryptionUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DatabaseManagerTest {

    @BeforeAll
    public static void setup(@TempDir Path tempDir) throws Exception {
        String path = tempDir.toString();
        EncryptionUtils.initialize(path);
        DatabaseManager.initialize(path);
    }

    @Test
    public void testUserEmailSaveAndGet() throws Exception {
        String email = "test@example.com";
        DatabaseManager.saveUserEmail(email);
        
        String savedEmail = DatabaseManager.getUserEmail();
        assertEquals(email, savedEmail);
    }

    @Test
    public void testChatOperations() throws Exception {
        int chatId = DatabaseManager.createNewChat("Product Comparison", "Product Review");
        assertTrue(chatId > 0);

        List<Chat> chats = DatabaseManager.getChats();
        assertFalse(chats.isEmpty());
        
        Chat firstChat = chats.get(0);
        assertEquals("Product Comparison", firstChat.getTitle());
        assertEquals("Product Review", firstChat.getResearchMode());
        assertFalse(firstChat.isPinned());

        // Rename
        DatabaseManager.renameChat(chatId, "New Product Comparison");
        List<Chat> updatedChats = DatabaseManager.getChats();
        assertEquals("New Product Comparison", updatedChats.get(0).getTitle());

        // Pin
        DatabaseManager.pinChat(chatId, true);
        List<Chat> pinnedChats = DatabaseManager.getChats();
        assertTrue(pinnedChats.get(0).isPinned());
    }

    @Test
    public void testMessageOperations() throws Exception {
        int chatId = DatabaseManager.createNewChat("General Chat", "General Research");
        
        int msgId = DatabaseManager.saveMessage(chatId, "USER", "Compare cars", 0.0);
        assertTrue(msgId > 0);

        int replyId = DatabaseManager.saveMessage(chatId, "SYSTEM_AGGREGATION", "## Final Consensus\nBoth are good.", 90.0);
        assertTrue(replyId > 0);

        List<Message> messages = DatabaseManager.getMessages(chatId);
        assertEquals(2, messages.size());
        assertEquals("USER", messages.get(0).getSender());
        assertEquals("SYSTEM_AGGREGATION", messages.get(1).getSender());
        assertEquals(90.0, messages.get(1).getConsensusScore());
    }
}
