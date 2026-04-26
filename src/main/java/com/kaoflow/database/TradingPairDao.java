package com.kaoflow.database;

import com.kaoflow.model.TradingPair;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class TradingPairDao {

    private final DatabaseManager db = DatabaseManager.getInstance();

    public long insert(TradingPair pair) throws SQLException {
        String sql = "INSERT INTO trading_pairs (symbol, base_asset, quote_asset, is_active) VALUES (?, ?, ?, ?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, pair.getSymbol());
            ps.setString(2, pair.getBaseAsset());
            ps.setString(3, pair.getQuoteAsset());
            ps.setBoolean(4, pair.isActive());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) { pair.setId(keys.getLong(1)); return pair.getId(); }
            }
        }
        return -1;
    }

    public void updatePrice(long pairId, BigDecimal price, BigDecimal change24h, BigDecimal volume24h) throws SQLException {
        String sql = "UPDATE trading_pairs SET last_price=?, price_change_24h=?, volume_24h=? WHERE id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, price);
            ps.setBigDecimal(2, change24h);
            ps.setBigDecimal(3, volume24h);
            ps.setLong(4, pairId);
            ps.executeUpdate();
        }
    }

    public Optional<TradingPair> findBySymbol(String symbol) throws SQLException {
        String sql = "SELECT * FROM trading_pairs WHERE symbol=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, symbol);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapRow(rs));
            }
        }
        return Optional.empty();
    }

    public List<TradingPair> findAllActive() throws SQLException {
        String sql = "SELECT * FROM trading_pairs WHERE is_active=TRUE ORDER BY symbol";
        List<TradingPair> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs));
        }
        return list;
    }

    public List<TradingPair> findAll() throws SQLException {
        String sql = "SELECT * FROM trading_pairs ORDER BY symbol";
        List<TradingPair> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs));
        }
        return list;
    }

    public void setActive(long id, boolean active) throws SQLException {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE trading_pairs SET is_active=? WHERE id=?")) {
            ps.setBoolean(1, active);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    private TradingPair mapRow(ResultSet rs) throws SQLException {
        TradingPair tp = new TradingPair();
        tp.setId(rs.getLong("id"));
        tp.setSymbol(rs.getString("symbol"));
        tp.setBaseAsset(rs.getString("base_asset"));
        tp.setQuoteAsset(rs.getString("quote_asset"));
        tp.setActive(rs.getBoolean("is_active"));
        tp.setLastPrice(rs.getBigDecimal("last_price"));
        tp.setPriceChange24h(rs.getBigDecimal("price_change_24h"));
        tp.setVolume24h(rs.getBigDecimal("volume_24h"));
        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) tp.setCreatedAt(created.toLocalDateTime());
        return tp;
    }
}
