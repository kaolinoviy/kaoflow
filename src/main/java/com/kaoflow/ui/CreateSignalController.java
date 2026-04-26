package com.kaoflow.ui;

import com.kaoflow.database.TradingPairDao;
import com.kaoflow.model.Signal;
import com.kaoflow.model.TradingPair;
import com.kaoflow.service.SignalService;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.stream.Collectors;

public class CreateSignalController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(CreateSignalController.class);

    @FXML private ComboBox<String>   pairCombo;
    @FXML private ToggleButton       btnLong;
    @FXML private ToggleButton       btnShort;
    @FXML private TextField          entryPrice;
    @FXML private TextField          takeProfit;
    @FXML private TextField          stopLoss;
    @FXML private Spinner<Integer>   leverage;
    @FXML private Slider             confidenceSlider;
    @FXML private Label              confidenceLabel;
    @FXML private TextArea           notes;
    @FXML private Label              rrLabel;
    @FXML private Label              potentialPnlLabel;

    private final SignalService  signalService = new SignalService();
    private final TradingPairDao pairDao       = new TradingPairDao();

    private Map<String, TradingPair> pairMap;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        loadPairs();
        setupListeners();
    }

    private void loadPairs() {
        new Thread(() -> {
            try {
                List<TradingPair> pairs = pairDao.findAllActive();
                pairMap = pairs.stream().collect(Collectors.toMap(TradingPair::getSymbol, p -> p));
                Platform.runLater(() -> {
                    pairCombo.setItems(FXCollections.observableArrayList(
                        pairs.stream().map(TradingPair::getSymbol).toList()));
                    if (!pairs.isEmpty()) {
                        pairCombo.setValue(pairs.get(0).getSymbol());
                        onUseLivePrice();
                    }
                });
            } catch (Exception e) {
                log.warn("Pair load skipped (DB unavailable): {}", e.getMessage());
            }
        }, "pair-loader").start();
    }

    private void setupListeners() {
        leverage.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 100, 1));
        leverage.setEditable(true);

        confidenceSlider.valueProperty().addListener((obs, o, n) -> {
            confidenceLabel.setText((int) n.doubleValue() + "%");
            updateRrPreview();
        });

        // Auto-suggest TP/SL when entry is filled
        entryPrice.textProperty().addListener((obs, o, n) -> autoFillTpSl());
        takeProfit.textProperty().addListener((obs, o, n) -> updateRrPreview());
        stopLoss.textProperty().addListener((obs, o, n)   -> updateRrPreview());
    }

    private void autoFillTpSl() {
        try {
            BigDecimal entry = new BigDecimal(entryPrice.getText().trim());
            boolean isLong   = btnLong.isSelected();

            BigDecimal tpPct = BigDecimal.valueOf(0.02);
            BigDecimal slPct = BigDecimal.valueOf(0.01);

            BigDecimal tp = isLong
                ? entry.multiply(BigDecimal.ONE.add(tpPct))
                : entry.multiply(BigDecimal.ONE.subtract(tpPct));
            BigDecimal sl = isLong
                ? entry.multiply(BigDecimal.ONE.subtract(slPct))
                : entry.multiply(BigDecimal.ONE.add(slPct));

            int scale = entry.scale() > 0 ? entry.scale() : 2;
            if (takeProfit.getText().isBlank())
                takeProfit.setText(tp.setScale(scale, RoundingMode.HALF_UP).toPlainString());
            if (stopLoss.getText().isBlank())
                stopLoss.setText(sl.setScale(scale, RoundingMode.HALF_UP).toPlainString());
        } catch (NumberFormatException ignored) {}
    }

    private void updateRrPreview() {
        try {
            BigDecimal entry = new BigDecimal(entryPrice.getText().trim());
            BigDecimal tp    = new BigDecimal(takeProfit.getText().trim());
            BigDecimal sl    = new BigDecimal(stopLoss.getText().trim());

            BigDecimal reward = tp.subtract(entry).abs();
            BigDecimal risk   = entry.subtract(sl).abs();
            if (risk.compareTo(BigDecimal.ZERO) == 0) return;

            BigDecimal rr = reward.divide(risk, 2, RoundingMode.HALF_UP);
            rrLabel.setText("1 : " + rr.toPlainString());

            BigDecimal potPnl = reward.divide(entry, 6, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .multiply(BigDecimal.valueOf(leverage.getValue()))
                .setScale(2, RoundingMode.HALF_UP);
            potentialPnlLabel.setText("+" + potPnl.toPlainString() + "%");
        } catch (NumberFormatException | ArithmeticException ignored) {
            rrLabel.setText("—");
            potentialPnlLabel.setText("—");
        }
    }

    @FXML private void onUseLivePrice() {
        String symbol = pairCombo.getValue();
        if (symbol == null || pairMap == null) return;
        TradingPair pair = pairMap.get(symbol);

        // Try from ThreadPoolManager's live pairs first
        if (pair != null && pair.getLastPrice() != null) {
            entryPrice.setText(pair.getLastPrice().toPlainString());
            takeProfit.clear();
            stopLoss.clear();
            autoFillTpSl();
        }
    }

    @FXML private void onPublish() {
        try {
            String  symbol     = pairCombo.getValue();
            boolean isLong     = btnLong.isSelected();
            BigDecimal entry   = new BigDecimal(entryPrice.getText().trim());
            BigDecimal tp      = takeProfit.getText().isBlank() ? null : new BigDecimal(takeProfit.getText().trim());
            BigDecimal sl      = stopLoss.getText().isBlank()   ? null : new BigDecimal(stopLoss.getText().trim());
            int lev            = leverage.getValue();
            int conf           = (int) confidenceSlider.getValue();
            String notesText   = notes.getText();

            if (symbol == null || symbol.isBlank()) { showError("Select a trading pair"); return; }

            Signal signal = signalService.createManual(symbol,
                isLong ? Signal.Type.LONG : Signal.Type.SHORT,
                entry, tp, sl, lev, conf, notesText);

            log.info("Manual signal published: {}", signal);
            closeDialog();

        } catch (NumberFormatException e) {
            showError("Invalid price format. Use numbers only.");
        } catch (Exception e) {
            log.error("Publish signal failed: {}", e.getMessage(), e);
            showError("Error: " + e.getMessage());
        }
    }

    @FXML private void onCancel() { closeDialog(); }

    private void closeDialog() {
        Stage stage = (Stage) pairCombo.getScene().getWindow();
        stage.close();
    }

    private void showError(String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR, msg, ButtonType.OK);
        a.setTitle("Error");
        a.getDialogPane().getStylesheets().add(
            getClass().getResource("/css/dark-theme.css").toExternalForm());
        a.showAndWait();
    }
}
