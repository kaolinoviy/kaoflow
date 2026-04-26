package com.kaoflow.bot;

import com.kaoflow.interfaces.Alertable;
import com.kaoflow.model.Signal;
import com.kaoflow.model.Subscriber;
import com.kaoflow.model.SubscriptionPlan;
import com.kaoflow.service.SignalService;
import com.kaoflow.service.SubscriberService;
import com.kaoflow.service.SubscriptionPlanService;
import com.kaoflow.util.ConfigManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.ParseMode;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.*;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Main Telegram bot for kaoFlow.
 * Handles user-facing commands and admin commands.
 * Implements {@link Alertable} to broadcast signals.
 */
public class KaoFlowBot extends TelegramLongPollingBot implements Alertable {

    private static final Logger log = LoggerFactory.getLogger(KaoFlowBot.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd.MM HH:mm");

    private final ConfigManager           config      = ConfigManager.getInstance();
    private final SubscriberService       subService  = new SubscriberService();
    private final SignalService           sigService  = new SignalService();
    private final SubscriptionPlanService planService = new SubscriptionPlanService();

    private final Set<Long> adminIds = new HashSet<>();

    public KaoFlowBot() {
        super(ConfigManager.getInstance().getBotToken());
        for (long id : config.getAdminIds()) adminIds.add(id);
        log.info("KaoFlowBot initialized. Admins: {}", adminIds);
    }

    @Override
    public String getBotUsername() {
        return config.getBotUsername();
    }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasMessage() && update.getMessage().hasText()) {
                handleMessage(update.getMessage());
            } else if (update.hasCallbackQuery()) {
                handleCallback(update.getCallbackQuery());
            }
        } catch (Exception e) {
            log.error("Error processing update: {}", e.getMessage(), e);
        }
    }

    // ─── Message routing ──────────────────────────────────────────────────────

    private void handleMessage(Message msg) {
        String text = msg.getText().trim();
        long chatId = msg.getChatId();
        User from   = msg.getFrom();

        // Register/update subscriber on every interaction
        Subscriber sub = subService.registerOrGet(
            from.getId(), from.getUserName(),
            from.getFirstName(), from.getLastName(),
            from.getLanguageCode() != null ? from.getLanguageCode() : "en"
        );

        if (text.startsWith("/")) {
            String[] parts = text.split("\\s+", 2);
            String cmd = parts[0].toLowerCase().replace("@" + getBotUsername().toLowerCase(), "");
            String args = parts.length > 1 ? parts[1] : "";
            routeCommand(cmd, args, chatId, sub);
        }
    }

    private void routeCommand(String cmd, String args, long chatId, Subscriber sub) {
        switch (cmd) {
            case "/start"     -> handleStart(chatId, sub);
            case "/plans"     -> handlePlans(chatId);
            case "/subscribe" -> handleSubscribeRequest(chatId, sub);
            case "/signals"   -> handleSignals(chatId, sub);
            case "/stats"     -> handleStats(chatId, sub);
            case "/status"    -> handleStatus(chatId, sub);
            case "/help"      -> handleHelp(chatId);
            // Admin commands
            case "/broadcast" -> { if (isAdmin(sub)) handleBroadcast(args); }
            case "/grant"     -> { if (isAdmin(sub)) handleAdminGrant(chatId, args); }
            case "/ban"       -> { if (isAdmin(sub)) handleAdminBan(chatId, args); }
            case "/adminstat" -> { if (isAdmin(sub)) handleAdminStats(chatId); }
            default           -> send(chatId, "Unknown command. Use /help");
        }
    }

    // ─── User commands ────────────────────────────────────────────────────────

    private void handleStart(long chatId, Subscriber sub) {
        String name = sub.getFirstName() != null ? sub.getFirstName() : "trader";
        String msg = """
            👋 Welcome to *kaoFlow*, %s!

            I'm your crypto signal assistant powered by real-time technical analysis.
            
            📊 *What I do:*
            • Real-time signals for BTC, ETH, SOL & more
            • RSI + MACD + Bollinger Bands confluence
            • Entry price, Take Profit, Stop Loss on every signal
            
            Use /plans to see subscription options
            Use /signals to view recent signals (subscribers only)
            Use /stats to see platform statistics
            Use /help for all commands
            """.formatted(name);

        send(chatId, msg, mainKeyboard());
    }

    private void handlePlans(long chatId) {
        List<SubscriptionPlan> plans = planService.getAllActive();
        StringBuilder sb = new StringBuilder("💎 *kaoFlow Subscription Plans*\n\n");
        for (SubscriptionPlan plan : plans) {
            sb.append(plan.isFree() ? "🆓" : "⭐").append(" *").append(plan.getName()).append("*");
            sb.append(" — $").append(plan.getPriceUsd());
            if (!plan.isFree()) sb.append("/").append(plan.getDurationDays()).append("d");
            sb.append("\n");
            if (plan.getDescription() != null) sb.append("  └ ").append(plan.getDescription()).append("\n");
            sb.append("  └ Up to ").append(plan.getMaxSignalsPerDay()).append(" signals/day\n\n");
        }
        sb.append("To subscribe, contact the admin or use /subscribe");

        InlineKeyboardMarkup keyboard = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (SubscriptionPlan plan : plans) {
            if (!plan.isFree()) {
                InlineKeyboardButton btn = new InlineKeyboardButton();
                btn.setText("Subscribe: " + plan.getName() + " $" + plan.getPriceUsd());
                btn.setCallbackData("plan:" + plan.getId());
                rows.add(List.of(btn));
            }
        }
        keyboard.setKeyboard(rows);
        sendWithInlineKeyboard(chatId, sb.toString(), keyboard);
    }

    private void handleSubscribeRequest(long chatId, Subscriber sub) {
        if (sub.hasActiveSubscription()) {
            String end = sub.getSubscriptionEnd().format(FMT);
            send(chatId, "✅ You already have an active *" + sub.getPlan().getName()
                + "* subscription until " + end + ".\n\nUse /status to check details.");
            return;
        }
        handlePlans(chatId);
    }

    private void handleSignals(long chatId, Subscriber sub) {
        if (!sub.hasActiveSubscription() && !isAdmin(sub)) {
            send(chatId, "🔒 *Premium feature*\n\nYou need an active subscription to view signals.\n\nUse /plans to subscribe.");
            return;
        }

        List<Signal> signals = sigService.getAll(10, 0);
        if (signals.isEmpty()) {
            send(chatId, "No signals yet. Stay tuned! 📡");
            return;
        }

        StringBuilder sb = new StringBuilder("📊 *Recent Signals*\n\n");
        for (Signal s : signals) {
            sb.append(s.getStatusEmoji()).append(" ").append(s.getPair().getSymbol())
              .append(" ").append(s.getTypeEmoji()).append("\n");
            sb.append("  Entry: `$").append(s.getEntryPrice()).append("`");
            if (s.getPnlPercent() != null) {
                String sign = s.getPnlPercent().compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
                sb.append("  P&L: `").append(sign).append(s.getPnlPercent()).append("%`");
            }
            sb.append("\n  ").append(s.getCreatedAt().format(FMT)).append("\n\n");
        }
        send(chatId, sb.toString());
    }

    private void handleStats(long chatId, Subscriber sub) {
        SignalService.AnalyticsSnapshot analytics = sigService.getAnalytics();
        SubscriberService.StatsSnapshot subStats  = subService.getStats();

        String msg = """
            📈 *kaoFlow Statistics*

            ╔══════════════════════╗
            ║  *Signals*
            ║  Total:    %d
            ║  Active:   %d
            ║  Win Rate: %.1f%%
            ║  Avg P&L:  %s%%
            ╠══════════════════════╣
            ║  *Community*
            ║  Subscribers: %d
            ║  Active subs: %d
            ╚══════════════════════╝
            """.formatted(
                analytics.total(), analytics.active(),
                analytics.winRate(),
                analytics.avgPnl() != null ? analytics.avgPnl().toPlainString() : "—",
                subStats.total(), subStats.active()
            );
        send(chatId, msg);
    }

    private void handleStatus(long chatId, Subscriber sub) {
        StringBuilder sb = new StringBuilder("👤 *Your Account*\n\n");
        sb.append("Name: ").append(sub.getDisplayName()).append("\n");
        sb.append("Plan: ").append(sub.getPlan() != null ? sub.getPlan().getName() : "Free").append("\n");

        if (sub.hasActiveSubscription()) {
            sb.append("✅ Status: *Active*\n");
            sb.append("Expires: ").append(sub.getSubscriptionEnd().format(FMT)).append("\n");
            sb.append("Days left: ").append(sub.daysUntilExpiry()).append("\n");
        } else {
            sb.append("❌ Status: *Inactive*\n");
            sb.append("Use /subscribe to activate\n");
        }
        sb.append("\nSignals received: ").append(sub.getSignalsReceived());
        send(chatId, sb.toString());
    }

    private void handleHelp(long chatId) {
        String msg = """
            📖 *kaoFlow Commands*

            *User:*
            /start — Welcome screen
            /plans — View subscription plans
            /subscribe — Subscribe to premium
            /signals — Recent signals (premium)
            /stats — Platform statistics
            /status — Your account status
            /help — This message

            *Admin only:*
            /grant [tgId] [planId] — Grant subscription
            /ban [tgId] — Ban user
            /adminstat — Detailed admin stats
            /broadcast [message] — Send to all subscribers
            """;
        send(chatId, msg);
    }

    // ─── Admin commands ───────────────────────────────────────────────────────

    private void handleAdminGrant(long chatId, String args) {
        try {
            String[] parts = args.split("\\s+");
            if (parts.length < 2) { send(chatId, "Usage: /grant [telegram_id] [plan_id] [amount] [method]"); return; }
            long telegramId = Long.parseLong(parts[0]);
            long planId     = Long.parseLong(parts[1]);
            BigDecimal amount = parts.length > 2 ? new BigDecimal(parts[2]) : BigDecimal.ZERO;
            String method     = parts.length > 3 ? parts[3] : "manual";

            Optional<Subscriber> subOpt = subService.findByTelegramId(telegramId);
            if (subOpt.isEmpty()) { send(chatId, "❌ Subscriber not found: " + telegramId); return; }

            SubscriptionPlan plan = planService.findById(planId)
                .orElseThrow(() -> new IllegalArgumentException("Plan not found: " + planId));

            subService.grantSubscription(subOpt.get().getId(), plan, amount, method, "manual-" + System.currentTimeMillis());

            send(chatId, "✅ Subscription granted: " + plan.getName() + " → tg:" + telegramId);
            send(telegramId, "🎉 *Your subscription has been activated!*\n\nPlan: *" + plan.getName() + "*\nExpires in " + plan.getDurationDays() + " days.\n\nUse /signals to start receiving signals.");

        } catch (Exception e) {
            send(chatId, "❌ Error: " + e.getMessage());
        }
    }

    private void handleAdminBan(long chatId, String args) {
        try {
            long telegramId = Long.parseLong(args.trim());
            Optional<Subscriber> subOpt = subService.findByTelegramId(telegramId);
            if (subOpt.isEmpty()) { send(chatId, "❌ Subscriber not found"); return; }
            boolean isBanned = subOpt.get().isBanned();
            subService.ban(subOpt.get().getId(), !isBanned);
            send(chatId, (isBanned ? "✅ Unbanned" : "🚫 Banned") + ": tg:" + telegramId);
        } catch (Exception e) {
            send(chatId, "❌ Error: " + e.getMessage());
        }
    }

    private void handleAdminStats(long chatId) {
        SignalService.AnalyticsSnapshot analytics = sigService.getAnalytics();
        SubscriberService.StatsSnapshot subStats  = subService.getStats();
        String msg = """
            🔧 *Admin Dashboard*

            *Signals:*
            Total: %d | Active: %d
            TP Hits: %d | SL Hits: %d
            Win Rate: %.1f%% | Avg P&L: %s%%

            *Revenue:*
            Total: $%s
            Subscribers: %d total, %d active
            """.formatted(
                analytics.total(), analytics.active(),
                analytics.closedTp(), analytics.closedSl(),
                analytics.winRate(),
                analytics.avgPnl() != null ? analytics.avgPnl().toPlainString() : "—",
                subStats.revenue().toPlainString(),
                subStats.total(), subStats.active()
            );
        send(chatId, msg);
    }

    private void handleBroadcast(String text) {
        if (text.isBlank()) return;
        Set<Long> ids = subService.getActiveSubscriberIds();
        int sent = 0;
        for (long id : ids) {
            try {
                send(id, "📢 *Message from kaoFlow:*\n\n" + text);
                sent++;
                Thread.sleep(50); // Telegram rate limit
            } catch (Exception e) {
                log.warn("Broadcast failed to {}: {}", id, e.getMessage());
            }
        }
        log.info("Broadcast sent to {}/{} subscribers", sent, ids.size());
    }

    // ─── Callback handler ─────────────────────────────────────────────────────

    private void handleCallback(CallbackQuery cb) {
        String data   = cb.getData();
        long chatId   = cb.getMessage().getChatId();
        long fromId   = cb.getFrom().getId();

        if (data.startsWith("plan:")) {
            long planId = Long.parseLong(data.substring(5));
            planService.findById(planId).ifPresent(plan -> {
                String msg = "💳 *Subscribe to " + plan.getName() + "*\n\n" +
                    "Price: $" + plan.getPriceUsd() + " / " + plan.getDurationDays() + " days\n\n" +
                    "To complete payment, contact the admin with:\n" +
                    "`/pay " + plan.getId() + " " + fromId + "`\n\n" +
                    "Or the admin can manually grant it with:\n" +
                    "`/grant " + fromId + " " + plan.getId() + "`";
                send(chatId, msg);
            });
        }
        answerCallback(cb.getId());
    }

    // ─── Alertable implementation ─────────────────────────────────────────────

    @Override
    public void sendSignalAlert(Signal signal) {
        Set<Long> activeIds = subService.getActiveSubscriberIds();
        String message = formatSignalMessage(signal);
        int sent = 0;

        for (long telegramId : activeIds) {
            try {
                send(telegramId, message);
                subService.recordSignalDelivery(
                    subService.findByTelegramId(telegramId).map(s -> s.getId()).orElse(-1L)
                );
                sent++;
                Thread.sleep(35); // ~30 msg/sec within Telegram limits
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.warn("Signal delivery failed to {}: {}", telegramId, e.getMessage());
            }
        }
        log.info("Signal #{} broadcast: {}/{} delivered", signal.getId(), sent, activeIds.size());
    }

    @Override
    public void sendPriceAlert(String symbol, String message) {
        Set<Long> ids = subService.getActiveSubscriberIds();
        String text = "⚡️ *Price Alert — " + symbol + "*\n\n" + message;
        ids.forEach(id -> send(id, text));
    }

    @Override
    public void sendSystemAlert(String message) {
        adminIds.forEach(id -> send(id, "⚙️ *System Alert*\n\n" + message));
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private void send(long chatId, String text) {
        send(chatId, text, null);
    }

    private void send(long chatId, String text, ReplyKeyboardMarkup keyboard) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId);
        msg.setText(text);
        msg.setParseMode(ParseMode.MARKDOWN);
        msg.setDisableWebPagePreview(true);
        if (keyboard != null) msg.setReplyMarkup(keyboard);
        try {
            execute(msg);
        } catch (TelegramApiException e) {
            log.warn("Send failed to {}: {}", chatId, e.getMessage());
        }
    }

    private void sendWithInlineKeyboard(long chatId, String text, InlineKeyboardMarkup keyboard) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId);
        msg.setText(text);
        msg.setParseMode(ParseMode.MARKDOWN);
        msg.setDisableWebPagePreview(true);
        msg.setReplyMarkup(keyboard);
        try {
            execute(msg);
        } catch (TelegramApiException e) {
            log.warn("Send failed to {}: {}", chatId, e.getMessage());
        }
    }

    private void answerCallback(String callbackId) {
        try {
            execute(new org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery(callbackId));
        } catch (TelegramApiException ignored) {}
    }

    private ReplyKeyboardMarkup mainKeyboard() {
        ReplyKeyboardMarkup kb = new ReplyKeyboardMarkup();
        kb.setResizeKeyboard(true);
        KeyboardRow row1 = new KeyboardRow();
        row1.add(new KeyboardButton("📊 Signals"));
        row1.add(new KeyboardButton("💎 Plans"));
        KeyboardRow row2 = new KeyboardRow();
        row2.add(new KeyboardButton("📈 Stats"));
        row2.add(new KeyboardButton("👤 My Status"));
        kb.setKeyboard(List.of(row1, row2));
        return kb;
    }

    private boolean isAdmin(Subscriber sub) {
        return adminIds.contains(sub.getTelegramId());
    }
}
