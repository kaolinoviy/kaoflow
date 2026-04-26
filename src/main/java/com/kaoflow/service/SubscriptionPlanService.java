package com.kaoflow.service;

import com.kaoflow.database.DatabaseManager;
import com.kaoflow.model.SubscriptionPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SubscriptionPlanService {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionPlanService.class);
    private final DatabaseManager db = DatabaseManager.getInstance();

    public List<SubscriptionPlan> getAllActive() {
        String sql = "SELECT * FROM subscription_plans WHERE is_active=TRUE ORDER BY price_usd";
        List<SubscriptionPlan> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            log.error("Failed to load plans: {}", e.getMessage());
        }
        return list;
    }

    public Optional<SubscriptionPlan> findById(long id) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM subscription_plans WHERE id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            log.error("Plan lookup failed: {}", e.getMessage());
        }
        return Optional.empty();
    }

    public void save(SubscriptionPlan plan) {
        if (plan.getId() == 0) insert(plan);
        else update(plan);
    }

    private void insert(SubscriptionPlan plan) {
        String sql = "INSERT INTO subscription_plans (name, description, price_usd, duration_days, max_signals_per_day, is_active) VALUES (?,?,?,?,?,?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, plan.getName());
            ps.setString(2, plan.getDescription());
            ps.setBigDecimal(3, plan.getPriceUsd());
            ps.setInt(4, plan.getDurationDays());
            ps.setInt(5, plan.getMaxSignalsPerDay());
            ps.setBoolean(6, plan.isActive());
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (k.next()) plan.setId(k.getLong(1));
            }
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    private void update(SubscriptionPlan plan) {
        String sql = "UPDATE subscription_plans SET name=?,description=?,price_usd=?,duration_days=?,max_signals_per_day=?,is_active=? WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, plan.getName());
            ps.setString(2, plan.getDescription());
            ps.setBigDecimal(3, plan.getPriceUsd());
            ps.setInt(4, plan.getDurationDays());
            ps.setInt(5, plan.getMaxSignalsPerDay());
            ps.setBoolean(6, plan.isActive());
            ps.setLong(7, plan.getId());
            ps.executeUpdate();
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    private SubscriptionPlan mapRow(ResultSet rs) throws SQLException {
        SubscriptionPlan p = new SubscriptionPlan();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setDescription(rs.getString("description"));
        p.setPriceUsd(rs.getBigDecimal("price_usd"));
        p.setDurationDays(rs.getInt("duration_days"));
        p.setMaxSignalsPerDay(rs.getInt("max_signals_per_day"));
        p.setFeaturesJson(rs.getString("features"));
        p.setActive(rs.getBoolean("is_active"));
        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) p.setCreatedAt(created.toLocalDateTime());
        return p;
    }
}
