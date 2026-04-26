package com.kaoflow.export;

import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.*;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.kaoflow.interfaces.Exportable;
import com.kaoflow.model.Signal;
import com.opencsv.CSVWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Exports signal history to CSV and PDF.
 */
public class SignalExporter implements Exportable<Signal> {

    private static final Logger log = LoggerFactory.getLogger(SignalExporter.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DeviceRgb HEADER_BG  = new DeviceRgb(30, 30, 46);
    private static final DeviceRgb ROW_ODD    = new DeviceRgb(24, 24, 37);
    private static final DeviceRgb ROW_EVEN   = new DeviceRgb(30, 30, 46);
    private static final DeviceRgb GREEN      = new DeviceRgb(166, 227, 161);
    private static final DeviceRgb RED        = new DeviceRgb(243, 139, 168);
    private static final DeviceRgb YELLOW     = new DeviceRgb(249, 226, 175);

    @Override
    public Path exportToCsv(List<Signal> signals, Path outputPath) throws IOException {
        Files.createDirectories(outputPath.getParent());

        try (CSVWriter writer = new CSVWriter(new FileWriter(outputPath.toFile()))) {
            writer.writeNext(new String[]{
                "ID", "Pair", "Type", "Status", "Entry", "TP", "SL",
                "Close Price", "Leverage", "Confidence %", "P&L %", "Created", "Closed"
            });

            for (Signal s : signals) {
                writer.writeNext(new String[]{
                    String.valueOf(s.getId()),
                    s.getPair() != null ? s.getPair().getSymbol() : "",
                    s.getSignalType() != null ? s.getSignalType().name() : "",
                    s.getStatus() != null ? s.getStatus().name() : "",
                    safeStr(s.getEntryPrice()),
                    safeStr(s.getTakeProfit()),
                    safeStr(s.getStopLoss()),
                    safeStr(s.getClosePrice()),
                    String.valueOf(s.getLeverage()),
                    String.valueOf(s.getConfidence()),
                    safeStr(s.getPnlPercent()),
                    s.getCreatedAt() != null ? s.getCreatedAt().format(FMT) : "",
                    s.getClosedAt()  != null ? s.getClosedAt().format(FMT)  : ""
                });
            }
        }
        log.info("CSV exported: {} signals → {}", signals.size(), outputPath);
        return outputPath;
    }

    @Override
    public Path exportToPdf(List<Signal> signals, Path outputPath) throws IOException {
        Files.createDirectories(outputPath.getParent());

        try (PdfDocument pdf = new PdfDocument(new PdfWriter(outputPath.toFile()));
             Document doc = new Document(pdf)) {

            doc.setMargins(30, 25, 30, 25);

            // Title
            Paragraph title = new Paragraph("kaoFlow — Signal Report")
                .setFontSize(20)
                .setBold()
                .setFontColor(ColorConstants.WHITE)
                .setTextAlignment(TextAlignment.CENTER)
                .setBackgroundColor(HEADER_BG)
                .setPadding(12);
            doc.add(title);

            // Summary row
            long wins   = signals.stream().filter(Signal::isWinner).count();
            long total  = signals.stream().filter(s -> s.getStatus() != Signal.Status.ACTIVE).count();
            double wr   = total > 0 ? (double) wins / total * 100 : 0;

            Paragraph summary = new Paragraph(
                String.format("Total: %d  |  Active: %d  |  Win Rate: %.1f%%  |  Generated: %s",
                    signals.size(),
                    signals.stream().filter(s -> s.getStatus() == Signal.Status.ACTIVE).count(),
                    wr,
                    java.time.LocalDateTime.now().format(FMT)))
                .setFontSize(10)
                .setFontColor(YELLOW)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(10);
            doc.add(summary);

            // Table
            Table table = new Table(UnitValue.createPercentArray(new float[]{4, 8, 5, 8, 8, 8, 8, 6, 6, 7}))
                .setWidth(UnitValue.createPercentValue(100));

            String[] headers = {"ID", "Pair", "Type", "Entry", "TP", "SL", "Close", "Conf%", "P&L%", "Status"};
            for (String h : headers) {
                Cell cell = new Cell().add(new Paragraph(h).setBold().setFontSize(8))
                    .setBackgroundColor(HEADER_BG)
                    .setFontColor(ColorConstants.WHITE)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setPadding(4);
                table.addHeaderCell(cell);
            }

            for (int i = 0; i < signals.size(); i++) {
                Signal s = signals.get(i);
                DeviceRgb rowBg = i % 2 == 0 ? ROW_EVEN : ROW_ODD;

                DeviceRgb pnlColor = YELLOW;
                if (s.getPnlPercent() != null) {
                    pnlColor = s.getPnlPercent().doubleValue() > 0 ? GREEN : RED;
                }

                table.addCell(styledCell(String.valueOf(s.getId()), rowBg, ColorConstants.WHITE, 8));
                table.addCell(styledCell(s.getPair() != null ? s.getPair().getSymbol() : "—", rowBg, ColorConstants.WHITE, 8));
                table.addCell(styledCell(s.getSignalType() != null ? s.getSignalType().name() : "—", rowBg,
                    s.getSignalType() == Signal.Type.LONG ? GREEN : RED, 8));
                table.addCell(styledCell(safeStr(s.getEntryPrice()), rowBg, ColorConstants.WHITE, 7));
                table.addCell(styledCell(safeStr(s.getTakeProfit()), rowBg, GREEN, 7));
                table.addCell(styledCell(safeStr(s.getStopLoss()),   rowBg, RED, 7));
                table.addCell(styledCell(safeStr(s.getClosePrice()), rowBg, ColorConstants.WHITE, 7));
                table.addCell(styledCell(s.getConfidence() + "%",    rowBg, YELLOW, 8));
                table.addCell(styledCell(safeStr(s.getPnlPercent()) + "%", rowBg, pnlColor, 8));
                table.addCell(styledCell(s.getStatus() != null ? s.getStatus().name() : "—", rowBg, YELLOW, 7));
            }
            doc.add(table);
        }
        log.info("PDF exported: {} signals → {}", signals.size(), outputPath);
        return outputPath;
    }

    private Cell styledCell(String text, DeviceRgb bg, com.itextpdf.kernel.colors.Color fg, float fontSize) {
        return new Cell()
            .add(new Paragraph(text).setFontSize(fontSize))
            .setBackgroundColor(bg)
            .setFontColor(fg)
            .setTextAlignment(TextAlignment.CENTER)
            .setPadding(3);
    }

    private String safeStr(Object val) {
        return val != null ? val.toString() : "—";
    }

    @Override
    public String getExportDescription() {
        return "Exports signal history to CSV and PDF";
    }
}
