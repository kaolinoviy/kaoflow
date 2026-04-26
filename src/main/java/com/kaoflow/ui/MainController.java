package com.kaoflow.ui;

import com.kaoflow.thread.ThreadPoolManager;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.ResourceBundle;

public class MainController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML private StackPane contentPane;

    @FXML private ToggleButton btnDashboard;
    @FXML private ToggleButton btnSignals;
    @FXML private ToggleButton btnSubscribers;
    @FXML private ToggleButton btnAnalytics;
    @FXML private ToggleButton btnSettings;

    @FXML private Label wsStatusDot;
    @FXML private Label wsStatusLabel;
    @FXML private Label botStatusLabel;

    private final Map<ToggleButton, String> viewMap  = new HashMap<>();
    private final Map<String, Node> cachedViews = new HashMap<>();

    private Timeline statusPoller;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        viewMap.put(btnDashboard,   "/fxml/DashboardView.fxml");
        viewMap.put(btnSignals,     "/fxml/SignalsView.fxml");
        viewMap.put(btnSubscribers, "/fxml/SubscribersView.fxml");
        viewMap.put(btnAnalytics,   "/fxml/AnalyticsView.fxml");
        viewMap.put(btnSettings,    "/fxml/SettingsView.fxml");

        for (ToggleButton btn : viewMap.keySet()) {
            btn.setOnAction(e -> navigateTo(btn));
        }

        // Load dashboard on start
        navigateTo(btnDashboard);

        // Poll WS status every 3s
        statusPoller = new Timeline(new KeyFrame(Duration.seconds(3), e -> updateStatusBar()));
        statusPoller.setCycleCount(Animation.INDEFINITE);
        statusPoller.play();
        updateStatusBar();
    }

    private void navigateTo(ToggleButton btn) {
        String fxmlPath = viewMap.get(btn);
        if (fxmlPath == null) return;

        Node view = cachedViews.computeIfAbsent(fxmlPath, path -> {
            try {
                return FXMLLoader.load(getClass().getResource(path));
            } catch (IOException e) {
                log.error("Failed to load view: {}", path, e);
                return new Label("Error loading view: " + path);
            }
        });

        contentPane.getChildren().setAll(view);

        // Keep only the selected button toggled
        viewMap.keySet().forEach(b -> b.setSelected(b == btn));
    }

    private void updateStatusBar() {
        ThreadPoolManager tpm = ThreadPoolManager.getInstance();
        boolean connected = tpm.isRunning() && tpm.getPriceMonitor() != null
                            && tpm.getPriceMonitor().isWsConnected();
        if (connected) {
            wsStatusDot.getStyleClass().setAll("dot-online");
            wsStatusLabel.setText("Live");
        } else {
            wsStatusDot.getStyleClass().setAll("dot-offline");
            wsStatusLabel.setText("Connecting...");
        }
    }

    public void shutdown() {
        if (statusPoller != null) statusPoller.stop();
    }
}
