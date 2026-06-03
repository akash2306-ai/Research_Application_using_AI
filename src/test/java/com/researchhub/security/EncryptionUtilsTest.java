package com.researchhub.security;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

public class EncryptionUtilsTest {

    @BeforeAll
    public static void setup(@TempDir Path tempDir) throws Exception {
        // Initialize EncryptionUtils with a temporary directory
        EncryptionUtils.initialize(tempDir.toString());
    }

    @Test
    public void testEncryptDecrypt() throws Exception {
        String original = "sensitive-api-key-123456";
        String encrypted = EncryptionUtils.encrypt(original);
        
        assertNotEquals(original, encrypted);
        
        String decrypted = EncryptionUtils.decrypt(encrypted);
        assertEquals(original, decrypted);
    }

    @Test
    public void testEncryptDecryptEmpty() throws Exception {
        String original = "";
        String encrypted = EncryptionUtils.encrypt(original);
        assertEquals(original, EncryptionUtils.decrypt(encrypted));
    }
}
