package com.kaoflow.ui;

import com.kaoflow.export.SignalExporter;
import com.kaoflow.model.Signal;
import com.kaoflow.service.SignalService;
import com.kaoflow.util.ConfigManager;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URL;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ResourceBundle;

public class SignalsController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(SignalsController.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd.MM HH:mm");
    private static final int PAGE_SIZE = 50;

    @FXML private TableView<Signal> signalsTable;
    @FXML private TableColumn<Signal, String> colId;
    @FXML private TableColumn<Signal, String> colPair;
    @FXML private TableColumn<Signal, String> colType;
    @FXML private TableColumn<Signal, String> colStatus;
    @FXML private TableColumn<Signal, String> colEntry;
    @FXML private TableColumn<Signal, String> colTp;
    @FXML private TableColumn<Signal, String> colSl;
    @FXML private TableColumn<Signal, String> colClose;
    @FXML private TableColumn<Signal, String> colLeverage;
    @FXML private TableColumn<Signal, String> colConfidence;
    @FXML private TableColumn<Signal, String> colPnl;
    @FXML private TableColumn<Signal, String> colCreated;
    @FXML private TableColumn<Signal, Void>   colActions;

    @FXML private ComboBox<String> filterStatus;
    @FXML private ComboBox<String> filterPair;
    @FXML private Label paginationLabel;
    @FXML private Button btnPrev;
    @FXML private Button btnNext;

    private final SignalService  signalService = new SignalService();
    private final SignalExporter exporter      = new SignalExporter();

    private int currentPage = 0;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        setupColumns();
        setupFilters();
        loadPage(0);
    }

    private void setupColumns() {
        colId.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getId())));
        colPair.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getPair() != null ? c.getValue().getPair().getSymbol() : "—"));
        colType.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getSignalType() != null ? c.getValue().getSignalType().name() : "—"));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getStatusEmoji() + " " + (c.getValue().getStatus() != null ? c.getValue().getStatus().name() : "—")));
        colEntry.setCellValueFactory(c -> new SimpleStringProperty(safe(c.getValue().getEntryPrice())));
        colTp.setCellValueFactory(c -> new SimpleStringProperty(safe(c.getValue().getTakeProfit())));
        colSl.setCellValueFactory(c -> new SimpleStringProperty(safe(c.getValue().getStopLoss())));
        colClose.setCellValueFactory(c -> new SimpleStringProperty(safe(c.getValue().getClosePrice())));
        colLeverage.setCellValueFactory(c -> new SimpleStringProperty("x" + c.getValue().getLeverage()));
        colConfidence.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getConfidence() + "%"));
        colCreated.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getCreatedAt() != null ? c.getValue().getCreatedAt().format(FMT) : "—"));

        colPnl.setCellValueFactory(c -> {
            BigDecimal pnl = c.getValue().getPnlPercent();
            if (pnl == null) return new SimpleStringProperty("—");
            String sign = pnl.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
            return new SimpleStringProperty(sign + pnl.toPlainString() + "%");
        });
        colPnl.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                if (item.startsWith("+")) setStyle("-fx-text-fill: #a6e3a1;");
                else if (item.startsWith("-")) setStyle("-fx-text-fill: #f38ba8;");
                else setStyle("-fx-text-fill: #cdd6f4;");
            }
        });

        colType.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                setStyle("LONG".equals(item) ? "-fx-text-fill: #a6e3a1; -fx-font-weight: bold;"
                                             : "-fx-text-fill: #f38ba8; -fx-font-weight: bold;");
            }
        });

        setupActionsColumn();
    }

    private void setupActionsColumn() {
        colActions.setCellFactory(col -> new TableCell<>() {
            private final Button btnClose  = new Button("Close");
            private final Button btnDelete = new Button("✕");
            {
                btnClose.getStyleClass().add("btn-secondary-small");
                btnDelete.getStyleClass().add("btn-danger");
                btnClose.setOnAction(e -> {
                    Signal s = getTableView().getItems().get(getIndex());
                    showCloseDialog(s);
                });
            }

            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Signal s = getTableView().getItems().get(getIndex());
                if (s.getStatus() == Signal.Status.ACTIVE) {
                    javafx.scene.layout.HBox box = new javafx.scene.layout.HBox(4, btnClose);
                    setGraphic(box);
                } else {
                    setGraphic(null);
                }
            }
        });
    }

    private void setupFilters() {
        filterStatus.setItems(FXCollections.observableArrayList(
            "All", "ACTIVE", "CLOSED_TP", "CLOSED_SL", "CLOSED_MANUAL", "EXPIRED"));
        filterStatus.setValue("All");
        filterStatus.valueProperty().addListener((obs, o, n) -> loadPage(0));
        filterPair.valueProperty().addListener((obs, o, n) -> loadPage(0));
    }

    private void loadPage(int page) {
        currentPage = page;
        new Thread(() -> {
            try {
                List<Signal> data = signalService.getAll(PAGE_SIZE, page * PAGE_SIZE);
                Platform.runLater(() -> {
                    signalsTable.setItems(FXCollections.observableArrayList(data));
                    paginationLabel.setText("Page " + (page + 1));
                    btnPrev.setDisable(page == 0);
                    btnNext.setDisable(data.size() < PAGE_SIZE);
                });
            } catch (Exception e) {
                log.warn("Signals load skipped: {}", e.getMessage());
            }
        }, "signals-loader").start();
    }

    private void showCloseDialog(Signal signal) {
        TextInputDialog dialog = new TextInputDialog(
            signal.getPair().getLastPrice() != null ? signal.getPair().getLastPrice().toPlainString() : "");
        dialog.setTitle("Close Signal #" + signal.getId());
        dialog.setHeaderText("Close Signal: " + signal.getPair().getSymbol() + " " + signal.getSignalType());
        dialog.setContentText("Close price:");
        applyDarkStyle(dialog);

        dialog.showAndWait().ifPresent(priceStr -> {
            try {
                BigDecimal closePrice = new BigDecimal(priceStr.trim());
                Signal.Status status  = signal.calculatePnl(closePrice).compareTo(BigDecimal.ZERO) >= 0
                    ? Signal.Status.CLOSED_TP : Signal.Status.CLOSED_SL;

                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "Close signal with price $" + closePrice + "?\nExpected status: " + status,
                    ButtonType.YES, ButtonType.NO);
                confirm.setTitle("Confirm Close");
                applyDarkStyle(confirm);
                confirm.showAndWait().ifPresent(bt -> {
                    if (bt == ButtonType.YES) {
                        signalService.closeSignal(signal.getId(), status, closePrice);
                        loadPage(currentPage);
                    }
                });
            } catch (NumberFormatException e) {
                showError("Invalid price format");
            }
        });
    }

    @FXML private void onCreateSignal() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/CreateSignalDialog.fxml"));
            Scene scene = new Scene(loader.load());
            scene.getStylesheets().add(getClass().getResource("/css/dark-theme.css").toExternalForm());
            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Create Signal");
            stage.setScene(scene);
            stage.showAndWait();
            loadPage(currentPage);
        } catch (IOException e) {
            log.error("Create signal dialog error: {}", e.getMessage());
        }
    }

    @FXML private void onExportCsv() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export Signals CSV");
        fc.setInitialFileName("kaoflow_signals.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        fc.setInitialDirectory(new File(ConfigManager.getInstance().getExportDir()).getAbsoluteFile());
        File file = fc.showSaveDialog(signalsTable.getScene().getWindow());
        if (file == null) return;

        new Thread(() -> {
            try {
                List<Signal> all = signalService.getAll(10_000, 0);
                Path out = exporter.exportToCsv(all, file.toPath());
                Platform.runLater(() -> showInfo("CSV exported: " + out));
            } catch (Exception e) {
                log.error("CSV export failed: {}", e.getMessage(), e);
                Platform.runLater(() -> showError("Export failed: " + e.getMessage()));
            }
        }, "export-csv").start();
    }

    @FXML private void onExportPdf() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export Signals PDF");
        fc.setInitialFileName("kaoflow_signals.pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        fc.setInitialDirectory(new File(ConfigManager.getInstance().getExportDir()).getAbsoluteFile());
        File file = fc.showSaveDialog(signalsTable.getScene().getWindow());
        if (file == null) return;

        new Thread(() -> {
            try {
                List<Signal> all = signalService.getAll(10_000, 0);
                Path out = exporter.exportToPdf(all, file.toPath());
                Platform.runLater(() -> showInfo("PDF exported: " + out));
            } catch (Exception e) {
                log.error("PDF export failed: {}", e.getMessage(), e);
                Platform.runLater(() -> showError("Export failed: " + e.getMessage()));
            }
        }, "export-pdf").start();
    }

    @FXML private void onPrevPage() { if (currentPage > 0) loadPage(currentPage - 1); }
    @FXML private void onNextPage() { loadPage(currentPage + 1); }

    private String safe(Object v) { return v != null ? v.toString() : "—"; }

    private void showInfo(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        applyDarkStyle(a); a.showAndWait();
    }
    private void showError(String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR, msg, ButtonType.OK);
        applyDarkStyle(a); a.showAndWait();
    }
    private void applyDarkStyle(Dialog<?> d) {
        d.getDialogPane().getStylesheets().add(
            getClass().getResource("/css/dark-theme.css").toExternalForm());
        d.getDialogPane().setStyle("-fx-background-color: #181825;");
    }
}
