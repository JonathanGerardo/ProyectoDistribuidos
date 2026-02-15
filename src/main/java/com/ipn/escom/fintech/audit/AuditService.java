package com.ipn.escom.fintech.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import java.sql.*;

import com.ipn.escom.fintech.common.model.Transaction;
import com.ipn.escom.fintech.transaction.TransactionQueue;

public class AuditService implements Runnable {

    private static final String DB_URL = "jdbc:mysql://" + System.getenv("DB_HOST") + ":3306/fintech_db?allowPublicKeyRetrieval=true&useSSL=false";
    private static final String DB_USER = System.getenv("DB_USER");
    private static final String DB_PASS = System.getenv("DB_PASS");

    private final TransactionQueue confirmedQueue;
    private final List<Transaction> transactionLog = new CopyOnWriteArrayList<>();

    private Thread workerThread;
    private volatile boolean running = false;

    public AuditService(TransactionQueue confirmedQueue) {
        this.confirmedQueue = confirmedQueue;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        workerThread = new Thread(this, "AuditService");
        workerThread.start();
    }

    public void stop() {
        running = false;
        if (workerThread != null) {
            workerThread.interrupt();
        }
    }

    public List<Transaction> getAllTransactions() {
        return Collections.unmodifiableList(transactionLog);
    }

    @Override
    public void run() {
        while (running) {
            try {
                Transaction tx = confirmedQueue.take();
                
                saveToDb(tx);

                transactionLog.add(tx);
                
                // Log consola
                System.out.println("AUDIT SAVED: " + tx.getId());
            } catch (InterruptedException e) {
                if (!running) {
                    break;
                }
            } catch (Exception e) {
                System.err.println("Error en AuditService: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    private void saveToDb(Transaction tx) {
        String sql = "INSERT INTO transactions (id, type, from_account, to_account, amount_in_cents, timestamp_millis) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tx.getId());
            ps.setString(2, tx.getType().toString());
            ps.setString(3, tx.getFromAccountId());
            ps.setString(4, tx.getToAccountId());
            ps.setLong(5, tx.getAmountInCents());
            ps.setLong(6, tx.getTimestampMillis());
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public List<GraphData> getTransactionStats() {
        List<GraphData> stats = new ArrayList<>();
        // Consulta: Agrupa por minuto (Y-m-d H:M), cuenta transacciones y suma montos
        String sql = "SELECT FROM_UNIXTIME(timestamp_millis/1000, '%Y-%m-%d %H:%i') as time_period, " +
                     "COUNT(*) as tx_count, " +
                     "SUM(amount_in_cents) as total_amount " +
                     "FROM transactions " +
                     "GROUP BY time_period " +
                     "ORDER BY time_period DESC LIMIT 30"; 

        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                GraphData data = new GraphData();
                data.timeLabel = rs.getString("time_period");
                data.transactionCount = rs.getInt("tx_count");
                data.totalAmountPesos = rs.getLong("total_amount") / 100.0;
                stats.add(data);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return stats;
    }

    public static class GraphData {
        public String timeLabel;
        public int transactionCount;
        public double totalAmountPesos;
    }
}
