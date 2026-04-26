package com.kaoflow.indicator;

import com.kaoflow.model.Candle;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * MACD — Moving Average Convergence/Divergence.
 * Standard parameters: fast=12, slow=26, signal=9.
 */
public class MACDIndicator extends BaseIndicator {

    private final int fastPeriod;
    private final int slowPeriod;
    private final int signalPeriod;

    public MACDIndicator(int fastPeriod, int slowPeriod, int signalPeriod) {
        super("MACD", slowPeriod);
        this.fastPeriod   = fastPeriod;
        this.slowPeriod   = slowPeriod;
        this.signalPeriod = signalPeriod;
    }

    public MACDIndicator() {
        this(12, 26, 9);
    }

    @Override
    public IndicatorResult calculate(List<Candle> candles) {
        IndicatorResult result = new IndicatorResult(getName());
        int required = slowPeriod + signalPeriod - 1;
        if (candles == null || candles.size() < required) {
            return result.withSignal(IndicatorResult.Signal.NEUTRAL)
                         .withDescription("Not enough data (need " + required + ")");
        }

        List<BigDecimal> closes = closePrices(candles);

        BigDecimal[] fastEma = emaFull(closes, fastPeriod);
        BigDecimal[] slowEma = emaFull(closes, slowPeriod);
        if (fastEma == null || slowEma == null) {
            return result.withSignal(IndicatorResult.Signal.NEUTRAL).withDescription("EMA error");
        }

        // Align: slowEma starts at index (slowPeriod-1), fastEma starts at (fastPeriod-1)
        // After emaFull, slowEma[0] is the SMA seed, same for fastEma.
        // Offset = slowPeriod - fastPeriod (since slowEma is shorter array)
        int offset = slowPeriod - fastPeriod;
        int macdLen = slowEma.length;

        BigDecimal[] macdLine = new BigDecimal[macdLen];
        for (int i = 0; i < macdLen; i++) {
            macdLine[i] = fastEma[i + offset].subtract(slowEma[i]);
        }

        // Signal line = EMA(macdLine, signalPeriod)
        if (macdLen < signalPeriod) {
            return result.withSignal(IndicatorResult.Signal.NEUTRAL).withDescription("MACD not enough for signal");
        }

        BigDecimal signalMult = BigDecimal.valueOf(2.0 / (signalPeriod + 1));
        BigDecimal sigLine = BigDecimal.ZERO;
        for (int i = 0; i < signalPeriod; i++) sigLine = sigLine.add(macdLine[i]);
        sigLine = sigLine.divide(BigDecimal.valueOf(signalPeriod), SCALE, RoundingMode.HALF_UP);

        for (int i = signalPeriod; i < macdLen; i++) {
            sigLine = macdLine[i].subtract(sigLine)
                                 .multiply(signalMult, MC)
                                 .add(sigLine);
        }
        sigLine = sigLine.setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal macdVal   = macdLine[macdLen - 1].setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal histogram = macdVal.subtract(sigLine).setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal prevHistogram = (macdLen >= 2)
            ? macdLine[macdLen - 2].subtract(sigLine).setScale(SCALE, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        result.put("macd", macdVal);
        result.put("signal", sigLine);
        result.put("histogram", histogram);

        IndicatorResult.Signal sig;
        String desc;

        boolean bullishCross = prevHistogram.compareTo(BigDecimal.ZERO) < 0
                               && histogram.compareTo(BigDecimal.ZERO) > 0;
        boolean bearishCross = prevHistogram.compareTo(BigDecimal.ZERO) > 0
                               && histogram.compareTo(BigDecimal.ZERO) < 0;

        if (bullishCross) {
            sig  = IndicatorResult.Signal.BUY;
            desc = "MACD bullish crossover — histogram turned positive";
        } else if (bearishCross) {
            sig  = IndicatorResult.Signal.SELL;
            desc = "MACD bearish crossover — histogram turned negative";
        } else if (histogram.compareTo(BigDecimal.ZERO) > 0) {
            sig  = IndicatorResult.Signal.BUY;
            desc = "MACD histogram positive (" + histogram + ")";
        } else {
            sig  = IndicatorResult.Signal.SELL;
            desc = "MACD histogram negative (" + histogram + ")";
        }

        return result.withSignal(sig).withDescription(desc);
    }
}
