package com.kaoflow.interfaces;

import com.kaoflow.model.Signal;

/**
 * Implemented by components that can dispatch trading alerts.
 */
public interface Alertable {

    void sendSignalAlert(Signal signal);

    void sendPriceAlert(String symbol, String message);

    void sendSystemAlert(String message);

    default String formatSignalMessage(Signal signal) {
        StringBuilder sb = new StringBuilder();
        sb.append("━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("🔔 *NEW SIGNAL* — *kaoFlow*\n");
        sb.append("━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append(signal.getTypeEmoji()).append(" | *").append(signal.getPair().getSymbol()).append("*\n\n");
        sb.append("💰 Entry:  `$").append(signal.getEntryPrice().toPlainString()).append("`\n");
        if (signal.getTakeProfit() != null) {
            sb.append("🎯 TP:     `$").append(signal.getTakeProfit().toPlainString()).append("`\n");
        }
        if (signal.getStopLoss() != null) {
            sb.append("🛡 SL:     `$").append(signal.getStopLoss().toPlainString()).append("`\n");
        }
        if (signal.getLeverage() > 1) {
            sb.append("⚡️ Lev:    `x").append(signal.getLeverage()).append("`\n");
        }
        sb.append("📊 Conf:   `").append(signal.getConfidence()).append("%`\n");
        if (signal.getRiskRewardRatio() != null) {
            sb.append("📐 R/R:    `").append(signal.getRiskRewardRatio()).append("`\n");
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("_⚠️ Not financial advice. Trade at your own risk._");
        return sb.toString();
    }
}
