package com.kaoflow.indicator;

import com.kaoflow.model.Candle;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;

/**
 * Abstract base class for all technical indicators.
 * Provides common utility methods (SMA, EMA, stddev) and enforces the contract.
 */
public abstract class BaseIndicator {

    protected static final MathContext MC = new MathContext(10, RoundingMode.HALF_UP);
    protected static final int SCALE = 6;

    protected final String name;
    protected final int period;

    protected BaseIndicator(String name, int period) {
        this.name = name;
        this.period = period;
    }

    /**
     * Calculate the indicator value from the given candle list.
     * Candles are ordered oldest → newest.
     */
    public abstract IndicatorResult calculate(List<Candle> candles);

    public String getName() { return name; }
    public int getPeriod() { return period; }

    // ─── Shared math utilities ────────────────────────────────────────────────

    protected BigDecimal sma(List<BigDecimal> values, int periods) {
        if (values.size() < periods) return null;
        List<BigDecimal> slice = values.subList(values.size() - periods, values.size());
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal v : slice) sum = sum.add(v);
        return sum.divide(BigDecimal.valueOf(periods), SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Calculate a full EMA series from the values list, starting at index {@code offset}.
     * Returns the last EMA value.
     */
    protected BigDecimal ema(List<BigDecimal> values, int periods) {
        if (values.size() < periods) return null;
        BigDecimal multiplier = BigDecimal.valueOf(2.0 / (periods + 1));
        BigDecimal ema = sma(values.subList(0, periods), periods);
        if (ema == null) return null;
        for (int i = periods; i < values.size(); i++) {
            ema = values.get(i).subtract(ema)
                        .multiply(multiplier, MC)
                        .add(ema);
        }
        return ema.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Returns the EMA series (all values after the initial SMA seed).
     */
    protected BigDecimal[] emaFull(List<BigDecimal> values, int periods) {
        if (values.size() < periods) return null;
        BigDecimal multiplier = BigDecimal.valueOf(2.0 / (periods + 1));
        BigDecimal current = sma(values.subList(0, periods), periods);
        if (current == null) return null;

        int count = values.size() - periods + 1;
        BigDecimal[] result = new BigDecimal[count];
        result[0] = current;

        for (int i = periods; i < values.size(); i++) {
            current = values.get(i).subtract(current)
                            .multiply(multiplier, MC)
                            .add(current);
            result[i - periods + 1] = current.setScale(SCALE, RoundingMode.HALF_UP);
        }
        return result;
    }

    protected BigDecimal stdDev(List<BigDecimal> values, int periods) {
        if (values.size() < periods) return null;
        List<BigDecimal> slice = values.subList(values.size() - periods, values.size());
        BigDecimal mean = sma(values, periods);
        if (mean == null) return null;
        BigDecimal variance = BigDecimal.ZERO;
        for (BigDecimal v : slice) {
            BigDecimal diff = v.subtract(mean);
            variance = variance.add(diff.multiply(diff));
        }
        variance = variance.divide(BigDecimal.valueOf(periods), SCALE, RoundingMode.HALF_UP);
        return BigDecimal.valueOf(Math.sqrt(variance.doubleValue()))
                         .setScale(SCALE, RoundingMode.HALF_UP);
    }

    protected List<BigDecimal> closePrices(List<Candle> candles) {
        return candles.stream().map(Candle::getClose).toList();
    }
}
