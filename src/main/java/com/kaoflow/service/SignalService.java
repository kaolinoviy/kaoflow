package com.kaoflow.service;

import com.kaoflow.database.SignalDao;
import com.kaoflow.database.TradingPairDao;
import com.kaoflow.model.Signal;
import com.kaoflow.model.TradingPair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Business logic layer for signals.
 * Wraps SignalDao and provides computed analytics.
 */
public class SignalService {

    private static final Logger log = LoggerFactory.getLogger(SignalService.class);

    private final SignalDao       signalDao  = new SignalDao();
    private final TradingPairDao  pairDao    = new TradingPairDao();

    public Signal createManual(String symbol, Signal.Type type, BigDecimal entryPrice,
                               BigDecimal takeProfit, BigDecimal stopLoss,
                               int leverage, int confidence, String notes) {
        try {
            TradingPair pair = pairDao.findBySymbol(symbol)
                .orElseThrow(() -> new IllegalArgumentException("Unknown pair: " + symbol));

            Signal signal = new Signal(pair, type, entryPrice, takeProfit, stopLoss, confidence);
            signal.setLeverage(leverage);
            signal.setNotes(notes);

            long id = signalDao.insert(signal);
            log.info("Manual signal created: id={} {} {} @{}", id, symbol, type, entryPrice);
            return signal;
        } catch (SQLException e) {
            log.error("Create signal failed: {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    public void closeSignal(long signalId, Signal.Status status, BigDecimal closePrice) {
        try {
            Signal signal = signalDao.findById(signalId)
                .orElseThrow(() -> new IllegalArgumentException("Signal not found: " + signalId));
            signal.close(status, closePrice);
            signalDao.update(signal);
            log.info("Signal {} closed: {} pnl={}", signalId, status, signal.getPnlPercent());
        } catch (SQLException e) {
            log.error("Close signal failed: {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    public List<Signal> getAll(int limit, int offset) {
        try { return signalDao.findAll(limit, offset); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    public List<Signal> getActive() {
        try { return signalDao.findActive(); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    public List<Signal> getByDateRange(LocalDateTime from, LocalDateTime to) {
        try { return signalDao.findByDateRange(from, to); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    public Optional<Signal> getById(long id) {
        try { return signalDao.findById(id); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    // ─── Analytics ────────────────────────────────────────────────────────────

    public AnalyticsSnapshot getAnalytics() {
        try {
            long total   = signalDao.countByStatus(Signal.Status.ACTIVE)
                         + signalDao.countByStatus(Signal.Status.CLOSED_TP)
                         + signalDao.countByStatus(Signal.Status.CLOSED_SL)
                         + signalDao.countByStatus(Signal.Status.CLOSED_MANUAL)
                         + signalDao.countByStatus(Signal.Status.EXPIRED);
            long tp      = signalDao.countByStatus(Signal.Status.CLOSED_TP);
            long sl      = signalDao.countByStatus(Signal.Status.CLOSED_SL);
            long active  = signalDao.countByStatus(Signal.Status.ACTIVE);
            BigDecimal avgPnl = signalDao.avgPnlPercent();

            long closed  = tp + sl + signalDao.countByStatus(Signal.Status.CLOSED_MANUAL);
            double winRate = closed > 0 ? (double) tp / closed * 100.0 : 0.0;

            return new AnalyticsSnapshot(total, active, tp, sl, winRate, avgPnl);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Compute TreeMap<P&L %, Signal> — sorted by profitability for display.
     */
    public TreeMap<BigDecimal, Signal> getSignalsByPnl() {
        try {
            List<Signal> signals = signalDao.findAll(500, 0);
            TreeMap<BigDecimal, Signal> sorted = new TreeMap<>(Comparator.reverseOrder());
            for (Signal s : signals) {
                if (s.getPnlPercent() != null) {
                    sorted.put(s.getPnlPercent().setScale(4, RoundingMode.HALF_UP), s);
                }
            }
            return sorted;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // ─── Inner analytics record ───────────────────────────────────────────────

    public record AnalyticsSnapshot(
        long total,
        long active,
        long closedTp,
        long closedSl,
        double winRate,
        BigDecimal avgPnl
    ) {}
}
