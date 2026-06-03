package com.researchhub.ai;

public class AIAccount {
    private int id;
    private String providerName;
    private String apiKey;
    private String status; // PAID, FREE, EXPIRED
    private double quotaRemaining;
    private String expirationDate;
    private String updatedAt;

    public AIAccount(int id, String providerName, String apiKey, String status, double quotaRemaining, String expirationDate, String updatedAt) {
        this.id = id;
        this.providerName = providerName;
        this.apiKey = apiKey;
        this.status = status;
        this.quotaRemaining = quotaRemaining;
        this.expirationDate = expirationDate;
        this.updatedAt = updatedAt;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public double getQuotaRemaining() { return quotaRemaining; }
    public void setQuotaRemaining(double quotaRemaining) { this.quotaRemaining = quotaRemaining; }

    public String getExpirationDate() { return expirationDate; }
    public void setExpirationDate(String expirationDate) { this.expirationDate = expirationDate; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
