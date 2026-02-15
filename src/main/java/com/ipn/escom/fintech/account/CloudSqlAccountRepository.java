package com.ipn.escom.fintech.account;

import java.sql.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.ipn.escom.fintech.common.model.Account;

public class CloudSqlAccountRepository implements AccountRepository {
    
    private static final String DB_URL = "jdbc:mysql://" + System.getenv("DB_HOST") + ":3306/fintech_db?allowPublicKeyRetrieval=true&useSSL=false";
    private static final String DB_USER = System.getenv("DB_USER");
    private static final String DB_PASS = System.getenv("DB_PASS");

    @Override
    public Account findById(String accountId) {
        String sql = "SELECT id, owner_curp, balance_in_cents FROM accounts WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return new Account(rs.getString("id"), rs.getString("owner_curp"), rs.getLong("balance_in_cents"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    @Override
    public void save(Account account) {
        // En un sistema real, usaríamos transacciones completas, aquí un UPDATE simple
        String sql = "UPDATE accounts SET balance_in_cents = ? WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, account.getBalanceInCents());
            ps.setString(2, account.getId());
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    @Override
    public Collection<Account> findAll() {
        List<Account> accounts = new ArrayList<>();
        String sql = "SELECT id, owner_curp, balance_in_cents FROM accounts";
        
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
             
            while (rs.next()) {
                accounts.add(new Account(
                    rs.getString("id"),
                    rs.getString("owner_curp"),
                    rs.getLong("balance_in_cents")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return accounts; 
    }

    @Override
    public Account depositAtomic(String accountId, long amount) {
        return performAtomicOperation(accountId, amount, true);
    }

    @Override
    public Account withdrawAtomic(String accountId, long amount) {
        return performAtomicOperation(accountId, amount, false);
    }

    private Account performAtomicOperation(String accountId, long amount, boolean isDeposit) {
        String selectSql = "SELECT id, owner_curp, balance_in_cents FROM accounts WHERE id = ? FOR UPDATE";
        String updateSql = "UPDATE accounts SET balance_in_cents = ? WHERE id = ?";
        
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
            conn.setAutoCommit(false); // INICIO TRANSACCIÓN

            try (PreparedStatement psSelect = conn.prepareStatement(selectSql)) {
                psSelect.setString(1, accountId);
                ResultSet rs = psSelect.executeQuery();
                
                if (!rs.next()) throw new IllegalArgumentException("Cuenta no encontrada");
                
                Account acc = new Account(rs.getString("id"), rs.getString("owner_curp"), rs.getLong("balance_in_cents"));
                
                // Lógica de negocio DENTRO de la transacción
                if (isDeposit) {
                    acc.deposit(amount);
                } else {
                    acc.withdraw(amount); // Esto lanzará excepción si no hay fondos
                }

                try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                    psUpdate.setLong(1, acc.getBalanceInCents());
                    psUpdate.setString(2, acc.getId());
                    psUpdate.executeUpdate();
                }

                conn.commit(); // CONFIRMAR CAMBIOS
                return acc;

            } catch (Exception e) {
                conn.rollback(); // DESHACER SI HUBO ERROR
                throw new RuntimeException(e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error de BD", e);
        }
    }

    @Override
    public void transferAtomic(String fromId, String toId, long amount) {
        String selectSql = "SELECT id, owner_curp, balance_in_cents FROM accounts WHERE id = ? FOR UPDATE";
        String updateSql = "UPDATE accounts SET balance_in_cents = ? WHERE id = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
            conn.setAutoCommit(false);

            try {
                // Ordenar IDs para evitar Deadlocks (Interbloqueos) si dos usuarios se transfieren mutuamente
                String firstId = fromId.compareTo(toId) < 0 ? fromId : toId;
                String secondId = fromId.compareTo(toId) < 0 ? toId : fromId;

                Account from = null;
                Account to = null;

                // 1. Bloquear ambas cuentas
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setString(1, firstId);
                    ResultSet rs = ps.executeQuery();
                    if(rs.next()) {
                        Account tmp = new Account(rs.getString("id"), rs.getString("owner_curp"), rs.getLong("balance_in_cents"));
                        if (firstId.equals(fromId)) from = tmp; else to = tmp;
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setString(1, secondId);
                    ResultSet rs = ps.executeQuery();
                    if(rs.next()) {
                        Account tmp = new Account(rs.getString("id"), rs.getString("owner_curp"), rs.getLong("balance_in_cents"));
                        if (secondId.equals(fromId)) from = tmp; else to = tmp;
                    }
                }

                if (from == null || to == null) throw new IllegalArgumentException("Cuenta no encontrada");

                // 2. Operar en memoria
                from.withdraw(amount);
                to.deposit(amount);

                // 3. Guardar cambios
                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setLong(1, from.getBalanceInCents());
                    ps.setString(2, from.getId());
                    ps.executeUpdate();

                    ps.setLong(1, to.getBalanceInCents());
                    ps.setString(2, to.getId());
                    ps.executeUpdate();
                }

                conn.commit(); // ÉXITO TOTAL

            } catch (Exception e) {
                conn.rollback();
                throw new RuntimeException(e.getMessage());
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error de BD", e);
        }
    }
}
