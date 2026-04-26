package com.kaoflow.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Payment implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Status { PENDING, CONFIRMED, FAILED, REFUNDED }

    private long id;
    private long subscriberId;
    private long planId;
    private BigDecimal amountUsd;
    private String paymentMethod;
    private String transactionId;
    private Status status;
    private String notes;
    private LocalDateTime createdAt;
    private LocalDateTime confirmedAt;

    // Denormalized for display
    private String subscriberName;
    private String planName;

    public Payment() {
        this.status = Status.PENDING;
    }

    public Payment(long subscriberId, long planId, BigDecimal amountUsd, String paymentMethod) {
        this();
        this.subscriberId = subscriberId;
        this.planId = planId;
        this.amountUsd = amountUsd;
        this.paymentMethod = paymentMethod;
        this.createdAt = LocalDateTime.now();
    }

    public void confirm(String transactionId) {
        this.status = Status.CONFIRMED;
        this.transactionId = transactionId;
        this.confirmedAt = LocalDateTime.now();
    }

    // Getters & Setters
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getSubscriberId() { return subscriberId; }
    public void setSubscriberId(long subscriberId) { this.subscriberId = subscriberId; }
    public long getPlanId() { return planId; }
    public void setPlanId(long planId) { this.planId = planId; }
    public BigDecimal getAmountUsd() { return amountUsd; }
    public void setAmountUsd(BigDecimal amountUsd) { this.amountUsd = amountUsd; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }
    public String getSubscriberName() { return subscriberName; }
    public void setSubscriberName(String subscriberName) { this.subscriberName = subscriberName; }
    public String getPlanName() { return planName; }
    public void setPlanName(String planName) { this.planName = planName; }
}
