package com.kaoflow.ui;

import com.kaoflow.model.Subscriber;
import com.kaoflow.model.SubscriptionPlan;
import com.kaoflow.service.SubscriberService;
import com.kaoflow.service.SubscriptionPlanService;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.net.URL;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;

public class SubscribersController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(SubscribersController.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd.MM.yy HH:mm");
    private static final int PAGE_SIZE = 50;

    @FXML private TableView<Subscriber> subscribersTable;
    @FXML private TableColumn<Subscriber, String> colTgId;
    @FXML private TableColumn<Subscriber, String> colName;
    @FXML private TableColumn<Subscriber, String> colUsername;
    @FXML private TableColumn<Subscriber, String> colPlan;
    @FXML private TableColumn<Subscriber, String> colExpiry;
    @FXML private TableColumn<Subscriber, String> colPaid;
    @FXML private TableColumn<Subscriber, String> colSigRcvd;
    @FXML private TableColumn<Subscriber, String> colStatus;
    @FXML private TableColumn<Subscriber, Void>   colActions;

    @FXML private TextField searchField;
    @FXML private Label totalSubsLbl;
    @FXML private Label activeSubsLbl;
    @FXML private Label revenueLbl;
    @FXML private Label paginationLbl;
    @FXML private Button btnPrev;
    @FXML private Button btnNext;

    private final SubscriberService       subService  = new SubscriberService();
    private final SubscriptionPlanService planService = new SubscriptionPlanService();

    private int currentPage = 0;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        setupColumns();
        loadPage(0);
        loadStats();

        searchField.textProperty().addListener((obs, o, n) -> {
            if (n.isBlank()) loadPage(0);
        });
    }

    private void setupColumns() {
        colTgId.setCellValueFactory(c     -> new SimpleStringProperty(String.valueOf(c.getValue().getTelegramId())));
        colName.setCellValueFactory(c     -> new SimpleStringProperty(c.getValue().getDisplayName()));
        colUsername.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getUsername() != null ? "@" + c.getValue().getUsername() : "—"));
        colPlan.setCellValueFactory(c     -> new SimpleStringProperty(
            c.getValue().getPlan() != null ? c.getValue().getPlan().getName() : "Free"));
        colExpiry.setCellValueFactory(c   -> new SimpleStringProperty(
            c.getValue().getSubscriptionEnd() != null ? c.getValue().getSubscriptionEnd().format(FMT) : "—"));
        colPaid.setCellValueFactory(c     -> new SimpleStringProperty(
            "$" + c.getValue().getTotalPaidUsd().toPlainString()));
        colSigRcvd.setCellValueFactory(c  -> new SimpleStringProperty(
            String.valueOf(c.getValue().getSignalsReceived())));

        colStatus.setCellValueFactory(c   -> new SimpleStringProperty(
            c.getValue().isBanned()             ? "🚫 Banned"
            : c.getValue().hasActiveSubscription() ? "✅ Active"
            : "⏸ Inactive"));

        colStatus.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                if (item.contains("Active"))   setStyle("-fx-text-fill: #a6e3a1;");
                else if (item.contains("Banned")) setStyle("-fx-text-fill: #f38ba8;");
                else                              setStyle("-fx-text-fill: #f9e2af;");
            }
        });

        setupActionsColumn();
    }

    private void setupActionsColumn() {
        colActions.setCellFactory(col -> new TableCell<>() {
            private final Button btnGrant = new Button("Grant");
            private final Button btnBan   = new Button("Ban");
            {
                btnGrant.getStyleClass().add("btn-secondary-small");
                btnBan.getStyleClass().add("btn-danger");
                btnGrant.setOnAction(e -> {
                    Subscriber s = getTableView().getItems().get(getIndex());
                    showGrantDialog(s);
                });
                btnBan.setOnAction(e -> {
                    Subscriber s = getTableView().getItems().get(getIndex());
                    String action = s.isBanned() ? "Unban" : "Ban";
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                        action + " " + s.getDisplayName() + "?", ButtonType.YES, ButtonType.NO);
                    confirm.showAndWait().ifPresent(bt -> {
                        if (bt == ButtonType.YES) {
                            subService.ban(s.getId(), !s.isBanned());
                            loadPage(currentPage);
                        }
                    });
                });
            }
            @Override protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                if (empty) { setGraphic(null); return; }
                Subscriber s = getTableView().getItems().get(getIndex());
                btnBan.setText(s.isBanned() ? "Unban" : "Ban");
                javafx.scene.layout.HBox box = new javafx.scene.layout.HBox(4, btnGrant, btnBan);
                setGraphic(box);
            }
        });
    }

    private void showGrantDialog(Subscriber sub) {
        List<SubscriptionPlan> plans = planService.getAllActive();
        if (plans.isEmpty()) { showError("No active plans found"); return; }

        ChoiceDialog<SubscriptionPlan> dialog = new ChoiceDialog<>(plans.get(0), plans);
        dialog.setTitle("Grant Subscription");
        dialog.setHeaderText("Grant subscription to: " + sub.getDisplayName());
        dialog.setContentText("Select plan:");
        dialog.getDialogPane().getStylesheets().add(
            getClass().getResource("/css/dark-theme.css").toExternalForm());

        Optional<SubscriptionPlan> choice = dialog.showAndWait();
        if (choice.isEmpty()) return;

        TextInputDialog amountDialog = new TextInputDialog("0.00");
        amountDialog.setTitle("Payment Amount");
        amountDialog.setHeaderText("Amount paid (0 for free grant):");
        amountDialog.setContentText("USD:");
        amountDialog.showAndWait().ifPresent(amtStr -> {
            try {
                BigDecimal amount = new BigDecimal(amtStr.trim());
                subService.grantSubscription(sub.getId(), choice.get(), amount, "manual", "admin-" + System.currentTimeMillis());
                loadPage(currentPage);
                loadStats();
                showInfo("Subscription granted: " + choice.get().getName());
            } catch (NumberFormatException e) {
                showError("Invalid amount");
            }
        });
    }

    private void loadPage(int page) {
        currentPage = page;
        new Thread(() -> {
            try {
                List<Subscriber> data = subService.getAll(PAGE_SIZE, page * PAGE_SIZE);
                String q = searchField.getText();
                if (q != null && !q.isBlank()) {
                    String lq = q.toLowerCase();
                    data = data.stream().filter(s ->
                        (s.getDisplayName() != null && s.getDisplayName().toLowerCase().contains(lq))
                        || (s.getUsername() != null && s.getUsername().toLowerCase().contains(lq))
                        || String.valueOf(s.getTelegramId()).contains(lq)
                    ).toList();
                }
                final List<Subscriber> result = data;
                Platform.runLater(() -> {
                    subscribersTable.setItems(FXCollections.observableArrayList(result));
                    paginationLbl.setText("Page " + (page + 1));
                    btnPrev.setDisable(page == 0);
                    btnNext.setDisable(result.size() < PAGE_SIZE);
                });
            } catch (Exception e) {
                log.warn("Subscribers load skipped: {}", e.getMessage());
            }
        }, "subs-loader").start();
    }

    private void loadStats() {
        new Thread(() -> {
            try {
                SubscriberService.StatsSnapshot stats = subService.getStats();
                Platform.runLater(() -> {
                    totalSubsLbl.setText(String.valueOf(stats.total()));
                    activeSubsLbl.setText(String.valueOf(stats.active()));
                    revenueLbl.setText("$" + stats.revenue().toPlainString());
                });
            } catch (Exception e) {
                log.warn("Stats load skipped: {}", e.getMessage());
            }
        }, "stats-loader").start();
    }

    @FXML private void onRefresh()    { loadPage(currentPage); loadStats(); }
    @FXML private void onGrantAccess(){ showGrantDialog(new Subscriber()); }
    @FXML private void onPrevPage()   { if (currentPage > 0) loadPage(currentPage - 1); }
    @FXML private void onNextPage()   { loadPage(currentPage + 1); }

    private void showInfo(String msg)  {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK); a.showAndWait();
    }
    private void showError(String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR, msg, ButtonType.OK); a.showAndWait();
    }
}
