package com.kaoflow.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kaoflow.util.ConfigManager;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * WebSocket client connecting to Binance combined stream.
 * Subscribes to mini-ticker and kline (1m) streams for the configured pairs.
 *
 * <p>Uses OkHttp WebSocket. Implements automatic reconnection with exponential backoff.</p>
 */
public class BinanceWebSocketClient {

    private static final Logger log = LoggerFactory.getLogger(BinanceWebSocketClient.class);

    private static final int MAX_RECONNECT_DELAY_SEC = 60;
    private static final int INITIAL_RECONNECT_DELAY_SEC = 2;

    private final OkHttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();
    private final ConfigManager config = ConfigManager.getInstance();

    private WebSocket webSocket;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean intentionalClose = new AtomicBoolean(false);

    private int reconnectDelaySec = INITIAL_RECONNECT_DELAY_SEC;

    // Callbacks
    private BiConsumer<String, TickerData> tickerCallback;
    private BiConsumer<String, KlineData>  klineCallback;
    private Runnable onConnected;
    private Runnable onDisconnected;

    public BinanceWebSocketClient() {
        httpClient = new OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS) // no timeout on WS reads
            .build();
    }

    public void connect(String[] pairs) {
        if (running.get()) {
            log.warn("WebSocket already running");
            return;
        }
        intentionalClose.set(false);
        running.set(true);
        doConnect(pairs);
    }

    private void doConnect(String[] pairs) {
        String streams = buildStreamUrl(pairs);
        log.info("Connecting to Binance WebSocket: {}", streams);

        Request request = new Request.Builder().url(streams).build();
        webSocket = httpClient.newWebSocket(request, new WebSocketListener() {

            @Override
            public void onOpen(WebSocket ws, Response response) {
                log.info("Binance WebSocket connected");
                reconnectDelaySec = INITIAL_RECONNECT_DELAY_SEC;
                if (onConnected != null) onConnected.run();
            }

            @Override
            public void onMessage(WebSocket ws, String text) {
                handleMessage(text);
            }

            @Override
            public void onFailure(WebSocket ws, Throwable t, Response response) {
                log.error("WebSocket failure: {}", t.getMessage());
                if (!intentionalClose.get()) scheduleReconnect(pairs);
                if (onDisconnected != null) onDisconnected.run();
            }

            @Override
            public void onClosed(WebSocket ws, int code, String reason) {
                log.info("WebSocket closed: {} {}", code, reason);
                if (!intentionalClose.get()) scheduleReconnect(pairs);
                if (onDisconnected != null) onDisconnected.run();
            }
        });
    }

    private void scheduleReconnect(String[] pairs) {
        log.info("Reconnecting in {} seconds...", reconnectDelaySec);
        try { Thread.sleep(reconnectDelaySec * 1000L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        reconnectDelaySec = Math.min(reconnectDelaySec * 2, MAX_RECONNECT_DELAY_SEC);
        if (running.get() && !intentionalClose.get()) doConnect(pairs);
    }

    private String buildStreamUrl(String[] pairs) {
        StringBuilder sb = new StringBuilder(config.getBinanceWsUrl());
        sb.append("?streams=");
        StringJoiner sj = new StringJoiner("/");
        for (String pair : pairs) {
            String lower = pair.toLowerCase();
            sj.add(lower + "@miniTicker");
            sj.add(lower + "@kline_1m");
            sj.add(lower + "@kline_15m");
        }
        sb.append(sj);
        return sb.toString();
    }

    private void handleMessage(String text) {
        try {
            JsonNode root = mapper.readTree(text);
            JsonNode data = root.path("data");
            String stream = root.path("stream").asText("");

            if (stream.endsWith("@miniTicker")) {
                parseMiniTicker(data);
            } else if (stream.contains("@kline_")) {
                String interval = stream.contains("@kline_15m") ? "15m" : "1m";
                parseKline(data, interval);
            }
        } catch (Exception e) {
            log.debug("Message parse error: {}", e.getMessage());
        }
    }

    private void parseMiniTicker(JsonNode data) {
        if (tickerCallback == null) return;
        String symbol = data.path("s").asText();
        TickerData td = new TickerData();
        td.symbol    = symbol;
        td.lastPrice = new BigDecimal(data.path("c").asText("0"));
        td.openPrice = new BigDecimal(data.path("o").asText("0"));
        td.highPrice = new BigDecimal(data.path("h").asText("0"));
        td.lowPrice  = new BigDecimal(data.path("l").asText("0"));
        td.volume    = new BigDecimal(data.path("v").asText("0"));
        td.quoteVolume = new BigDecimal(data.path("q").asText("0"));

        if (td.openPrice.compareTo(BigDecimal.ZERO) != 0) {
            td.priceChangePercent = td.lastPrice.subtract(td.openPrice)
                .divide(td.openPrice, 6, java.math.RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(2, java.math.RoundingMode.HALF_UP);
        }
        tickerCallback.accept(symbol, td);
    }

    private void parseKline(JsonNode data, String interval) {
        if (klineCallback == null) return;
        JsonNode k = data.path("k");
        String symbol = data.path("s").asText();

        KlineData kd = new KlineData();
        kd.symbol    = symbol;
        kd.interval  = interval;
        kd.openTime  = k.path("t").asLong();
        kd.closeTime = k.path("T").asLong();
        kd.open      = new BigDecimal(k.path("o").asText("0"));
        kd.high      = new BigDecimal(k.path("h").asText("0"));
        kd.low       = new BigDecimal(k.path("l").asText("0"));
        kd.close     = new BigDecimal(k.path("c").asText("0"));
        kd.volume    = new BigDecimal(k.path("v").asText("0"));
        kd.isClosed  = k.path("x").asBoolean(false);
        klineCallback.accept(symbol, kd);
    }

    public void disconnect() {
        intentionalClose.set(true);
        running.set(false);
        if (webSocket != null) {
            webSocket.close(1000, "Graceful shutdown");
        }
    }

    public boolean isRunning() { return running.get(); }

    // Setters for callbacks
    public void onTicker(BiConsumer<String, TickerData> cb)   { this.tickerCallback = cb; }
    public void onKline(BiConsumer<String, KlineData> cb)     { this.klineCallback = cb; }
    public void onConnected(Runnable r)    { this.onConnected = r; }
    public void onDisconnected(Runnable r) { this.onDisconnected = r; }

    // ─── Data classes ─────────────────────────────────────────────────────────

    public static class TickerData {
        public String symbol;
        public BigDecimal lastPrice;
        public BigDecimal openPrice;
        public BigDecimal highPrice;
        public BigDecimal lowPrice;
        public BigDecimal volume;
        public BigDecimal quoteVolume;
        public BigDecimal priceChangePercent;
    }

    public static class KlineData {
        public String symbol;
        public String interval;
        public long openTime;
        public long closeTime;
        public BigDecimal open;
        public BigDecimal high;
        public BigDecimal low;
        public BigDecimal close;
        public BigDecimal volume;
        public boolean isClosed;
    }
}
