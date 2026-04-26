package com.kaoflow.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

public class Signal implements Serializable, Comparable<Signal> {

    private static final long serialVersionUID = 1L;

    public enum Type { LONG, SHORT }

    public enum Status {
        ACTIVE,
        CLOSED_TP,
        CLOSED_SL,
        CLOSED_MANUAL,
        EXPIRED
    }

    private long id;
    private TradingPair pair;
    private Type signalType;
    private Status status;
    private BigDecimal entryPrice;
    private BigDecimal takeProfit;
    private BigDecimal stopLoss;
    private BigDecimal closePrice;
    private int leverage;
    private int confidence;
    private BigDecimal pnlPercent;
    private String indicatorsData;
    private String notes;
    private LocalDateTime createdAt;
    private LocalDateTime closedAt;

    public Signal() {
        this.leverage = 1;
        this.status = Status.ACTIVE;
    }

    public Signal(TradingPair pair, Type type, BigDecimal entryPrice,
                  BigDecimal takeProfit, BigDecimal stopLoss, int confidence) {
        this();
        this.pair = pair;
        this.signalType = type;
        this.entryPrice = entryPrice;
        this.takeProfit = takeProfit;
        this.stopLoss = stopLoss;
        this.confidence = confidence;
        this.createdAt = LocalDateTime.now();
    }

    public void close(Status closeStatus, BigDecimal closePrice) {
        this.status = closeStatus;
        this.closePrice = closePrice;
        this.closedAt = LocalDateTime.now();
        this.pnlPercent = calculatePnl(closePrice);
    }

    public BigDecimal calculatePnl(BigDecimal exitPrice) {
        if (entryPrice == null || exitPrice == null || entryPrice.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal diff = exitPrice.subtract(entryPrice);
        BigDecimal pnl = diff.divide(entryPrice, 8, RoundingMode.HALF_UP)
                             .multiply(BigDecimal.valueOf(100))
                             .multiply(BigDecimal.valueOf(leverage));
        return signalType == Type.SHORT ? pnl.negate() : pnl;
    }

    public BigDecimal getRiskRewardRatio() {
        if (takeProfit == null || stopLoss == null || entryPrice == null) return null;
        BigDecimal reward = takeProfit.subtract(entryPrice).abs();
        BigDecimal risk   = stopLoss.subtract(entryPrice).abs();
        if (risk.compareTo(BigDecimal.ZERO) == 0) return null;
        return reward.divide(risk, 2, RoundingMode.HALF_UP);
    }

    public boolean isWinner() {
        return status == Status.CLOSED_TP ||
               (status == Status.CLOSED_MANUAL && pnlPercent != null && pnlPercent.compareTo(BigDecimal.ZERO) > 0);
    }

    public String getStatusEmoji() {
        return switch (status) {
            case ACTIVE       -> "🟢";
            case CLOSED_TP    -> "✅";
            case CLOSED_SL    -> "❌";
            case CLOSED_MANUAL-> "🔶";
            case EXPIRED      -> "⏰";
        };
    }

    public String getTypeEmoji() {
        return signalType == Type.LONG ? "📈 LONG" : "📉 SHORT";
    }

    @Override
    public int compareTo(Signal other) {
        if (this.pnlPercent == null && other.pnlPercent == null) return 0;
        if (this.pnlPercent == null) return -1;
        if (other.pnlPercent == null) return 1;
        return this.pnlPercent.compareTo(other.pnlPercent);
    }

    @Override
    public String toString() {
        return "[Signal#" + id + " " + (pair != null ? pair.getSymbol() : "?") +
               " " + signalType + " @" + entryPrice + " " + status + "]";
    }

    // Getters & Setters
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public TradingPair getPair() { return pair; }
    public void setPair(TradingPair pair) { this.pair = pair; }
    public Type getSignalType() { return signalType; }
    public void setSignalType(Type signalType) { this.signalType = signalType; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public BigDecimal getEntryPrice() { return entryPrice; }
    public void setEntryPrice(BigDecimal entryPrice) { this.entryPrice = entryPrice; }
    public BigDecimal getTakeProfit() { return takeProfit; }
    public void setTakeProfit(BigDecimal takeProfit) { this.takeProfit = takeProfit; }
    public BigDecimal getStopLoss() { return stopLoss; }
    public void setStopLoss(BigDecimal stopLoss) { this.stopLoss = stopLoss; }
    public BigDecimal getClosePrice() { return closePrice; }
    public void setClosePrice(BigDecimal closePrice) { this.closePrice = closePrice; }
    public int getLeverage() { return leverage; }
    public void setLeverage(int leverage) { this.leverage = leverage; }
    public int getConfidence() { return confidence; }
    public void setConfidence(int confidence) { this.confidence = confidence; }
    public BigDecimal getPnlPercent() { return pnlPercent; }
    public void setPnlPercent(BigDecimal pnlPercent) { this.pnlPercent = pnlPercent; }
    public String getIndicatorsData() { return indicatorsData; }
    public void setIndicatorsData(String indicatorsData) { this.indicatorsData = indicatorsData; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public void setClosedAt(LocalDateTime closedAt) { this.closedAt = closedAt; }
}
