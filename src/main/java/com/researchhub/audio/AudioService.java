package com.researchhub.audio;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.researchhub.storage.DatabaseManager;

import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class AudioService {
    private TargetDataLine line;
    private Thread recordingThread;
    private boolean isRecording = false;
    private final HttpClient httpClient;
    private final Gson gson;

    public AudioService() {
        this.httpClient = HttpClient.newBuilder().build();
        this.gson = new Gson();
    }

    public boolean isRecording() {
        return isRecording;
    }

    /**
     * Starts recording audio from the microphone and writes it to a WAV file.
     */
    public synchronized void startRecording(File outputFile) throws LineUnavailableException {
        if (isRecording) return;

        // Standard CD quality audio format
        AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        if (!AudioSystem.isLineSupported(info)) {
            throw new LineUnavailableException("Line not supported");
        }

        line = (TargetDataLine) AudioSystem.getLine(info);
        line.open(format);
        line.start();

        isRecording = true;

        recordingThread = new Thread(() -> {
            try (AudioInputStream ais = new AudioInputStream(line)) {
                AudioSystem.write(ais, AudioFileFormat.Type.WAVE, outputFile);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
        recordingThread.start();
    }

    /**
     * Stops the active recording process.
     */
    public synchronized void stopRecording() {
        if (!isRecording) return;

        if (line != null) {
            line.stop();
            line.close();
        }
        isRecording = false;
    }

    /**
     * Sends the recorded WAV file to OpenAI Whisper API for transcription.
     */
    public CompletableFuture<String> transcribe(File audioFile) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                var acc = DatabaseManager.getAIAccount("OpenAI");
                if (acc == null || acc.getApiKey().isBlank()) {
                    return "Error: OpenAI API Key not configured. Audio transcription requires OpenAI Whisper API.";
                }
                return acc.getApiKey();
            } catch (Exception e) {
                return "Error checking credentials: " + e.getMessage();
            }
        }).thenCompose(key -> {
            if (key.startsWith("Error:")) {
                return CompletableFuture.completedFuture(key);
            }
            return performWhisperTranscription(audioFile, key);
        });
    }

    private CompletableFuture<String> performWhisperTranscription(File audioFile, String apiKey) {
        try {
            String boundary = "---" + UUID.randomUUID().toString();
            byte[] multipartBody = createMultipartBody(audioFile, boundary);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.openai.com/v1/audio/transcriptions"))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        if (response.statusCode() == 200) {
                            JsonObject resObj = gson.fromJson(response.body(), JsonObject.class);
                            if (resObj.has("text")) {
                                return resObj.get("text").getAsString();
                            }
                            return "Error: Empty transcription returned.";
                        } else {
                            return "Error during transcription (HTTP " + response.statusCode() + "): " + response.body();
                        }
                    }).exceptionally(ex -> "Transcription Connection Error: " + ex.getMessage());

        } catch (Exception e) {
            return CompletableFuture.completedFuture("Transcription Error: " + e.getMessage());
        }
    }

    private byte[] createMultipartBody(File file, String boundary) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        String lineSeparator = "\r\n";

        // 1. Model field
        baos.write(("--" + boundary + lineSeparator).getBytes());
        baos.write(("Content-Disposition: form-data; name=\"model\"" + lineSeparator + lineSeparator).getBytes());
        baos.write(("whisper-1" + lineSeparator).getBytes());

        // 2. File field
        baos.write(("--" + boundary + lineSeparator).getBytes());
        baos.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + file.getName() + "\"" + lineSeparator).getBytes());
        baos.write(("Content-Type: audio/wav" + lineSeparator + lineSeparator).getBytes());
        Files.copy(file.toPath(), baos);
        baos.write(lineSeparator.getBytes());

        // End of boundary
        baos.write(("--" + boundary + "--" + lineSeparator).getBytes());

        return baos.toByteArray();
    }
}
