package com.kaoflow.ui;

import com.kaoflow.export.SignalExporter;
import com.kaoflow.model.Signal;
import com.kaoflow.service.SignalService;
import com.kaoflow.util.ConfigManager;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.ResourceBundle;

public class AnalyticsController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsController.class);
    private static final DateTimeFormatter FMT_DAY = DateTimeFormatter.ofPattern("dd.MM");

    @FXML private DatePicker dateFrom;
    @FXML private DatePicker dateTo;
    @FXML private Label winRateLbl;
    @FXML private Label avgWinLbl;
    @FXML private Label avgLossLbl;
    @FXML private Label totalPnlLbl;
    @FXML private Label bestSignalLbl;
    @FXML private Label worstSignalLbl;

    @FXML private LineChart<String, Number> pnlChart;
    @FXML private PieChart winLossPie;
    @FXML private BarChart<String, Number> pairBarChart;

    private final SignalService  signalService = new SignalService();
    private final SignalExporter exporter      = new SignalExporter();

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        dateFrom.setValue(LocalDate.now().minusMonths(1));
        dateTo.setValue(LocalDate.now());
        loadAnalytics();
    }

    @FXML private void onApplyFilter() { loadAnalytics(); }

    private void loadAnalytics() {
        LocalDate from = dateFrom.getValue() != null ? dateFrom.getValue() : LocalDate.now().minusMonths(1);
        LocalDate to   = dateTo.getValue()   != null ? dateTo.getValue()   : LocalDate.now();

        new Thread(() -> {
          try {
            List<Signal> signals = signalService.getByDateRange(
                from.atStartOfDay(), to.plusDays(1).atStartOfDay());

            List<Signal> closed = signals.stream()
                .filter(s -> s.getStatus() != Signal.Status.ACTIVE && s.getPnlPercent() != null)
                .toList();

            long wins   = closed.stream().filter(Signal::isWinner).count();
            long losses = closed.size() - wins;
            double winRate = closed.isEmpty() ? 0 : (double) wins / closed.size() * 100;

            BigDecimal totalPnl = closed.stream()
                .map(Signal::getPnlPercent)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

            OptionalDouble avgWin = closed.stream()
                .filter(Signal::isWinner)
                .mapToDouble(s -> s.getPnlPercent().doubleValue()).average();
            OptionalDouble avgLoss = closed.stream()
                .filter(s -> !s.isWinner())
                .mapToDouble(s -> s.getPnlPercent().doubleValue()).average();

            Signal best  = closed.stream().max(Comparator.naturalOrder()).orElse(null);
            Signal worst = closed.stream().min(Comparator.naturalOrder()).orElse(null);

            // Group for P&L line chart (by day)
            Map<String, Double> dailyPnl = new LinkedHashMap<>();
            signals.stream()
                .filter(s -> s.getPnlPercent() != null && s.getClosedAt() != null)
                .sorted(Comparator.comparing(Signal::getClosedAt))
                .forEach(s -> {
                    String day = s.getClosedAt().format(FMT_DAY);
                    dailyPnl.merge(day, s.getPnlPercent().doubleValue(), Double::sum);
                });

            // Cumulative P&L
            List<Map.Entry<String, Double>> cumEntries = new ArrayList<>();
            double cumulative = 0;
            for (Map.Entry<String, Double> e : dailyPnl.entrySet()) {
                cumulative += e.getValue();
                cumEntries.add(Map.entry(e.getKey(), cumulative));
            }

            // Signals per pair
            Map<String, Long> perPair = signals.stream()
                .filter(s -> s.getPair() != null)
                .collect(Collectors.groupingBy(s -> s.getPair().getSymbol(), Collectors.counting()));

            final long winsF = wins, lossesF = losses;
            final double wrF = winRate;
            final Signal bestF = best, worstF = worst;
            final OptionalDouble avgWinF = avgWin, avgLossF = avgLoss;
            final BigDecimal totalPnlF = totalPnl;

            Platform.runLater(() -> {
                winRateLbl.setText(String.format("%.1f%%", wrF));
                avgWinLbl.setText(avgWinF.isPresent() ? String.format("+%.2f%%", avgWinF.getAsDouble()) : "—");
                avgLossLbl.setText(avgLossF.isPresent() ? String.format("%.2f%%", avgLossF.getAsDouble()) : "—");
                totalPnlLbl.setText((totalPnlF.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "")
                    + totalPnlF.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%");
                bestSignalLbl.setText(bestF != null
                    ? "+" + bestF.getPnlPercent().toPlainString() + "% " + bestF.getPair().getSymbol() : "—");
                worstSignalLbl.setText(worstF != null
                    ? worstF.getPnlPercent().toPlainString() + "% " + worstF.getPair().getSymbol() : "—");

                // P&L line chart
                XYChart.Series<String, Number> pnlSeries = new XYChart.Series<>();
                pnlSeries.setName("Cumulative P&L");
                cumEntries.forEach(e -> pnlSeries.getData().add(
                    new XYChart.Data<>(e.getKey(), e.getValue())));
                pnlChart.getData().setAll(pnlSeries);

                // Win/Loss pie
                winLossPie.setData(FXCollections.observableArrayList(
                    new PieChart.Data("Wins (" + winsF + ")", winsF),
                    new PieChart.Data("Losses (" + lossesF + ")", lossesF)
                ));

                // Per-pair bar chart
                XYChart.Series<String, Number> barSeries = new XYChart.Series<>();
                perPair.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .forEach(e -> barSeries.getData().add(
                        new XYChart.Data<>(e.getKey(), e.getValue())));
                pairBarChart.getData().setAll(barSeries);
            });
          } catch (Exception e) {
              log.warn("Analytics load skipped (DB unavailable): {}", e.getMessage());
          }
        }, "analytics-loader").start();
    }

    @FXML private void onExportReport() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export Analytics Report");
        fc.setInitialFileName("kaoflow_report.pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        fc.setInitialDirectory(new File(ConfigManager.getInstance().getExportDir()).getAbsoluteFile());
        File file = fc.showSaveDialog(pnlChart.getScene().getWindow());
        if (file == null) return;

        new Thread(() -> {
            try {
                LocalDate from = dateFrom.getValue() != null ? dateFrom.getValue() : LocalDate.now().minusMonths(1);
                LocalDate to   = dateTo.getValue()   != null ? dateTo.getValue()   : LocalDate.now();
                List<Signal> signals = signalService.getByDateRange(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
                Path out = exporter.exportToPdf(signals, file.toPath());
                Platform.runLater(() -> {
                    Alert a = new Alert(Alert.AlertType.INFORMATION, "Report exported: " + out, ButtonType.OK);
                    a.showAndWait();
                });
            } catch (Exception e) {
                log.error("Report export failed: {}", e.getMessage(), e);
            }
        }, "report-export").start();
    }
}
