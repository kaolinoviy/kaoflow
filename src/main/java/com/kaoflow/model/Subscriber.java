package com.kaoflow.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Subscriber implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private long telegramId;
    private String username;
    private String firstName;
    private String lastName;
    private String languageCode;
    private SubscriptionPlan plan;
    private LocalDateTime subscriptionStart;
    private LocalDateTime subscriptionEnd;
    private boolean active;
    private boolean banned;
    private BigDecimal totalPaidUsd;
    private int signalsReceived;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Subscriber() {
        this.totalPaidUsd = BigDecimal.ZERO;
        this.signalsReceived = 0;
        this.active = true;
        this.banned = false;
    }

    public Subscriber(long telegramId, String username, String firstName, String lastName) {
        this();
        this.telegramId = telegramId;
        this.username = username;
        this.firstName = firstName;
        this.lastName = lastName;
    }

    public boolean hasActiveSubscription() {
        if (!active || banned) return false;
        if (subscriptionEnd == null) return false;
        return LocalDateTime.now().isBefore(subscriptionEnd);
    }

    public long daysUntilExpiry() {
        if (subscriptionEnd == null) return 0;
        return java.time.temporal.ChronoUnit.DAYS.between(LocalDateTime.now(), subscriptionEnd);
    }

    public String getDisplayName() {
        if (firstName != null && !firstName.isBlank()) {
            return firstName + (lastName != null ? " " + lastName : "");
        }
        return username != null ? "@" + username : "User#" + telegramId;
    }

    @Override
    public String toString() {
        return getDisplayName() + " (tg:" + telegramId + ")";
    }

    // Getters & Setters
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getTelegramId() { return telegramId; }
    public void setTelegramId(long telegramId) { this.telegramId = telegramId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getLanguageCode() { return languageCode; }
    public void setLanguageCode(String languageCode) { this.languageCode = languageCode; }
    public SubscriptionPlan getPlan() { return plan; }
    public void setPlan(SubscriptionPlan plan) { this.plan = plan; }
    public LocalDateTime getSubscriptionStart() { return subscriptionStart; }
    public void setSubscriptionStart(LocalDateTime subscriptionStart) { this.subscriptionStart = subscriptionStart; }
    public LocalDateTime getSubscriptionEnd() { return subscriptionEnd; }
    public void setSubscriptionEnd(LocalDateTime subscriptionEnd) { this.subscriptionEnd = subscriptionEnd; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isBanned() { return banned; }
    public void setBanned(boolean banned) { this.banned = banned; }
    public BigDecimal getTotalPaidUsd() { return totalPaidUsd; }
    public void setTotalPaidUsd(BigDecimal totalPaidUsd) { this.totalPaidUsd = totalPaidUsd; }
    public int getSignalsReceived() { return signalsReceived; }
    public void setSignalsReceived(int signalsReceived) { this.signalsReceived = signalsReceived; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
