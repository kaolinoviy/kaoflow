package com.kaoflow.database;

import com.kaoflow.model.Subscriber;
import com.kaoflow.model.SubscriptionPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class SubscriberDao {

    private static final Logger log = LoggerFactory.getLogger(SubscriberDao.class);
    private final DatabaseManager db = DatabaseManager.getInstance();

    public long insertOrUpdate(Subscriber sub) throws SQLException {
        String sql = """
            INSERT INTO subscribers
              (telegram_id, username, first_name, last_name, language_code,
               plan_id, subscription_start, subscription_end, is_active, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
              username=VALUES(username), first_name=VALUES(first_name),
              last_name=VALUES(last_name), language_code=VALUES(language_code),
              updated_at=NOW()
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setLong(1, sub.getTelegramId());
            ps.setString(2, sub.getUsername());
            ps.setString(3, sub.getFirstName());
            ps.setString(4, sub.getLastName());
            ps.setString(5, sub.getLanguageCode());
            ps.setObject(6, sub.getPlan() != null ? sub.getPlan().getId() : null);
            ps.setTimestamp(7, sub.getSubscriptionStart() != null ? Timestamp.valueOf(sub.getSubscriptionStart()) : null);
            ps.setTimestamp(8, sub.getSubscriptionEnd()   != null ? Timestamp.valueOf(sub.getSubscriptionEnd())   : null);
            ps.setBoolean(9, sub.isActive());
            ps.setTimestamp(10, Timestamp.valueOf(sub.getCreatedAt() != null ? sub.getCreatedAt() : LocalDateTime.now()));

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    sub.setId(keys.getLong(1));
                    return sub.getId();
                }
            }
            // Existing row – fetch id
            return findByTelegramId(sub.getTelegramId()).map(Subscriber::getId).orElse(-1L);
        }
    }

    public void updateSubscription(long subscriberId, long planId,
                                    LocalDateTime start, LocalDateTime end) throws SQLException {
        String sql = "UPDATE subscribers SET plan_id=?, subscription_start=?, subscription_end=?, updated_at=NOW() WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, planId);
            ps.setTimestamp(2, Timestamp.valueOf(start));
            ps.setTimestamp(3, Timestamp.valueOf(end));
            ps.setLong(4, subscriberId);
            ps.executeUpdate();
        }
    }

    public void ban(long subscriberId, boolean banned) throws SQLException {
        String sql = "UPDATE subscribers SET is_banned=?, updated_at=NOW() WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, banned);
            ps.setLong(2, subscriberId);
            ps.executeUpdate();
        }
    }

    public void incrementSignalsReceived(long subscriberId) throws SQLException {
        String sql = "UPDATE subscribers SET signals_received=signals_received+1 WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, subscriberId);
            ps.executeUpdate();
        }
    }

    public void addPayment(long subscriberId, BigDecimal amount) throws SQLException {
        String sql = "UPDATE subscribers SET total_paid_usd=total_paid_usd+? WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount);
            ps.setLong(2, subscriberId);
            ps.executeUpdate();
        }
    }

    public Optional<Subscriber> findByTelegramId(long telegramId) throws SQLException {
        String sql = buildSelectJoin() + " WHERE s.telegram_id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, telegramId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapRow(rs));
            }
        }
        return Optional.empty();
    }

    public List<Subscriber> findAll(int limit, int offset) throws SQLException {
        String sql = buildSelectJoin() + " ORDER BY s.created_at DESC LIMIT ? OFFSET ?";
        List<Subscriber> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    /**
     * Returns a HashSet of subscribers with active subscriptions — used for O(1) lookup.
     */
    public Set<Long> findActiveSubscriberTelegramIds() throws SQLException {
        String sql = "SELECT telegram_id FROM subscribers " +
                     "WHERE is_active=TRUE AND is_banned=FALSE " +
                     "AND subscription_end > NOW() AND plan_id IS NOT NULL";
        Set<Long> ids = new HashSet<>();
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) ids.add(rs.getLong(1));
        }
        return ids;
    }

    public long countTotal() throws SQLException {
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM subscribers")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    public long countActive() throws SQLException {
        String sql = "SELECT COUNT(*) FROM subscribers WHERE is_active=TRUE AND is_banned=FALSE " +
                     "AND subscription_end > NOW()";
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    public BigDecimal totalRevenue() throws SQLException {
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT SUM(total_paid_usd) FROM subscribers")) {
            if (rs.next()) {
                BigDecimal v = rs.getBigDecimal(1);
                return v != null ? v : BigDecimal.ZERO;
            }
        }
        return BigDecimal.ZERO;
    }

    private String buildSelectJoin() {
        return """
            SELECT s.*,
                   sp.name as plan_name, sp.price_usd as plan_price,
                   sp.duration_days, sp.max_signals_per_day
            FROM subscribers s
            LEFT JOIN subscription_plans sp ON s.plan_id=sp.id
            """;
    }

    private Subscriber mapRow(ResultSet rs) throws SQLException {
        Subscriber sub = new Subscriber();
        sub.setId(rs.getLong("id"));
        sub.setTelegramId(rs.getLong("telegram_id"));
        sub.setUsername(rs.getString("username"));
        sub.setFirstName(rs.getString("first_name"));
        sub.setLastName(rs.getString("last_name"));
        sub.setLanguageCode(rs.getString("language_code"));
        sub.setActive(rs.getBoolean("is_active"));
        sub.setBanned(rs.getBoolean("is_banned"));
        sub.setTotalPaidUsd(rs.getBigDecimal("total_paid_usd"));
        sub.setSignalsReceived(rs.getInt("signals_received"));

        Timestamp start = rs.getTimestamp("subscription_start");
        Timestamp end   = rs.getTimestamp("subscription_end");
        if (start != null) sub.setSubscriptionStart(start.toLocalDateTime());
        if (end   != null) sub.setSubscriptionEnd(end.toLocalDateTime());

        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) sub.setCreatedAt(created.toLocalDateTime());

        String planName = rs.getString("plan_name");
        if (planName != null) {
            SubscriptionPlan plan = new SubscriptionPlan();
            plan.setId(rs.getLong("plan_id"));
            plan.setName(planName);
            plan.setPriceUsd(rs.getBigDecimal("plan_price"));
            plan.setDurationDays(rs.getInt("duration_days"));
            plan.setMaxSignalsPerDay(rs.getInt("max_signals_per_day"));
            sub.setPlan(plan);
        }
        return sub;
    }
}
