package com.kaoflow.ui.chart;

import com.kaoflow.model.Candle;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Renders an OHLC candlestick chart directly on a JavaFX Canvas.
 * Fully custom — no third-party charting library required.
 */
public class CandleChartRenderer {

    private static final Color BG_COLOR      = Color.rgb(24, 24, 37);
    private static final Color GRID_COLOR    = Color.rgb(49, 50, 68, 0.5);
    private static final Color AXIS_COLOR    = Color.rgb(166, 173, 200);
    private static final Color BULL_COLOR    = Color.rgb(166, 227, 161);
    private static final Color BEAR_COLOR    = Color.rgb(243, 139, 168);
    private static final Color VOLUME_BULL   = Color.rgb(166, 227, 161, 0.3);
    private static final Color VOLUME_BEAR   = Color.rgb(243, 139, 168, 0.3);
    private static final Color TITLE_COLOR   = Color.rgb(205, 214, 244);
    private static final Color CROSSHAIR_CLR = Color.rgb(137, 180, 250, 0.6);

    private static final int PADDING_LEFT   = 60;
    private static final int PADDING_RIGHT  = 16;
    private static final int PADDING_TOP    = 36;
    private static final int PADDING_BOTTOM = 56;
    private static final int VOLUME_HEIGHT  = 60;

    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault());

    private final Canvas canvas;
    private List<Candle> lastCandles;
    private String lastTitle;

    public CandleChartRenderer(Canvas canvas) {
        this.canvas = canvas;

        canvas.widthProperty().addListener((o, old, w) -> redraw());
        canvas.heightProperty().addListener((o, old, h) -> redraw());

        canvas.setOnMouseMoved(e -> {
            if (lastCandles != null && !lastCandles.isEmpty()) {
                drawCrosshair(e.getX(), e.getY());
            }
        });
        canvas.setOnMouseExited(e -> redraw());
    }

    public void render(List<Candle> candles, String title) {
        this.lastCandles = candles;
        this.lastTitle   = title;
        redraw();
    }

    private void redraw() {
        if (lastCandles == null || lastCandles.isEmpty()) {
            drawEmpty();
            return;
        }
        draw(lastCandles, lastTitle, -1, -1);
    }

    private void draw(List<Candle> candles, String title, double crossX, double crossY) {
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        GraphicsContext gc = canvas.getGraphicsContext2D();

        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, w, h);

        if (candles.isEmpty()) return;

        double chartW = w - PADDING_LEFT - PADDING_RIGHT;
        double chartH = h - PADDING_TOP - PADDING_BOTTOM - VOLUME_HEIGHT;
        double volAreaTop = PADDING_TOP + chartH + 12;

        // Find price range
        double minLow  = candles.stream().mapToDouble(c -> c.getLow().doubleValue()).min().orElse(0);
        double maxHigh = candles.stream().mapToDouble(c -> c.getHigh().doubleValue()).max().orElse(1);
        double priceRange = maxHigh - minLow;
        if (priceRange == 0) priceRange = 1;

        double maxVol = candles.stream().mapToDouble(c -> c.getVolume().doubleValue()).max().orElse(1);

        int count = candles.size();
        double candleWidth = Math.max(2, chartW / count * 0.8);
        double candleGap   = chartW / count;

        // ── Grid lines ──
        gc.setStroke(GRID_COLOR);
        gc.setLineWidth(0.5);
        int gridLines = 6;
        for (int i = 0; i <= gridLines; i++) {
            double y = PADDING_TOP + chartH * i / gridLines;
            gc.strokeLine(PADDING_LEFT, y, w - PADDING_RIGHT, y);
            double price = maxHigh - priceRange * i / gridLines;
            gc.setFill(AXIS_COLOR);
            gc.setFont(Font.font(10));
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.fillText(formatPrice(price), PADDING_LEFT - 4, y + 4);
        }

        // ── Title ──
        gc.setFill(TITLE_COLOR);
        gc.setFont(Font.font(13));
        gc.setTextAlign(TextAlignment.LEFT);
        if (title != null) gc.fillText(title, PADDING_LEFT + 4, 22);

        // ── Candles ──
        for (int i = 0; i < count; i++) {
            Candle c = candles.get(i);
            double x = PADDING_LEFT + i * candleGap + candleGap / 2.0;

            double open  = toY(c.getOpen().doubleValue(),  minLow, priceRange, chartH);
            double close = toY(c.getClose().doubleValue(), minLow, priceRange, chartH);
            double high  = toY(c.getHigh().doubleValue(),  minLow, priceRange, chartH);
            double low   = toY(c.getLow().doubleValue(),   minLow, priceRange, chartH);

            boolean bull = c.getClose().compareTo(c.getOpen()) >= 0;
            Color bodyColor = bull ? BULL_COLOR : BEAR_COLOR;

            // Wick
            gc.setStroke(bodyColor);
            gc.setLineWidth(1);
            gc.strokeLine(x, high, x, low);

            // Body
            double bodyTop    = Math.min(open, close);
            double bodyHeight = Math.max(1, Math.abs(close - open));
            gc.setFill(bodyColor);
            gc.fillRect(x - candleWidth / 2, bodyTop, candleWidth, bodyHeight);

            // Volume bars
            double volH = (c.getVolume().doubleValue() / maxVol) * VOLUME_HEIGHT;
            gc.setFill(bull ? VOLUME_BULL : VOLUME_BEAR);
            gc.fillRect(x - candleWidth / 2, volAreaTop + (VOLUME_HEIGHT - volH), candleWidth, volH);

            // Time labels (every ~10 candles)
            if (i % Math.max(1, count / 8) == 0) {
                String timeStr = TIME_FMT.format(Instant.ofEpochMilli(c.getOpenTime()));
                gc.setFill(AXIS_COLOR);
                gc.setFont(Font.font(9));
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText(timeStr, x, h - 6);
            }
        }

        // ── Crosshair ──
        if (crossX > PADDING_LEFT && crossX < w - PADDING_RIGHT
            && crossY > PADDING_TOP && crossY < PADDING_TOP + chartH) {
            gc.setStroke(CROSSHAIR_CLR);
            gc.setLineWidth(0.7);
            gc.setLineDashes(4);
            gc.strokeLine(PADDING_LEFT, crossY, w - PADDING_RIGHT, crossY);
            gc.strokeLine(crossX, PADDING_TOP, crossX, PADDING_TOP + chartH);
            gc.setLineDashes(null);

            // Price tooltip on Y axis
            double crossPrice = minLow + priceRange * (1 - (crossY - PADDING_TOP) / chartH);
            gc.setFill(Color.rgb(137, 180, 250));
            gc.fillRect(0, crossY - 9, PADDING_LEFT - 2, 18);
            gc.setFill(Color.rgb(24, 24, 37));
            gc.setFont(Font.font(10));
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.fillText(formatPrice(crossPrice), PADDING_LEFT - 4, crossY + 4);
        }
    }

    private void drawCrosshair(double mx, double my) {
        if (lastCandles == null) return;
        draw(lastCandles, lastTitle, mx, my);
    }

    private void drawEmpty() {
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, w, h);
        gc.setFill(Color.rgb(88, 91, 112));
        gc.setFont(Font.font(13));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText("Waiting for candle data...", w / 2, h / 2);
    }

    private double toY(double price, double minLow, double priceRange, double chartH) {
        return PADDING_TOP + chartH * (1.0 - (price - minLow) / priceRange);
    }

    private String formatPrice(double price) {
        if (price >= 10_000) return String.format("%.0f", price);
        if (price >= 100)    return String.format("%.1f", price);
        if (price >= 1)      return String.format("%.3f", price);
        return String.format("%.6f", price);
    }
}
