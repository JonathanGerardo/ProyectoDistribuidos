package com.ipn.escom.fintech.auth;

import java.sql.*;

import com.ipn.escom.fintech.common.model.User;

public class CloudSqlUserRepository implements UserRepository {
    
    private static final String DB_URL = "jdbc:mysql://"+System.getenv("DB_HOST")+":3306/fintech_db?allowPublicKeyRetrieval=true&useSSL=false";
    private static final String DB_USER = System.getenv("DB_USER"); // ej: root o admin_fintech
    private static final String DB_PASS = System.getenv("DB_PASS");

    @Override
    public User findByCurp(String curp) {
        String sql = "SELECT curp, nombre, password FROM users WHERE curp = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            
            ps.setString(1, curp);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new User(
                        rs.getString("curp"),
                        rs.getString("nombre"),
                        rs.getString("password")
                    );
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    @Override
    public void save(User user) {
        String sql = "INSERT INTO users (curp, nombre, password) VALUES (?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            
            ps.setString(1, user.getCurp());
            ps.setString(2, user.getNombre());
            ps.setString(3, user.getPassword());
            
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
            throw new RuntimeException("Error al guardar usuario en BD", e);
        }
    }
}
