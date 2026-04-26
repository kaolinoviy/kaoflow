package com.kaoflow.database;

import com.kaoflow.model.Candle;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CandleDao {

    private final DatabaseManager db = DatabaseManager.getInstance();

    public void batchInsert(List<Candle> candles) throws SQLException {
        String sql = """
            INSERT IGNORE INTO candles
              (pair_id, interval_type, open_time, open_price, high_price, low_price, close_price, volume, close_time)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            conn.setAutoCommit(false);
            for (Candle c : candles) {
                ps.setLong(1, c.getPairId());
                ps.setString(2, c.getIntervalType());
                ps.setLong(3, c.getOpenTime());
                ps.setBigDecimal(4, c.getOpen());
                ps.setBigDecimal(5, c.getHigh());
                ps.setBigDecimal(6, c.getLow());
                ps.setBigDecimal(7, c.getClose());
                ps.setBigDecimal(8, c.getVolume());
                ps.setLong(9, c.getCloseTime());
                ps.addBatch();
            }
            ps.executeBatch();
            conn.commit();
            conn.setAutoCommit(true);
        }
    }

    public List<Candle> findRecent(long pairId, String interval, int limit) throws SQLException {
        String sql = """
            SELECT * FROM candles
            WHERE pair_id=? AND interval_type=?
            ORDER BY open_time DESC LIMIT ?
            """;
        List<Candle> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, pairId);
            ps.setString(2, interval);
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        // Reverse so oldest → newest
        java.util.Collections.reverse(list);
        return list;
    }

    private Candle mapRow(ResultSet rs) throws SQLException {
        Candle c = new Candle();
        c.setId(rs.getLong("id"));
        c.setPairId(rs.getLong("pair_id"));
        c.setIntervalType(rs.getString("interval_type"));
        c.setOpenTime(rs.getLong("open_time"));
        c.setOpen(rs.getBigDecimal("open_price"));
        c.setHigh(rs.getBigDecimal("high_price"));
        c.setLow(rs.getBigDecimal("low_price"));
        c.setClose(rs.getBigDecimal("close_price"));
        c.setVolume(rs.getBigDecimal("volume"));
        c.setCloseTime(rs.getLong("close_time"));
        c.setClosed(true);
        return c;
    }
}
