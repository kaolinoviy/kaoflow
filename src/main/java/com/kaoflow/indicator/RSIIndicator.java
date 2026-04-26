package com.kaoflow.indicator;

import com.kaoflow.model.Candle;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Relative Strength Index (RSI) indicator.
 * Classic Wilder smoothing (SMMA / RMA).
 */
public class RSIIndicator extends BaseIndicator {

    private final BigDecimal oversold;
    private final BigDecimal overbought;

    public RSIIndicator(int period, double oversold, double overbought) {
        super("RSI", period);
        this.oversold   = BigDecimal.valueOf(oversold);
        this.overbought = BigDecimal.valueOf(overbought);
    }

    public RSIIndicator() {
        this(14, 30.0, 70.0);
    }

    @Override
    public IndicatorResult calculate(List<Candle> candles) {
        IndicatorResult result = new IndicatorResult(getName());
        if (candles == null || candles.size() < period + 1) {
            return result.withSignal(IndicatorResult.Signal.NEUTRAL)
                         .withDescription("Not enough data (need " + (period + 1) + ")");
        }

        List<BigDecimal> closes = closePrices(candles);

        // First average gain/loss (simple average over first `period` changes)
        BigDecimal avgGain = BigDecimal.ZERO;
        BigDecimal avgLoss = BigDecimal.ZERO;
        for (int i = 1; i <= period; i++) {
            BigDecimal change = closes.get(i).subtract(closes.get(i - 1));
            if (change.compareTo(BigDecimal.ZERO) > 0) {
                avgGain = avgGain.add(change);
            } else {
                avgLoss = avgLoss.add(change.abs());
            }
        }
        avgGain = avgGain.divide(BigDecimal.valueOf(period), SCALE, RoundingMode.HALF_UP);
        avgLoss = avgLoss.divide(BigDecimal.valueOf(period), SCALE, RoundingMode.HALF_UP);

        // Wilder smoothing for the rest
        BigDecimal periodBd = BigDecimal.valueOf(period);
        for (int i = period + 1; i < closes.size(); i++) {
            BigDecimal change = closes.get(i).subtract(closes.get(i - 1));
            BigDecimal gain = change.compareTo(BigDecimal.ZERO) > 0 ? change : BigDecimal.ZERO;
            BigDecimal loss = change.compareTo(BigDecimal.ZERO) < 0 ? change.abs() : BigDecimal.ZERO;

            avgGain = avgGain.multiply(periodBd.subtract(BigDecimal.ONE))
                             .add(gain)
                             .divide(periodBd, SCALE, RoundingMode.HALF_UP);
            avgLoss = avgLoss.multiply(periodBd.subtract(BigDecimal.ONE))
                             .add(loss)
                             .divide(periodBd, SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal rsi;
        if (avgLoss.compareTo(BigDecimal.ZERO) == 0) {
            rsi = BigDecimal.valueOf(100);
        } else {
            BigDecimal rs = avgGain.divide(avgLoss, SCALE, RoundingMode.HALF_UP);
            rsi = BigDecimal.valueOf(100)
                            .subtract(BigDecimal.valueOf(100)
                            .divide(BigDecimal.ONE.add(rs), SCALE, RoundingMode.HALF_UP));
        }
        rsi = rsi.setScale(2, RoundingMode.HALF_UP);

        result.put("rsi", rsi);
        result.put("oversold", oversold);
        result.put("overbought", overbought);

        IndicatorResult.Signal sig;
        String desc;
        if (rsi.compareTo(oversold) <= 0) {
            sig  = IndicatorResult.Signal.BUY;
            desc = "RSI " + rsi + " — oversold zone, potential reversal up";
        } else if (rsi.compareTo(overbought) >= 0) {
            sig  = IndicatorResult.Signal.SELL;
            desc = "RSI " + rsi + " — overbought zone, potential reversal down";
        } else {
            sig  = IndicatorResult.Signal.NEUTRAL;
            desc = "RSI " + rsi + " — neutral";
        }

        return result.withSignal(sig).withDescription(desc);
    }
}
