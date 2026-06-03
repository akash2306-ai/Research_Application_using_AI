package com.researchhub.chat;

public class Chat {
    private int id;
    private String title;
    private String researchMode;
    private String createdAt;
    private String updatedAt;
    private boolean pinned;

    public Chat(int id, String title, String researchMode, String createdAt, String updatedAt, boolean pinned) {
        this.id = id;
        this.title = title;
        this.researchMode = researchMode;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.pinned = pinned;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getResearchMode() { return researchMode; }
    public void setResearchMode(String researchMode) { this.researchMode = researchMode; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public boolean isPinned() { return pinned; }
    public void setPinned(boolean pinned) { this.pinned = pinned; }
}
