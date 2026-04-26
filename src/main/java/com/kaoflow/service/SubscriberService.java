package com.kaoflow.service;

import com.kaoflow.database.PaymentDao;
import com.kaoflow.database.SubscriberDao;
import com.kaoflow.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;

public class SubscriberService {

    private static final Logger log = LoggerFactory.getLogger(SubscriberService.class);

    private final SubscriberDao subscriberDao = new SubscriberDao();
    private final PaymentDao    paymentDao    = new PaymentDao();

    public Subscriber registerOrGet(long telegramId, String username,
                                    String firstName, String lastName, String langCode) {
        try {
            Optional<Subscriber> existing = subscriberDao.findByTelegramId(telegramId);
            if (existing.isPresent()) return existing.get();

            Subscriber sub = new Subscriber(telegramId, username, firstName, lastName);
            sub.setLanguageCode(langCode);
            sub.setCreatedAt(LocalDateTime.now());
            subscriberDao.insertOrUpdate(sub);
            log.info("New subscriber registered: {}", sub.getDisplayName());
            return sub;
        } catch (SQLException e) {
            log.error("Register subscriber failed: {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    public Optional<Subscriber> findByTelegramId(long telegramId) {
        try { return subscriberDao.findByTelegramId(telegramId); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    public List<Subscriber> getAll(int limit, int offset) {
        try { return subscriberDao.findAll(limit, offset); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    /**
     * Grants a subscription plan to a subscriber and records payment.
     */
    public void grantSubscription(long subscriberId, SubscriptionPlan plan,
                                  BigDecimal amountPaid, String paymentMethod, String txId) {
        try {
            LocalDateTime now  = LocalDateTime.now();
            LocalDateTime end  = now.plusDays(plan.getDurationDays());
            subscriberDao.updateSubscription(subscriberId, plan.getId(), now, end);

            if (amountPaid.compareTo(BigDecimal.ZERO) > 0) {
                Payment payment = new Payment(subscriberId, plan.getId(), amountPaid, paymentMethod);
                payment.confirm(txId);
                paymentDao.insert(payment);
                subscriberDao.addPayment(subscriberId, amountPaid);
            }

            log.info("Subscription granted: subscriberId={} plan={} until={}", subscriberId, plan.getName(), end);
        } catch (SQLException e) {
            log.error("Grant subscription failed: {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    public void ban(long subscriberId, boolean ban) {
        try {
            subscriberDao.ban(subscriberId, ban);
            log.info("Subscriber {} {}", subscriberId, ban ? "BANNED" : "UNBANNED");
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    /**
     * Returns telegram IDs of all subscribers who should receive the signal.
     * Uses HashSet for O(1) membership check.
     */
    public Set<Long> getActiveSubscriberIds() {
        try { return subscriberDao.findActiveSubscriberTelegramIds(); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }

    public void recordSignalDelivery(long subscriberId) {
        try { subscriberDao.incrementSignalsReceived(subscriberId); }
        catch (SQLException e) { log.warn("Could not increment signal count: {}", e.getMessage()); }
    }

    public StatsSnapshot getStats() {
        try {
            return new StatsSnapshot(
                subscriberDao.countTotal(),
                subscriberDao.countActive(),
                subscriberDao.totalRevenue()
            );
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public record StatsSnapshot(long total, long active, BigDecimal revenue) {}
}
