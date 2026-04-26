package com.kaoflow.database;

import com.kaoflow.model.Payment;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class PaymentDao {

    private final DatabaseManager db = DatabaseManager.getInstance();

    public long insert(Payment payment) throws SQLException {
        String sql = """
            INSERT INTO payments (subscriber_id, plan_id, amount_usd, payment_method,
                                  transaction_id, status, notes, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, payment.getSubscriberId());
            ps.setLong(2, payment.getPlanId());
            ps.setBigDecimal(3, payment.getAmountUsd());
            ps.setString(4, payment.getPaymentMethod());
            ps.setString(5, payment.getTransactionId());
            ps.setString(6, payment.getStatus().name());
            ps.setString(7, payment.getNotes());
            ps.setTimestamp(8, Timestamp.valueOf(payment.getCreatedAt() != null ?
                    payment.getCreatedAt() : java.time.LocalDateTime.now()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) { payment.setId(keys.getLong(1)); return payment.getId(); }
            }
        }
        return -1;
    }

    public void confirm(long paymentId, String txId) throws SQLException {
        String sql = "UPDATE payments SET status='CONFIRMED', transaction_id=?, confirmed_at=NOW() WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, txId);
            ps.setLong(2, paymentId);
            ps.executeUpdate();
        }
    }

    public List<Payment> findAll(int limit, int offset) throws SQLException {
        String sql = """
            SELECT p.*, s.first_name, s.username, sp.name as plan_name
            FROM payments p
            LEFT JOIN subscribers s ON p.subscriber_id=s.id
            LEFT JOIN subscription_plans sp ON p.plan_id=sp.id
            ORDER BY p.created_at DESC LIMIT ? OFFSET ?
            """;
        List<Payment> list = new ArrayList<>();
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

    private Payment mapRow(ResultSet rs) throws SQLException {
        Payment p = new Payment();
        p.setId(rs.getLong("id"));
        p.setSubscriberId(rs.getLong("subscriber_id"));
        p.setPlanId(rs.getLong("plan_id"));
        p.setAmountUsd(rs.getBigDecimal("amount_usd"));
        p.setPaymentMethod(rs.getString("payment_method"));
        p.setTransactionId(rs.getString("transaction_id"));
        String statusStr = rs.getString("status");
        if (statusStr != null) p.setStatus(Payment.Status.valueOf(statusStr));
        p.setNotes(rs.getString("notes"));
        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) p.setCreatedAt(created.toLocalDateTime());
        Timestamp confirmed = rs.getTimestamp("confirmed_at");
        if (confirmed != null) p.setConfirmedAt(confirmed.toLocalDateTime());

        try { p.setSubscriberName(rs.getString("first_name")); } catch (SQLException ignored) {}
        try { p.setPlanName(rs.getString("plan_name")); } catch (SQLException ignored) {}
        return p;
    }
}
