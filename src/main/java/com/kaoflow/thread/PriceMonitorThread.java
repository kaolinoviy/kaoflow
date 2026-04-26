package com.kaoflow.thread;

import com.kaoflow.database.CandleDao;
import com.kaoflow.database.TradingPairDao;
import com.kaoflow.model.Candle;
import com.kaoflow.model.TradingPair;
import com.kaoflow.websocket.BinanceWebSocketClient;
import com.kaoflow.websocket.BinanceWebSocketClient.KlineData;
import com.kaoflow.websocket.BinanceWebSocketClient.TickerData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;

/**
 * Manages the Binance WebSocket connection and distributes price/candle updates
 * to registered listeners (UI and analysis threads).
 *
 * <p>This thread owns the WS client lifecycle and persists closed candles to DB.</p>
 */
public class PriceMonitorThread extends Thread {

    private static final Logger log = LoggerFactory.getLogger(PriceMonitorThread.class);

    private final Map<String, TradingPair>       pairRegistry   = new ConcurrentHashMap<>();
    private final List<BiConsumer<String, TickerData>> tickerListeners = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<String, KlineData>>  klineListeners  = new CopyOnWriteArrayList<>();

    // Buffer of in-progress candles (not yet closed)
    private final Map<String, Map<String, Candle>> openCandles = new ConcurrentHashMap<>();

    private final BinanceWebSocketClient wsClient = new BinanceWebSocketClient();
    private final TradingPairDao pairDao  = new TradingPairDao();
    private final CandleDao      candleDao = new CandleDao();

    private final BlockingQueue<Runnable> persistQueue = new LinkedBlockingQueue<>(5000);
    private Thread persistWorker;

    private volatile boolean running = false;

    public PriceMonitorThread() {
        super("kaoflow-price-monitor");
        setDaemon(true);
    }

    public void registerPair(TradingPair pair) {
        pairRegistry.put(pair.getSymbol(), pair);
        openCandles.put(pair.getSymbol(), new ConcurrentHashMap<>());
    }

    public void addTickerListener(BiConsumer<String, TickerData> listener) {
        tickerListeners.add(listener);
    }

    public void addKlineListener(BiConsumer<String, KlineData> listener) {
        klineListeners.add(listener);
    }

    @Override
    public void run() {
        running = true;
        startPersistWorker();

        String[] symbols = pairRegistry.keySet().toArray(new String[0]);
        if (symbols.length == 0) {
            log.warn("No trading pairs registered — price monitor idle");
            return;
        }

        wsClient.onTicker((symbol, td) -> {
            TradingPair pair = pairRegistry.get(symbol);
            if (pair != null) {
                pair.updatePrice(td.lastPrice, td.priceChangePercent, td.volume);
                persistQueue.offer(() -> {
                    try {
                        pairDao.updatePrice(pair.getId(), td.lastPrice, td.priceChangePercent, td.volume);
                    } catch (SQLException e) {
                        log.debug("Price persist error: {}", e.getMessage());
                    }
                });
            }
            tickerListeners.forEach(l -> l.accept(symbol, td));
        });

        wsClient.onKline((symbol, kd) -> {
            updateOpenCandle(symbol, kd);
            klineListeners.forEach(l -> l.accept(symbol, kd));

            if (kd.isClosed) {
                TradingPair pair = pairRegistry.get(symbol);
                if (pair != null) {
                    Candle candle = buildCandle(pair.getId(), kd);
                    persistQueue.offer(() -> {
                        try {
                            candleDao.batchInsert(List.of(candle));
                        } catch (SQLException e) {
                            log.debug("Candle persist error: {}", e.getMessage());
                        }
                    });
                }
            }
        });

        wsClient.onConnected(() -> log.info("Market data feed: LIVE"));
        wsClient.onDisconnected(() -> {
            if (running) log.warn("Market data feed: RECONNECTING...");
        });

        wsClient.connect(symbols);

        // Keep thread alive while running
        try {
            while (running && !isInterrupted()) {
                Thread.sleep(5000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            wsClient.disconnect();
            running = false;
        }
    }

    private void updateOpenCandle(String symbol, KlineData kd) {
        Map<String, Candle> byInterval = openCandles.computeIfAbsent(symbol, k -> new ConcurrentHashMap<>());
        TradingPair pair = pairRegistry.get(symbol);
        if (pair == null) return;
        Candle c = buildCandle(pair.getId(), kd);
        byInterval.put(kd.interval, c);
    }

    private Candle buildCandle(long pairId, KlineData kd) {
        Candle c = new Candle(kd.openTime, kd.open, kd.high, kd.low, kd.close, kd.volume, kd.closeTime);
        c.setPairId(pairId);
        c.setIntervalType(kd.interval);
        c.setClosed(kd.isClosed);
        return c;
    }

    private void startPersistWorker() {
        persistWorker = Thread.ofVirtual().name("kaoflow-db-persist").start(() -> {
            while (running || !persistQueue.isEmpty()) {
                try {
                    Runnable task = persistQueue.poll(1, TimeUnit.SECONDS);
                    if (task != null) task.run();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        });
    }

    public Candle getOpenCandle(String symbol, String interval) {
        Map<String, Candle> byInterval = openCandles.get(symbol);
        return byInterval != null ? byInterval.get(interval) : null;
    }

    public void shutdown() {
        running = false;
        wsClient.disconnect();
        if (persistWorker != null) persistWorker.interrupt();
        interrupt();
    }

    public boolean isRunning() { return running; }
    public boolean isWsConnected() { return wsClient.isRunning(); }
}
