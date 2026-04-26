package com.kaoflow.ui;

import com.kaoflow.database.DatabaseManager;
import com.kaoflow.util.ConfigManager;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.ResourceBundle;

public class SettingsController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(SettingsController.class);

    @FXML private TextField   dbHost;
    @FXML private TextField   dbPort;
    @FXML private TextField   dbName;
    @FXML private TextField   dbUser;
    @FXML private PasswordField dbPassword;
    @FXML private TextField   botToken;
    @FXML private TextField   botUsername;
    @FXML private TextField   adminIds;
    @FXML private Spinner<Integer> minConfidence;
    @FXML private Spinner<Integer> cooldownMins;
    @FXML private Spinner<Integer> rsiOversold;
    @FXML private Spinner<Integer> rsiOverbought;
    @FXML private TextField   activePairs;
    @FXML private Label       saveStatusLabel;

    private final ConfigManager config = ConfigManager.getInstance();

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        loadValues();
    }

    private void loadValues() {
        dbHost.setText(config.getDbHost());
        dbPort.setText(String.valueOf(config.getDbPort()));
        dbName.setText(config.getDbName());
        dbUser.setText(config.getDbUser());
        dbPassword.setText(config.getDbPassword());
        botToken.setText(config.getBotToken());
        botUsername.setText(config.getBotUsername());

        long[] ids = config.getAdminIds();
        StringBuilder sb = new StringBuilder();
        for (long id : ids) { if (!sb.isEmpty()) sb.append(","); sb.append(id); }
        adminIds.setText(sb.toString());

        activePairs.setText(String.join(",", config.getActivePairs()));

        setSpinner(minConfidence, config.getInt("signal.min.confidence", 65), 1, 100);
        setSpinner(cooldownMins,  config.getInt("signal.cooldown.minutes", 30), 1, 1440);
        setSpinner(rsiOversold,   (int) config.getDouble("signal.rsi.oversold", 30), 5, 50);
        setSpinner(rsiOverbought, (int) config.getDouble("signal.rsi.overbought", 70), 50, 95);
    }

    private void setSpinner(Spinner<Integer> spinner, int value, int min, int max) {
        spinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(min, max, value));
    }

    @FXML private void onSave() {
        config.set("db.host",     dbHost.getText().trim());
        config.set("db.port",     dbPort.getText().trim());
        config.set("db.name",     dbName.getText().trim());
        config.set("db.username", dbUser.getText().trim());
        config.set("db.password", dbPassword.getText());
        config.set("bot.token",    botToken.getText().trim());
        config.set("bot.username", botUsername.getText().trim());
        config.set("bot.admin.ids", adminIds.getText().trim());
        config.set("pairs",        activePairs.getText().trim());
        config.set("signal.min.confidence",  String.valueOf(minConfidence.getValue()));
        config.set("signal.cooldown.minutes", String.valueOf(cooldownMins.getValue()));
        config.set("signal.rsi.oversold",    String.valueOf(rsiOversold.getValue()));
        config.set("signal.rsi.overbought",  String.valueOf(rsiOverbought.getValue()));

        config.save();
        saveStatusLabel.setStyle("-fx-text-fill: #a6e3a1;");
        saveStatusLabel.setText("✓ Saved");
        log.info("Settings saved");
    }

    @FXML private void onReset() {
        config.reload();
        loadValues();
        saveStatusLabel.setStyle("-fx-text-fill: #f9e2af;");
        saveStatusLabel.setText("⟳ Reloaded");
    }

    @FXML private void onTestDb() {
        saveStatusLabel.setText("Testing...");
        saveStatusLabel.setStyle("-fx-text-fill: #f9e2af;");
        new Thread(() -> {
            boolean ok = DatabaseManager.getInstance().isConnected();
            Platform.runLater(() -> {
                if (ok) {
                    saveStatusLabel.setText("✓ Database connected");
                    saveStatusLabel.setStyle("-fx-text-fill: #a6e3a1;");
                } else {
                    saveStatusLabel.setText("✗ Connection failed");
                    saveStatusLabel.setStyle("-fx-text-fill: #f38ba8;");
                }
            });
        }, "db-test").start();
    }
}
