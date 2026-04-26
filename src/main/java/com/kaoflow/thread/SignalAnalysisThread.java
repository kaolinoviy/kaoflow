package com.kaoflow.thread;

import com.kaoflow.database.CandleDao;
import com.kaoflow.database.SignalDao;
import com.kaoflow.indicator.*;
import com.kaoflow.model.*;
import com.kaoflow.util.ConfigManager;
import com.kaoflow.websocket.BinanceWebSocketClient.KlineData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Analysis thread for a single trading pair.
 * Runs on closed 15m candles, applies multi-indicator scoring,
 * and fires signal events when confidence threshold is reached.
 *
 * <p>One instance per trading pair — launched by {@link ThreadPoolManager}.</p>
 */
public class SignalAnalysisThread implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(SignalAnalysisThread.class);

    private final TradingPair pair;
    private final CandleDao   candleDao  = new CandleDao();
    private final SignalDao    signalDao  = new SignalDao();
    private final ConfigManager config    = ConfigManager.getInstance();

    private final RSIIndicator           rsi = new RSIIndicator();
    private final MACDIndicator         macd = new MACDIndicator();
    private final BollingerBandsIndicator bb = new BollingerBandsIndicator();

    // Listeners that receive generated signals
    private final List<Consumer<Signal>> signalListeners = new CopyOnWriteArrayList<>();

    // Track last signal time per pair to enforce cooldown
    private volatile LocalDateTime lastSignalTime = LocalDateTime.MIN;

    // Candle queue — analysis thread processes closed 15m candles from this queue
    private final BlockingQueue<KlineData> candleQueue = new LinkedBlockingQueue<>(200);

    private volatile boolean active = true;

    public SignalAnalysisThread(TradingPair pair) {
        this.pair = pair;
    }

    public void enqueueCandle(KlineData kd) {
        if (kd.isClosed && "15m".equals(kd.interval)) {
            candleQueue.offer(kd);
        }
    }

    public void addSignalListener(Consumer<Signal> listener) {
        signalListeners.add(listener);
    }

    @Override
    public void run() {
        log.info("Analysis thread started for {}", pair.getSymbol());

        while (active && !Thread.currentThread().isInterrupted()) {
            try {
                KlineData kd = candleQueue.poll(5, TimeUnit.SECONDS);
                if (kd == null) continue;

                analyze();

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Analysis error for {}: {}", pair.getSymbol(), e.getMessage(), e);
            }
        }
        log.info("Analysis thread stopped for {}", pair.getSymbol());
    }

    private void analyze() throws SQLException {
        int cooldownMinutes = config.getInt("signal.cooldown.minutes", 30);
        if (lastSignalTime.plusMinutes(cooldownMinutes).isAfter(LocalDateTime.now())) {
            return; // cooldown active
        }

        // Load last 100 candles (enough for MACD + signal line = 35 bars, RSI = 15, BB = 20)
        List<Candle> candles = candleDao.findRecent(pair.getId(), "15m", 100);
        if (candles.size() < 50) {
            log.debug("{}: not enough candles yet ({})", pair.getSymbol(), candles.size());
            return;
        }

        IndicatorResult rsiResult  = rsi.calculate(candles);
        IndicatorResult macdResult = macd.calculate(candles);
        IndicatorResult bbResult   = bb.calculate(candles);

        int score = computeScore(rsiResult, macdResult, bbResult);
        int minConfidence = config.getInt("signal.min.confidence", 65);

        if (Math.abs(score) < minConfidence) return;

        Signal.Type type = score > 0 ? Signal.Type.LONG : Signal.Type.SHORT;
        BigDecimal entryPrice = pair.getLastPrice();
        if (entryPrice == null || entryPrice.compareTo(BigDecimal.ZERO) == 0) return;

        BigDecimal tp = calcTakeProfit(entryPrice, type);
        BigDecimal sl = calcStopLoss(entryPrice, type);

        String indicatorsSnapshot = buildIndicatorsJson(rsiResult, macdResult, bbResult);

        Signal signal = new Signal(pair, type, entryPrice, tp, sl, Math.abs(score));
        signal.setIndicatorsData(indicatorsSnapshot);
        signal.setNotes("Auto-generated: RSI=" + rsiResult.get("rsi") +
                        ", MACD=" + macdResult.get("histogram") +
                        ", BB%B=" + bbResult.get("percentB"));

        long id = signalDao.insert(signal);
        signal.setId(id);
        lastSignalTime = LocalDateTime.now();

        log.info("Signal generated: {} {} @{} conf={}%", pair.getSymbol(), type, entryPrice, Math.abs(score));
        signalListeners.forEach(l -> l.accept(signal));
    }

    /**
     * Combines indicator signals into a [-100, +100] score.
     * Positive = bullish, Negative = bearish.
     */
    private int computeScore(IndicatorResult rsiRes, IndicatorResult macdRes, IndicatorResult bbRes) {
        int score = 0;

        // RSI weight: 35
        if (rsiRes.isBullish()) score += 35;
        else if (rsiRes.isBearish()) score -= 35;

        // MACD weight: 40
        if (macdRes.isBullish()) score += 40;
        else if (macdRes.isBearish()) score -= 40;

        // BB weight: 25
        if (bbRes.isBullish()) score += 25;
        else if (bbRes.isBearish()) score -= 25;

        return score;
    }

    private BigDecimal calcTakeProfit(BigDecimal entry, Signal.Type type) {
        // TP = 2% move in signal direction
        BigDecimal pct = BigDecimal.valueOf(0.02);
        return type == Signal.Type.LONG
            ? entry.multiply(BigDecimal.ONE.add(pct)).setScale(entry.scale(), RoundingMode.HALF_UP)
            : entry.multiply(BigDecimal.ONE.subtract(pct)).setScale(entry.scale(), RoundingMode.HALF_UP);
    }

    private BigDecimal calcStopLoss(BigDecimal entry, Signal.Type type) {
        // SL = 1% move against signal direction (R/R = 2:1)
        BigDecimal pct = BigDecimal.valueOf(0.01);
        return type == Signal.Type.LONG
            ? entry.multiply(BigDecimal.ONE.subtract(pct)).setScale(entry.scale(), RoundingMode.HALF_UP)
            : entry.multiply(BigDecimal.ONE.add(pct)).setScale(entry.scale(), RoundingMode.HALF_UP);
    }

    private String buildIndicatorsJson(IndicatorResult... results) {
        StringBuilder sb = new StringBuilder("{");
        for (IndicatorResult r : results) {
            sb.append("\"").append(r.getIndicatorName()).append("\":{");
            r.getValues().forEach((k, v) -> sb.append("\"").append(k).append("\":").append(v).append(","));
            sb.append("\"signal\":\"").append(r.getSignal()).append("\"");
            sb.append("},");
        }
        sb.append("}");
        return sb.toString();
    }

    public void stop() {
        active = false;
    }

    public TradingPair getPair() { return pair; }
}
