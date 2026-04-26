package com.kaoflow.thread;

import com.kaoflow.database.TradingPairDao;
import com.kaoflow.model.Signal;
import com.kaoflow.model.TradingPair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Central manager for all background threads.
 *
 * <ul>
 *   <li>{@link PriceMonitorThread}  — one instance, manages WS connection</li>
 *   <li>{@link SignalAnalysisThread} — one per active trading pair</li>
 * </ul>
 */
public class ThreadPoolManager {

    private static final Logger log = LoggerFactory.getLogger(ThreadPoolManager.class);
    private static ThreadPoolManager instance;

    private PriceMonitorThread priceMonitor;
    private final Map<String, SignalAnalysisThread> analysisThreads = new ConcurrentHashMap<>();
    private final ExecutorService analysisPool;

    private final List<Consumer<Signal>> globalSignalListeners = new CopyOnWriteArrayList<>();

    private ThreadPoolManager() {
        analysisPool = new ThreadPoolExecutor(
            5, 20, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(100),
            r -> {
                Thread t = new Thread(r);
                t.setName("kaoflow-analysis-" + t.threadId());
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
        );
    }

    public static synchronized ThreadPoolManager getInstance() {
        if (instance == null) instance = new ThreadPoolManager();
        return instance;
    }

    public void start() {
        try {
            TradingPairDao pairDao = new TradingPairDao();
            List<TradingPair> pairs = pairDao.findAllActive();

            priceMonitor = new PriceMonitorThread();

            for (TradingPair pair : pairs) {
                priceMonitor.registerPair(pair);

                SignalAnalysisThread analysisThread = new SignalAnalysisThread(pair);
                analysisThread.addSignalListener(sig -> globalSignalListeners.forEach(l -> l.accept(sig)));
                analysisThreads.put(pair.getSymbol(), analysisThread);

                // Wire kline events → analysis thread queue
                priceMonitor.addKlineListener((sym, kd) -> {
                    if (sym.equals(pair.getSymbol())) {
                        SignalAnalysisThread at = analysisThreads.get(sym);
                        if (at != null) at.enqueueCandle(kd);
                    }
                });

                analysisPool.submit(analysisThread);
                log.info("Analysis thread submitted for {}", pair.getSymbol());
            }

            priceMonitor.start();
            log.info("ThreadPoolManager started — monitoring {} pairs", pairs.size());

        } catch (SQLException e) {
            log.error("Failed to initialize thread pool: {}", e.getMessage(), e);
            throw new RuntimeException("ThreadPoolManager init failed", e);
        }
    }

    public void addSignalListener(Consumer<Signal> listener) {
        globalSignalListeners.add(listener);
    }

    public void shutdown() {
        log.info("Shutting down thread pool...");
        analysisThreads.values().forEach(SignalAnalysisThread::stop);
        analysisPool.shutdown();
        try {
            if (!analysisPool.awaitTermination(10, TimeUnit.SECONDS)) {
                analysisPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            analysisPool.shutdownNow();
            Thread.currentThread().interrupt();
        }
        if (priceMonitor != null) priceMonitor.shutdown();
        log.info("Thread pool shut down");
    }

    public PriceMonitorThread getPriceMonitor() { return priceMonitor; }

    public Map<String, SignalAnalysisThread> getAnalysisThreads() {
        return Collections.unmodifiableMap(analysisThreads);
    }

    public boolean isRunning() {
        return priceMonitor != null && priceMonitor.isRunning();
    }
}
