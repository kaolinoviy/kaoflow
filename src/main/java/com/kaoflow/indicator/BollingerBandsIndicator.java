package com.kaoflow.indicator;

import com.kaoflow.model.Candle;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Bollinger Bands indicator.
 * Standard parameters: period=20, multiplier=2.0.
 */
public class BollingerBandsIndicator extends BaseIndicator {

    private final double multiplier;

    public BollingerBandsIndicator(int period, double multiplier) {
        super("BollingerBands", period);
        this.multiplier = multiplier;
    }

    public BollingerBandsIndicator() {
        this(20, 2.0);
    }

    @Override
    public IndicatorResult calculate(List<Candle> candles) {
        IndicatorResult result = new IndicatorResult(getName());
        if (candles == null || candles.size() < period) {
            return result.withSignal(IndicatorResult.Signal.NEUTRAL)
                         .withDescription("Not enough data (need " + period + ")");
        }

        List<BigDecimal> closes = closePrices(candles);
        BigDecimal middle = sma(closes, period);
        BigDecimal std    = stdDev(closes, period);

        if (middle == null || std == null) {
            return result.withSignal(IndicatorResult.Signal.NEUTRAL).withDescription("Calculation error");
        }

        BigDecimal multBd = BigDecimal.valueOf(multiplier);
        BigDecimal upper  = middle.add(std.multiply(multBd)).setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal lower  = middle.subtract(std.multiply(multBd)).setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal lastClose = closes.get(closes.size() - 1);

        // Bandwidth: (upper - lower) / middle
        BigDecimal bandwidth = upper.subtract(lower)
                                    .divide(middle, SCALE, RoundingMode.HALF_UP)
                                    .multiply(BigDecimal.valueOf(100))
                                    .setScale(2, RoundingMode.HALF_UP);

        // %B: (close - lower) / (upper - lower)
        BigDecimal range = upper.subtract(lower);
        BigDecimal percentB = range.compareTo(BigDecimal.ZERO) == 0
            ? BigDecimal.valueOf(0.5)
            : lastClose.subtract(lower).divide(range, SCALE, RoundingMode.HALF_UP);

        result.put("upper",      upper);
        result.put("middle",     middle);
        result.put("lower",      lower);
        result.put("bandwidth",  bandwidth);
        result.put("percentB",   percentB.setScale(4, RoundingMode.HALF_UP));
        result.put("lastClose",  lastClose);

        IndicatorResult.Signal sig;
        String desc;

        if (lastClose.compareTo(lower) <= 0) {
            sig  = IndicatorResult.Signal.BUY;
            desc = "Price at/below lower BB — potential bounce up. BB[" + lower.toPlainString() + " / " + middle.toPlainString() + " / " + upper.toPlainString() + "]";
        } else if (lastClose.compareTo(upper) >= 0) {
            sig  = IndicatorResult.Signal.SELL;
            desc = "Price at/above upper BB — potential reversal down. BB[" + lower.toPlainString() + " / " + middle.toPlainString() + " / " + upper.toPlainString() + "]";
        } else {
            sig  = IndicatorResult.Signal.NEUTRAL;
            desc = "Price inside BB. %B=" + percentB.setScale(2, RoundingMode.HALF_UP) + " BW=" + bandwidth + "%";
        }

        return result.withSignal(sig).withDescription(desc);
    }
}
