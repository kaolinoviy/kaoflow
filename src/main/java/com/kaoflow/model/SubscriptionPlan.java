package com.kaoflow.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class SubscriptionPlan implements Serializable, Comparable<SubscriptionPlan> {

    private static final long serialVersionUID = 1L;

    private long id;
    private String name;
    private String description;
    private BigDecimal priceUsd;
    private int durationDays;
    private int maxSignalsPerDay;
    private String featuresJson;
    private boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public SubscriptionPlan() {}

    public SubscriptionPlan(String name, String description, BigDecimal priceUsd, int durationDays, int maxSignalsPerDay) {
        this.name = name;
        this.description = description;
        this.priceUsd = priceUsd;
        this.durationDays = durationDays;
        this.maxSignalsPerDay = maxSignalsPerDay;
        this.active = true;
    }

    public boolean isFree() {
        return priceUsd.compareTo(BigDecimal.ZERO) == 0;
    }

    @Override
    public int compareTo(SubscriptionPlan other) {
        return this.priceUsd.compareTo(other.priceUsd);
    }

    @Override
    public String toString() {
        return name + " ($" + priceUsd + "/" + durationDays + "d)";
    }

    // Getters & Setters
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getPriceUsd() { return priceUsd; }
    public void setPriceUsd(BigDecimal priceUsd) { this.priceUsd = priceUsd; }
    public int getDurationDays() { return durationDays; }
    public void setDurationDays(int durationDays) { this.durationDays = durationDays; }
    public int getMaxSignalsPerDay() { return maxSignalsPerDay; }
    public void setMaxSignalsPerDay(int maxSignalsPerDay) { this.maxSignalsPerDay = maxSignalsPerDay; }
    public String getFeaturesJson() { return featuresJson; }
    public void setFeaturesJson(String featuresJson) { this.featuresJson = featuresJson; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
