package org.example;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DatabaseService {
    private static final String DB_URL = "jdbc:sqlite:flower_shop.db";

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    // ==================== USERS ====================
    public User getOrCreateUser(Long telegramId, String fullName) {
        // Проверяем, существует ли пользователь
        String checkSql = "SELECT id FROM users WHERE vk_user_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(checkSql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                int userId = rs.getInt("id");
                return new User(userId, telegramId, fullName != null ? fullName : "Пользователь");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        // Создаём нового пользователя
        String insertSql = """
            INSERT INTO users (vk_user_id, full_name, is_active, created_at) 
            VALUES (?, ?, 1, CURRENT_TIMESTAMP)
            """;

        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setLong(1, telegramId);
            pstmt.setString(2, fullName != null ? fullName : "Пользователь " + telegramId);
            pstmt.executeUpdate();

            ResultSet keys = pstmt.getGeneratedKeys();
            if (keys.next()) {
                int newUserId = keys.getInt(1);
                return new User(newUserId, telegramId, fullName != null ? fullName : "Пользователь");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    public boolean isAdmin(Long telegramId) {
        String sql = """
            SELECT 1 FROM users u
            JOIN user_roles ur ON u.id = ur.user_id
            JOIN roles r ON ur.role_id = r.id
            WHERE u.vk_user_id = ? AND r.code = 'admin'
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            return pstmt.executeQuery().next();
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // ==================== PRODUCTS ====================
    public List<Product> getActiveProducts() {
        List<Product> products = new ArrayList<>();
        String sql = "SELECT id, name, price FROM products WHERE is_active = 1 AND status = 'available'";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                products.add(new Product(rs.getInt("id"), rs.getString("name"), rs.getDouble("price")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return products;
    }

    public Product getProductById(int id) {
        String sql = "SELECT id, name, price FROM products WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new Product(rs.getInt("id"), rs.getString("name"), rs.getDouble("price"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== ORDERS ====================
    public boolean createOrder(UserSession session, int userId, double totalAmount) {
        String insertOrder = """
            INSERT INTO orders 
            (user_id, status, delivery_type, scheduled_at, total_amount) 
            VALUES (?, 'Создан', ?, ?, ?)
            """;

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);

            try (PreparedStatement pstmtOrder = conn.prepareStatement(insertOrder, Statement.RETURN_GENERATED_KEYS)) {

                pstmtOrder.setInt(1, userId);
                pstmtOrder.setString(2, session.getDeliveryType() != null ? session.getDeliveryType() : "Самовывоз");
                pstmtOrder.setString(3, session.getScheduledTime() != null ? session.getScheduledTime() : "Не указано");
                pstmtOrder.setDouble(4, totalAmount);

                pstmtOrder.executeUpdate();

                ResultSet keys = pstmtOrder.getGeneratedKeys();
                if (keys.next()) {
                    int orderId = keys.getInt(1);

                    // Добавляем товары в order_items
                    String insertItem = "INSERT INTO order_items (order_id, product_id, quantity) VALUES (?, ?, ?)";
                    try (PreparedStatement pstmtItems = conn.prepareStatement(insertItem)) {
                        for (var entry : session.getCart().entrySet()) {
                            pstmtItems.setInt(1, orderId);
                            pstmtItems.setInt(2, entry.getKey());
                            pstmtItems.setInt(3, entry.getValue());
                            pstmtItems.executeUpdate();
                        }
                    }
                }

                conn.commit();
                return true;
            } catch (SQLException ex) {
                conn.rollback();
                ex.printStackTrace();
                return false;
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // ==================== INVENTORY ====================
    public List<InventoryItem> getDeficientInventory() {
        List<InventoryItem> items = new ArrayList<>();
        String sql = "SELECT id, item_name, quantity_available, min_stock_level FROM inventory WHERE quantity_available < min_stock_level";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                items.add(new InventoryItem(
                        rs.getInt("id"),
                        rs.getString("item_name"),
                        rs.getDouble("quantity_available"),
                        rs.getDouble("min_stock_level")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    public void replenishInventory() {
        String sql = "UPDATE inventory SET quantity_available = quantity_available + 100 WHERE quantity_available < min_stock_level";
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (SQLException e) { e.printStackTrace(); }
    }
}