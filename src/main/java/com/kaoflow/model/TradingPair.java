package com.kaoflow.model;

import javafx.beans.property.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class TradingPair implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private String symbol;
    private String baseAsset;
    private String quoteAsset;
    private boolean active;
    private LocalDateTime createdAt;

    // JavaFX observable properties for live UI binding
    private transient final StringProperty currentPriceProperty = new SimpleStringProperty("—");
    private transient final StringProperty priceChangeProperty  = new SimpleStringProperty("0.00%");
    private transient final StringProperty volumeProperty       = new SimpleStringProperty("—");
    private transient final ObjectProperty<BigDecimal> lastPriceObj = new SimpleObjectProperty<>();

    private volatile BigDecimal lastPrice;
    private volatile BigDecimal priceChange24h;
    private volatile BigDecimal volume24h;
    private volatile long lastUpdateMs;

    public TradingPair() {}

    public TradingPair(String symbol, String baseAsset, String quoteAsset) {
        this.symbol = symbol;
        this.baseAsset = baseAsset;
        this.quoteAsset = quoteAsset;
        this.active = true;
    }

    public void updatePrice(BigDecimal price, BigDecimal changePercent, BigDecimal volume) {
        this.lastPrice = price;
        this.priceChange24h = changePercent;
        this.volume24h = volume;
        this.lastUpdateMs = System.currentTimeMillis();

        javafx.application.Platform.runLater(() -> {
            currentPriceProperty.set(price != null ? "$" + price.toPlainString() : "—");
            if (changePercent != null) {
                String sign = changePercent.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
                priceChangeProperty.set(sign + changePercent.toPlainString() + "%");
            }
            if (volume != null) {
                volumeProperty.set(formatVolume(volume));
            }
            lastPriceObj.set(price);
        });
    }

    private String formatVolume(BigDecimal vol) {
        double v = vol.doubleValue();
        if (v >= 1_000_000_000) return String.format("%.2fB", v / 1_000_000_000);
        if (v >= 1_000_000) return String.format("%.2fM", v / 1_000_000);
        if (v >= 1_000) return String.format("%.2fK", v / 1_000);
        return vol.toPlainString();
    }

    @Override
    public String toString() { return symbol; }

    // Observable property getters
    public StringProperty currentPriceProperty() { return currentPriceProperty; }
    public StringProperty priceChangeProperty() { return priceChangeProperty; }
    public StringProperty volumeProperty() { return volumeProperty; }
    public ObjectProperty<BigDecimal> lastPriceObjProperty() { return lastPriceObj; }

    // Getters & Setters
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getSymbol() { return symbol; }
    public void setSymbol(String symbol) { this.symbol = symbol; }
    public String getBaseAsset() { return baseAsset; }
    public void setBaseAsset(String baseAsset) { this.baseAsset = baseAsset; }
    public String getQuoteAsset() { return quoteAsset; }
    public void setQuoteAsset(String quoteAsset) { this.quoteAsset = quoteAsset; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public BigDecimal getLastPrice() { return lastPrice; }
    public void setLastPrice(BigDecimal lastPrice) { this.lastPrice = lastPrice; }
    public BigDecimal getPriceChange24h() { return priceChange24h; }
    public void setPriceChange24h(BigDecimal priceChange24h) { this.priceChange24h = priceChange24h; }
    public BigDecimal getVolume24h() { return volume24h; }
    public void setVolume24h(BigDecimal volume24h) { this.volume24h = volume24h; }
    public long getLastUpdateMs() { return lastUpdateMs; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
