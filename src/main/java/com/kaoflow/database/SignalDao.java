package com.kaoflow.database;

import com.kaoflow.model.Signal;
import com.kaoflow.model.TradingPair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SignalDao {

    private static final Logger log = LoggerFactory.getLogger(SignalDao.class);
    private final DatabaseManager db = DatabaseManager.getInstance();

    public long insert(Signal signal) throws SQLException {
        String sql = """
            INSERT INTO signals
              (pair_id, signal_type, status, entry_price, take_profit, stop_loss,
               leverage, confidence, indicators_data, notes, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setLong(1, signal.getPair().getId());
            ps.setString(2, signal.getSignalType().name());
            ps.setString(3, signal.getStatus().name());
            ps.setBigDecimal(4, signal.getEntryPrice());
            ps.setBigDecimal(5, signal.getTakeProfit());
            ps.setBigDecimal(6, signal.getStopLoss());
            ps.setInt(7, signal.getLeverage());
            ps.setInt(8, signal.getConfidence());
            ps.setString(9, signal.getIndicatorsData());
            ps.setString(10, signal.getNotes());
            ps.setTimestamp(11, Timestamp.valueOf(
                signal.getCreatedAt() != null ? signal.getCreatedAt() : LocalDateTime.now()));

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    signal.setId(id);
                    return id;
                }
            }
        }
        return -1;
    }

    public void update(Signal signal) throws SQLException {
        String sql = """
            UPDATE signals SET
              status=?, close_price=?, pnl_percent=?, closed_at=?, notes=?
            WHERE id=?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, signal.getStatus().name());
            ps.setBigDecimal(2, signal.getClosePrice());
            ps.setBigDecimal(3, signal.getPnlPercent());
            ps.setTimestamp(4, signal.getClosedAt() != null ? Timestamp.valueOf(signal.getClosedAt()) : null);
            ps.setString(5, signal.getNotes());
            ps.setLong(6, signal.getId());
            ps.executeUpdate();
        }
    }

    public Optional<Signal> findById(long id) throws SQLException {
        String sql = "SELECT s.*, tp.symbol, tp.base_asset, tp.quote_asset " +
                     "FROM signals s JOIN trading_pairs tp ON s.pair_id=tp.id WHERE s.id=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapRow(rs));
            }
        }
        return Optional.empty();
    }

    public List<Signal> findAll(int limit, int offset) throws SQLException {
        String sql = "SELECT s.*, tp.symbol, tp.base_asset, tp.quote_asset " +
                     "FROM signals s JOIN trading_pairs tp ON s.pair_id=tp.id " +
                     "ORDER BY s.created_at DESC LIMIT ? OFFSET ?";
        return fetchList(sql, ps -> { ps.setInt(1, limit); ps.setInt(2, offset); });
    }

    public List<Signal> findActive() throws SQLException {
        String sql = "SELECT s.*, tp.symbol, tp.base_asset, tp.quote_asset " +
                     "FROM signals s JOIN trading_pairs tp ON s.pair_id=tp.id " +
                     "WHERE s.status='ACTIVE' ORDER BY s.created_at DESC";
        return fetchList(sql, ps -> {});
    }

    public List<Signal> findByPair(long pairId, int limit) throws SQLException {
        String sql = "SELECT s.*, tp.symbol, tp.base_asset, tp.quote_asset " +
                     "FROM signals s JOIN trading_pairs tp ON s.pair_id=tp.id " +
                     "WHERE s.pair_id=? ORDER BY s.created_at DESC LIMIT ?";
        return fetchList(sql, ps -> { ps.setLong(1, pairId); ps.setInt(2, limit); });
    }

    public List<Signal> findByDateRange(LocalDateTime from, LocalDateTime to) throws SQLException {
        String sql = "SELECT s.*, tp.symbol, tp.base_asset, tp.quote_asset " +
                     "FROM signals s JOIN trading_pairs tp ON s.pair_id=tp.id " +
                     "WHERE s.created_at BETWEEN ? AND ? ORDER BY s.created_at DESC";
        return fetchList(sql, ps -> {
            ps.setTimestamp(1, Timestamp.valueOf(from));
            ps.setTimestamp(2, Timestamp.valueOf(to));
        });
    }

    public long countByStatus(Signal.Status status) throws SQLException {
        String sql = "SELECT COUNT(*) FROM signals WHERE status=?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    public BigDecimal avgPnlPercent() throws SQLException {
        String sql = "SELECT AVG(pnl_percent) FROM signals WHERE pnl_percent IS NOT NULL";
        try (Connection conn = db.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                BigDecimal v = rs.getBigDecimal(1);
                return v != null ? v : BigDecimal.ZERO;
            }
        }
        return BigDecimal.ZERO;
    }

    private List<Signal> fetchList(String sql, ThrowingConsumer<PreparedStatement> binder) throws SQLException {
        List<Signal> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.accept(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    private Signal mapRow(ResultSet rs) throws SQLException {
        Signal s = new Signal();
        s.setId(rs.getLong("id"));

        TradingPair pair = new TradingPair();
        pair.setId(rs.getLong("pair_id"));
        pair.setSymbol(rs.getString("symbol"));
        pair.setBaseAsset(rs.getString("base_asset"));
        pair.setQuoteAsset(rs.getString("quote_asset"));
        s.setPair(pair);

        s.setSignalType(Signal.Type.valueOf(rs.getString("signal_type")));
        s.setStatus(Signal.Status.valueOf(rs.getString("status")));
        s.setEntryPrice(rs.getBigDecimal("entry_price"));
        s.setTakeProfit(rs.getBigDecimal("take_profit"));
        s.setStopLoss(rs.getBigDecimal("stop_loss"));
        s.setClosePrice(rs.getBigDecimal("close_price"));
        s.setLeverage(rs.getInt("leverage"));
        s.setConfidence(rs.getInt("confidence"));
        s.setPnlPercent(rs.getBigDecimal("pnl_percent"));
        s.setIndicatorsData(rs.getString("indicators_data"));
        s.setNotes(rs.getString("notes"));

        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) s.setCreatedAt(created.toLocalDateTime());
        Timestamp closed = rs.getTimestamp("closed_at");
        if (closed != null) s.setClosedAt(closed.toLocalDateTime());

        return s;
    }

    @FunctionalInterface
    interface ThrowingConsumer<T> {
        void accept(T t) throws SQLException;
    }
}
