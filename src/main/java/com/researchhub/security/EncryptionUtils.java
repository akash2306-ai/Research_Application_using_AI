package com.researchhub.security;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.Base64;

public class EncryptionUtils {
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_SIZE = 256; // bits
    private static final int IV_SIZE = 12; // bytes for GCM
    private static final int TAG_SIZE = 128; // bits for GCM

    private static SecretKey masterKey = null;

    /**
     * Initializes the master key. If a key file exists in the app data directory, it reads it.
     * Otherwise, it generates a new key, saves it, and uses it.
     */
    public static synchronized void initialize(String appDataPath) throws Exception {
        if (masterKey != null) return;

        File keyDir = new File(appDataPath);
        if (!keyDir.exists()) {
            keyDir.mkdirs();
        }

        File keyFile = new File(keyDir, "master.key");
        if (keyFile.exists()) {
            byte[] keyBytes = Files.readAllBytes(keyFile.toPath());
            masterKey = new SecretKeySpec(keyBytes, "AES");
        } else {
            // Generate a random key
            byte[] keyBytes = new byte[KEY_SIZE / 8];
            SecureRandom random = new SecureRandom();
            random.nextBytes(keyBytes);
            masterKey = new SecretKeySpec(keyBytes, "AES");
            Files.write(keyFile.toPath(), keyBytes);
        }
    }

    /**
     * Encrypts a plain text string using AES-GCM.
     */
    public static String encrypt(String plainText) throws Exception {
        if (masterKey == null) {
            throw new IllegalStateException("EncryptionUtils not initialized with master key");
        }
        if (plainText == null) return null;

        byte[] iv = new byte[IV_SIZE];
        SecureRandom random = new SecureRandom();
        random.nextBytes(iv);

        Cipher cipher = Cipher.getInstance(ALGORITHM);
        GCMParameterSpec spec = new GCMParameterSpec(TAG_SIZE, iv);
        cipher.init(Cipher.ENCRYPT_MODE, masterKey, spec);

        byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

        // Combine IV and cipherText: [IV (12 bytes)][Cipher Text]
        byte[] encryptedBytes = new byte[iv.length + cipherText.length];
        System.arraycopy(iv, 0, encryptedBytes, 0, iv.length);
        System.arraycopy(cipherText, 0, encryptedBytes, iv.length, cipherText.length);

        return Base64.getEncoder().encodeToString(encryptedBytes);
    }

    /**
     * Decrypts a base64 encoded ciphertext string using AES-GCM.
     */
    public static String decrypt(String encryptedBase64) throws Exception {
        if (masterKey == null) {
            throw new IllegalStateException("EncryptionUtils not initialized with master key");
        }
        if (encryptedBase64 == null) return null;

        byte[] encryptedBytes = Base64.getDecoder().decode(encryptedBase64);
        if (encryptedBytes.length < IV_SIZE) {
            throw new IllegalArgumentException("Invalid encrypted payload size");
        }

        byte[] iv = new byte[IV_SIZE];
        System.arraycopy(encryptedBytes, 0, iv, 0, IV_SIZE);

        int cipherTextLength = encryptedBytes.length - IV_SIZE;
        byte[] cipherText = new byte[cipherTextLength];
        System.arraycopy(encryptedBytes, IV_SIZE, cipherText, 0, cipherTextLength);

        Cipher cipher = Cipher.getInstance(ALGORITHM);
        GCMParameterSpec spec = new GCMParameterSpec(TAG_SIZE, iv);
        cipher.init(Cipher.DECRYPT_MODE, masterKey, spec);

        byte[] decryptedBytes = cipher.doFinal(cipherText);
        return new String(decryptedBytes, StandardCharsets.UTF_8);
    }
}
