package com.kaoflow.indicator;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Holds the output values produced by a technical indicator calculation.
 */
public class IndicatorResult {

    public enum Signal { BUY, SELL, NEUTRAL }

    private final String indicatorName;
    private final Map<String, BigDecimal> values = new HashMap<>();
    private Signal signal = Signal.NEUTRAL;
    private String description;

    public IndicatorResult(String indicatorName) {
        this.indicatorName = indicatorName;
    }

    public IndicatorResult put(String key, BigDecimal value) {
        values.put(key, value);
        return this;
    }

    public BigDecimal get(String key) {
        return values.get(key);
    }

    public IndicatorResult withSignal(Signal signal) {
        this.signal = signal;
        return this;
    }

    public IndicatorResult withDescription(String description) {
        this.description = description;
        return this;
    }

    public boolean isBullish() { return signal == Signal.BUY; }
    public boolean isBearish() { return signal == Signal.SELL; }

    public String getIndicatorName() { return indicatorName; }
    public Signal getSignal() { return signal; }
    public String getDescription() { return description; }
    public Map<String, BigDecimal> getValues() { return Map.copyOf(values); }

    @Override
    public String toString() {
        return indicatorName + " → " + signal + " " + values;
    }
}
