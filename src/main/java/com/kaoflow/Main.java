package com.kaoflow;

import com.kaoflow.bot.KaoFlowBot;
import com.kaoflow.database.DatabaseManager;
import com.kaoflow.model.Signal;
import com.kaoflow.thread.ThreadPoolManager;
import com.kaoflow.util.ConfigManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Alert;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.io.InputStream;
import java.util.Objects;

public class Main extends Application {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private static KaoFlowBot   botInstance;
    private static ThreadPoolManager threadPool;

    @Override
    public void start(Stage primaryStage) throws Exception {
        log.info("kaoFlow starting...");

        boolean dbOk = false;

        // Initialize DB — non-fatal: show warning if unavailable
        try {
            DatabaseManager.getInstance();
            dbOk = true;
            log.info("Database connected");
        } catch (Exception e) {
            log.error("Database unavailable: {}", e.getMessage());
        }

        // Start market data threads — only if DB is up
        if (dbOk) {
            try {
                threadPool = ThreadPoolManager.getInstance();
                threadPool.start();
                threadPool.addSignalListener(this::onNewSignal);
            } catch (Exception e) {
                log.error("Thread pool start failed: {}", e.getMessage());
            }
        }

        // Start Telegram bot (non-blocking, best-effort)
        startBot();

        // Load main UI — always show regardless of DB state
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MainView.fxml"));
        Scene scene = new Scene(loader.load(), 1280, 800);
        scene.getStylesheets().add(
            Objects.requireNonNull(getClass().getResource("/css/dark-theme.css")).toExternalForm()
        );

        primaryStage.setTitle("kaoFlow — Crypto Signal Platform");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(900);
        primaryStage.setMinHeight(600);

        try (InputStream iconStream = getClass().getResourceAsStream("/images/icon.png")) {
            if (iconStream != null) primaryStage.getIcons().add(new Image(iconStream));
        } catch (Exception ignored) {}

        primaryStage.show();
        log.info("kaoFlow UI started");

        // Warn user if DB is down — shown after UI is visible
        if (!dbOk) {
            Platform.runLater(() -> {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Database Unavailable");
                alert.setHeaderText("Could not connect to MySQL");
                alert.setContentText(
                    "The application is running in offline mode.\n\n" +
                    "To enable full functionality:\n" +
                    "1. Start MySQL server\n" +
                    "2. Create database: kaoflow\n" +
                    "3. Edit config.properties with your DB credentials\n" +
                    "4. Restart kaoFlow\n\n" +
                    "You can configure the connection in Settings → Database."
                );
                alert.getDialogPane().getStylesheets().add(
                    getClass().getResource("/css/dark-theme.css").toExternalForm());
                alert.showAndWait();
            });
        }
    }

    private void startBot() {
        String token = ConfigManager.getInstance().getBotToken();
        if (token == null || token.isBlank() || token.equals("YOUR_BOT_TOKEN_HERE")) {
            log.warn("Bot token not configured — Telegram bot disabled");
            return;
        }
        new Thread(() -> {
            try {
                TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
                botInstance = new KaoFlowBot();
                api.registerBot(botInstance);
                log.info("Telegram bot @{} registered", botInstance.getBotUsername());
            } catch (TelegramApiException e) {
                log.error("Bot registration failed: {}", e.getMessage(), e);
            }
        }, "kaoflow-bot").start();
    }

    private void onNewSignal(Signal signal) {
        if (botInstance != null) {
            new Thread(() -> botInstance.sendSignalAlert(signal), "signal-broadcast").start();
        }
    }

    @Override
    public void stop() {
        log.info("Shutting down kaoFlow...");
        if (threadPool != null) threadPool.shutdown();
        DatabaseManager.getInstance().close();
        log.info("kaoFlow stopped");
    }

    public static void main(String[] args) {
        launch(args);
    }

    public static KaoFlowBot getBot() { return botInstance; }
}
