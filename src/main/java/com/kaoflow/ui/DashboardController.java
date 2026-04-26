package com.kaoflow.ui;

import com.kaoflow.database.TradingPairDao;
import com.kaoflow.model.Candle;
import com.kaoflow.model.Signal;
import com.kaoflow.model.TradingPair;
import com.kaoflow.service.SignalService;
import com.kaoflow.service.SubscriberService;
import com.kaoflow.thread.ThreadPoolManager;
import com.kaoflow.ui.chart.CandleChartRenderer;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ResourceBundle;

public class DashboardController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @FXML private Label totalSignalsLabel;
    @FXML private Label activeSignalsLabel;
    @FXML private Label winRateLabel;
    @FXML private Label tpSlLabel;
    @FXML private Label avgPnlLabel;
    @FXML private Label subscribersLabel;
    @FXML private Label activeSubsLabel;
    @FXML private Label revenueLabel;
    @FXML private Label lastUpdatedLabel;

    @FXML private TableView<TradingPair> marketsTable;
    @FXML private TableColumn<TradingPair, String> colSymbol;
    @FXML private TableColumn<TradingPair, String> colPrice;
    @FXML private TableColumn<TradingPair, String> colChange;
    @FXML private TableColumn<TradingPair, String> colVolume;

    @FXML private ListView<String> activeSignalsList;
    @FXML private ComboBox<String> chartPairCombo;
    @FXML private ComboBox<String> chartIntervalCombo;
    @FXML private Canvas candleChart;

    private final SignalService     signalService     = new SignalService();
    private final SubscriberService subscriberService = new SubscriberService();
    private final TradingPairDao    pairDao           = new TradingPairDao();

    private final ObservableList<TradingPair> pairsData = FXCollections.observableArrayList();
    private CandleChartRenderer chartRenderer;
    private Timeline autoRefresh;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        setupMarketsTable();
        setupChart();
        loadData();

        // Auto-refresh every 10s
        autoRefresh = new Timeline(new KeyFrame(Duration.seconds(10), e -> loadData()));
        autoRefresh.setCycleCount(Animation.INDEFINITE);
        autoRefresh.play();

        // Wire live price updates to table
        ThreadPoolManager tpm = ThreadPoolManager.getInstance();
        if (tpm.getPriceMonitor() != null) {
            tpm.getPriceMonitor().addTickerListener((sym, td) ->
                Platform.runLater(() -> marketsTable.refresh())
            );
        }
    }

    private void setupMarketsTable() {
        colSymbol.setCellValueFactory(c -> c.getValue().currentPriceProperty().map(p -> c.getValue().getSymbol()));
        colPrice.setCellValueFactory(c -> c.getValue().currentPriceProperty());
        colChange.setCellValueFactory(c -> c.getValue().priceChangeProperty());
        colVolume.setCellValueFactory(c -> c.getValue().volumeProperty());

        colChange.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                if (item.startsWith("+")) setStyle("-fx-text-fill: #a6e3a1;");
                else if (item.startsWith("-")) setStyle("-fx-text-fill: #f38ba8;");
                else setStyle("-fx-text-fill: #cdd6f4;");
            }
        });

        marketsTable.setItems(pairsData);
    }

    private void setupChart() {
        chartIntervalCombo.setItems(FXCollections.observableArrayList("1m", "15m", "1h", "4h"));
        chartIntervalCombo.setValue("15m");

        chartRenderer = new CandleChartRenderer(candleChart);

        chartPairCombo.valueProperty().addListener((obs, old, sym) -> refreshChart(sym));
        chartIntervalCombo.valueProperty().addListener((obs, old, iv) ->
            refreshChart(chartPairCombo.getValue()));
    }

    private void loadData() {
        new Thread(() -> {
            try {
                // Stats
                SignalService.AnalyticsSnapshot analytics = signalService.getAnalytics();
                SubscriberService.StatsSnapshot  subStats  = subscriberService.getStats();
                List<Signal>                     active    = signalService.getActive();
                List<TradingPair>                pairs     = pairDao.findAllActive();

                Platform.runLater(() -> {
                    totalSignalsLabel.setText(String.valueOf(analytics.total()));
                    activeSignalsLabel.setText(analytics.active() + " active");
                    winRateLabel.setText(String.format("%.1f%%", analytics.winRate()));
                    tpSlLabel.setText("TP: " + analytics.closedTp() + " / SL: " + analytics.closedSl());
                    avgPnlLabel.setText(analytics.avgPnl() != null
                        ? (analytics.avgPnl().doubleValue() >= 0 ? "+" : "")
                          + analytics.avgPnl().toPlainString() + "%" : "—");
                    subscribersLabel.setText(String.valueOf(subStats.total()));
                    activeSubsLabel.setText(subStats.active() + " active");
                    revenueLabel.setText("$" + subStats.revenue().toPlainString());
                    lastUpdatedLabel.setText("Updated " + java.time.LocalTime.now().format(FMT));

                    // Markets table — merge with existing to preserve live prices
                    if (pairsData.isEmpty()) {
                        pairsData.setAll(pairs);
                        // Populate chart pair combo
                        chartPairCombo.setItems(FXCollections.observableArrayList(
                            pairs.stream().map(TradingPair::getSymbol).toList()));
                        if (!pairs.isEmpty()) chartPairCombo.setValue(pairs.get(0).getSymbol());
                    } else {
                        // Update static fields only — live fields update via WS
                        for (int i = 0; i < pairs.size(); i++) {
                            if (i >= pairsData.size()) pairsData.add(pairs.get(i));
                        }
                    }

                    // Active signals list
                    ObservableList<String> sigItems = FXCollections.observableArrayList(
                        active.stream().map(s ->
                            s.getStatusEmoji() + " " + s.getPair().getSymbol()
                            + " " + s.getTypeEmoji()
                            + "  @$" + s.getEntryPrice()
                            + "  conf:" + s.getConfidence() + "%"
                        ).toList()
                    );
                    activeSignalsList.setItems(sigItems);
                });

            } catch (Exception e) {
                log.warn("Dashboard load skipped (DB unavailable): {}", e.getMessage());
            }
        }, "dashboard-loader").start();
    }

    private void refreshChart(String symbol) {
        if (symbol == null) return;
        String interval = chartIntervalCombo.getValue();
        if (interval == null) interval = "15m";
        final String iv = interval;

        new Thread(() -> {
            try {
                TradingPair pair = pairDao.findBySymbol(symbol).orElse(null);
                if (pair == null) return;

                com.kaoflow.database.CandleDao candleDao = new com.kaoflow.database.CandleDao();
                List<Candle> candles = candleDao.findRecent(pair.getId(), iv, 100);
                if (candles.isEmpty()) return;

                Platform.runLater(() -> chartRenderer.render(candles, symbol + " / " + iv));
            } catch (Exception e) {
                log.warn("Chart load skipped (DB unavailable): {}", e.getMessage());
            }
        }, "chart-loader").start();
    }

    @FXML private void onRefresh() { loadData(); }

    @FXML private void onCreateSignal() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/CreateSignalDialog.fxml"));
            Scene scene = new Scene(loader.load());
            scene.getStylesheets().add(
                getClass().getResource("/css/dark-theme.css").toExternalForm());

            Stage dialog = new Stage();
            dialog.initModality(Modality.APPLICATION_MODAL);
            dialog.initStyle(StageStyle.DECORATED);
            dialog.setTitle("Create Signal — kaoFlow");
            dialog.setScene(scene);
            dialog.setResizable(false);
            dialog.showAndWait();

            loadData(); // Refresh after dialog closes
        } catch (IOException e) {
            log.error("Failed to open create signal dialog: {}", e.getMessage());
        }
    }
}
