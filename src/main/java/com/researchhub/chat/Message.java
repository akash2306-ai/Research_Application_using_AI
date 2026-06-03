package com.researchhub.chat;

public class Message {
    private int id;
    private int chatId;
    private String sender; // USER, SYSTEM_AGGREGATION, or individual AI provider names
    private String content;
    private double consensusScore;
    private String createdAt;

    public Message(int id, int chatId, String sender, String content, double consensusScore, String createdAt) {
        this.id = id;
        this.chatId = chatId;
        this.sender = sender;
        this.content = content;
        this.consensusScore = consensusScore;
        this.createdAt = createdAt;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getChatId() { return chatId; }
    public void setChatId(int chatId) { this.chatId = chatId; }

    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public double getConsensusScore() { return consensusScore; }
    public void setConsensusScore(double consensusScore) { this.consensusScore = consensusScore; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
