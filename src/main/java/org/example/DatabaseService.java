package org.example;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DatabaseService {
    private static final String DB_URL = "jdbc:sqlite:flower_shop.db";

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    // ==================== USERS ====================

    public User getOrCreateUser(Long telegramId, String fullName) {
        String checkSql = "SELECT id, full_name FROM users WHERE telegram_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(checkSql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                int userId = rs.getInt("id");
                String name = rs.getString("full_name");
                return new User(userId, telegramId, name != null ? name : "Пользователь");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        String insertSql = """
            INSERT INTO users (telegram_id, full_name, is_active, created_at)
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

    public boolean hasRole(Long telegramId, String roleCode) {
        String sql = """
            SELECT 1 FROM users u
            JOIN user_roles ur ON u.id = ur.user_id
            JOIN roles r ON ur.role_id = r.id
            WHERE u.telegram_id = ? AND r.code = ?
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            pstmt.setString(2, roleCode);
            return pstmt.executeQuery().next();
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean isAdmin(Long telegramId) {
        return hasRole(telegramId, "admin");
    }

    public boolean isFlorist(Long telegramId) {
        return hasRole(telegramId, "florist");
    }

    // ==================== PRODUCTS ====================

    public List<Product> getActiveProducts() {
        List<Product> products = new ArrayList<>();
        String sql = "SELECT id, name, composition, price FROM products WHERE is_active = 1 AND status = 'available'";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                products.add(new Product(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("composition"),
                        rs.getDouble("price")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return products;
    }

    public Product getProductById(int id) {
        String sql = "SELECT id, name, composition, price FROM products WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new Product(rs.getInt("id"), rs.getString("name"),
                        rs.getString("composition"), rs.getDouble("price"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== ORDERS ====================

    public int createOrder(UserSession session, int userId, double totalAmount) {
        String insertOrder = """
            INSERT INTO orders
            (user_id, status, delivery_type, address, scheduled_at, total_amount, created_at)
            VALUES (?, ?, ?, ?, ?, ?, datetime('now'))
            """;

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement pstmtOrder = conn.prepareStatement(insertOrder, Statement.RETURN_GENERATED_KEYS)) {
                pstmtOrder.setInt(1, userId);
                pstmtOrder.setString(2, OrderStatus.CREATED.getDisplayName());
                pstmtOrder.setString(3, session.getDeliveryType() != null ? session.getDeliveryType() : "Самовывоз");
                pstmtOrder.setString(4, session.getAddress() != null ? session.getAddress() : "");
                pstmtOrder.setString(5, session.getScheduledTime() != null ? session.getScheduledTime() : "Не указано");
                pstmtOrder.setDouble(6, totalAmount);
                pstmtOrder.executeUpdate();

                ResultSet keys = pstmtOrder.getGeneratedKeys();
                if (keys.next()) {
                    int orderId = keys.getInt(1);

                    String insertItem = """
                        INSERT INTO order_items (order_id, product_id, quantity, price_at_time, item_total)
                        VALUES (?, ?, ?, ?, ?)
                        """;
                    try (PreparedStatement pstmtItems = conn.prepareStatement(insertItem)) {
                        for (Map.Entry<Integer, Integer> entry : session.getCart().entrySet()) {
                            Product p = getProductById(entry.getKey());
                            double itemTotal = (p != null ? p.price : 0) * entry.getValue();
                            pstmtItems.setInt(1, orderId);
                            pstmtItems.setInt(2, entry.getKey());
                            pstmtItems.setInt(3, entry.getValue());
                            pstmtItems.setDouble(4, p != null ? p.price : 0);
                            pstmtItems.setDouble(5, itemTotal);
                            pstmtItems.executeUpdate();
                        }
                    }
                    conn.commit();
                    return orderId;
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                ex.printStackTrace();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return -1;
    }

    public Order getOrderById(int orderId) {
        String sql = """
            SELECT id, user_id, florist_id, status, delivery_type,
                   address, scheduled_at, total_amount, created_at
            FROM orders WHERE id = ?
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                Integer floristId = rs.getObject("florist_id") != null ? rs.getInt("florist_id") : null;
                return new Order(
                        rs.getInt("id"), rs.getInt("user_id"), floristId,
                        rs.getString("status"), rs.getString("delivery_type"),
                        rs.getString("address"),
                        rs.getString("scheduled_at"), rs.getDouble("total_amount"),
                        rs.getString("created_at")
                );
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    public List<Order> getOrdersByUser(int userId) {
        List<Order> orders = new ArrayList<>();
        String sql = """
            SELECT id, user_id, florist_id, status, delivery_type,
                   address, scheduled_at, total_amount, created_at
            FROM orders WHERE user_id = ?
            ORDER BY id DESC
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                Integer floristId = rs.getObject("florist_id") != null ? rs.getInt("florist_id") : null;
                orders.add(new Order(
                        rs.getInt("id"), rs.getInt("user_id"), floristId,
                        rs.getString("status"), rs.getString("delivery_type"),
                        rs.getString("address"),
                        rs.getString("scheduled_at"), rs.getDouble("total_amount"),
                        rs.getString("created_at")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    public List<Order> getOrdersByStatus(String status) {
        List<Order> orders = new ArrayList<>();
        String sql = """
            SELECT id, user_id, florist_id, status, delivery_type,
                   address, scheduled_at, total_amount, created_at
            FROM orders WHERE status = ?
            ORDER BY id ASC
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, status);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                Integer floristId = rs.getObject("florist_id") != null ? rs.getInt("florist_id") : null;
                orders.add(new Order(
                        rs.getInt("id"), rs.getInt("user_id"), floristId,
                        rs.getString("status"), rs.getString("delivery_type"),
                        rs.getString("address"),
                        rs.getString("scheduled_at"), rs.getDouble("total_amount"),
                        rs.getString("created_at")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    public List<Order> getFloristActiveOrders(int floristUserId) {
        List<Order> orders = new ArrayList<>();
        String sql = """
            SELECT id, user_id, florist_id, status, delivery_type,
                   address, scheduled_at, total_amount, created_at
            FROM orders WHERE florist_id = ? AND status IN (?, ?)
            ORDER BY id ASC
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, floristUserId);
            pstmt.setString(2, OrderStatus.IN_PROGRESS.getDisplayName());
            pstmt.setString(3, OrderStatus.AWAITING_CLIENT.getDisplayName());
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                Integer floristId = rs.getObject("florist_id") != null ? rs.getInt("florist_id") : null;
                orders.add(new Order(
                        rs.getInt("id"), rs.getInt("user_id"), floristId,
                        rs.getString("status"), rs.getString("delivery_type"),
                        rs.getString("address"),
                        rs.getString("scheduled_at"), rs.getDouble("total_amount"),
                        rs.getString("created_at")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    public boolean updateOrderStatus(int orderId, String newStatus) {
        String sql = "UPDATE orders SET status = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, newStatus);
            pstmt.setInt(2, orderId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean assignFlorist(int orderId, int floristUserId) {
        String sql = "UPDATE orders SET florist_id = ?, status = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, floristUserId);
            pstmt.setString(2, OrderStatus.IN_PROGRESS.getDisplayName());
            pstmt.setInt(3, orderId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public List<OrderItemDetail> getOrderItems(int orderId) {
        List<OrderItemDetail> items = new ArrayList<>();
        String sql = """
            SELECT p.name, oi.quantity, oi.price_at_time
            FROM order_items oi
            JOIN products p ON oi.product_id = p.id
            WHERE oi.order_id = ?
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                items.add(new OrderItemDetail(
                        rs.getString("name"),
                        rs.getInt("quantity"),
                        rs.getDouble("price_at_time")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    public Long getUserTelegramId(int userId) {
        String sql = "SELECT telegram_id FROM users WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getLong("telegram_id");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== ORDER PHOTOS ====================

    public boolean saveOrderPhoto(int orderId, int uploadedBy, String photoPath) {
        String sql = """
            INSERT INTO order_photos (order_id, uploaded_by, photo_path, created_at)
            VALUES (?, ?, ?, datetime('now'))
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            pstmt.setInt(2, uploadedBy);
            pstmt.setString(3, photoPath);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public String getOrderPhotoPath(int orderId) {
        String sql = "SELECT photo_path FROM order_photos WHERE order_id = ? ORDER BY id DESC LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getString("photo_path");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== INVENTORY ====================

    public List<InventoryItem> getAllInventory() {
        List<InventoryItem> items = new ArrayList<>();
        String sql = """
            SELECT id, item_name, variety_color, unit, quantity_available, min_stock_level
            FROM inventory ORDER BY item_name, variety_color
            """;
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                items.add(new InventoryItem(
                        rs.getInt("id"),
                        rs.getString("item_name"),
                        rs.getString("variety_color"),
                        rs.getString("unit"),
                        rs.getDouble("quantity_available"),
                        rs.getDouble("min_stock_level")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    public List<InventoryItem> getDeficientInventory() {
        List<InventoryItem> items = new ArrayList<>();
        String sql = """
            SELECT id, item_name, variety_color, unit, quantity_available, min_stock_level
            FROM inventory WHERE quantity_available < min_stock_level
            """;
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                items.add(new InventoryItem(
                        rs.getInt("id"),
                        rs.getString("item_name"),
                        rs.getString("variety_color"),
                        rs.getString("unit"),
                        rs.getDouble("quantity_available"),
                        rs.getDouble("min_stock_level")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    public List<ComponentShortage> checkOrderInventory(int orderId) {
        List<ComponentShortage> shortages = new ArrayList<>();
        String sql = """
            SELECT inv.id AS inv_id, inv.item_name, inv.variety_color,
                   SUM(pc.quantity_required * oi.quantity) AS total_required,
                   inv.quantity_available
            FROM order_items oi
            JOIN product_components pc ON oi.product_id = pc.product_id
            JOIN inventory inv ON pc.inventory_id = inv.id
            WHERE oi.order_id = ?
            GROUP BY inv.id
            HAVING total_required > inv.quantity_available
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                shortages.add(new ComponentShortage(
                        rs.getInt("inv_id"),
                        rs.getString("item_name"),
                        rs.getString("variety_color"),
                        rs.getDouble("total_required"),
                        rs.getDouble("quantity_available")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return shortages;
    }

    public boolean deductInventoryForOrder(int orderId) {
        String sql = """
            UPDATE inventory SET quantity_available = quantity_available - (
                SELECT SUM(pc.quantity_required * oi.quantity)
                FROM order_items oi
                JOIN product_components pc ON oi.product_id = pc.product_id
                WHERE oi.order_id = ? AND pc.inventory_id = inventory.id
            )
            WHERE id IN (
                SELECT pc.inventory_id
                FROM order_items oi
                JOIN product_components pc ON oi.product_id = pc.product_id
                WHERE oi.order_id = ?
            )
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            pstmt.setInt(2, orderId);
            pstmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // ==================== SUPPLY ORDERS ====================

    public int createSupplyOrder(List<InventoryItem> deficientItems) {
        String insertOrder = """
            INSERT INTO supply_orders (status, created_at)
            VALUES ('Создана', datetime('now'))
            """;
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement pstmt = conn.prepareStatement(insertOrder, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.executeUpdate();
                ResultSet keys = pstmt.getGeneratedKeys();
                if (keys.next()) {
                    int supplyOrderId = keys.getInt(1);

                    String insertItem = """
                        INSERT INTO supply_order_items (supply_order_id, inventory_id, quantity_ordered)
                        VALUES (?, ?, ?)
                        """;
                    try (PreparedStatement pstmtItem = conn.prepareStatement(insertItem)) {
                        for (InventoryItem item : deficientItems) {
                            double orderQty = item.minLevel - item.available + 50;
                            pstmtItem.setInt(1, supplyOrderId);
                            pstmtItem.setInt(2, item.id);
                            pstmtItem.setDouble(3, orderQty);
                            pstmtItem.executeUpdate();
                        }
                    }
                    conn.commit();
                    return supplyOrderId;
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                ex.printStackTrace();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return -1;
    }

    public boolean confirmSupplyOrder(int supplyOrderId) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                String updateItems = """
                    UPDATE inventory SET quantity_available = quantity_available + soi.quantity_ordered
                    FROM supply_order_items soi
                    WHERE soi.supply_order_id = ? AND soi.inventory_id = inventory.id
                    """;
                try (PreparedStatement pstmt = conn.prepareStatement(updateItems)) {
                    pstmt.setInt(1, supplyOrderId);
                    pstmt.executeUpdate();
                }

                String updateOrder = """
                    UPDATE supply_orders
                    SET status = 'Подтверждена', confirmed_at = datetime('now')
                    WHERE id = ?
                    """;
                try (PreparedStatement pstmt = conn.prepareStatement(updateOrder)) {
                    pstmt.setInt(1, supplyOrderId);
                    pstmt.executeUpdate();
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

    public List<SupplyOrder> getPendingSupplyOrders() {
        List<SupplyOrder> orders = new ArrayList<>();
        String sql = "SELECT id, status, created_at, confirmed_at FROM supply_orders WHERE status = 'Создана'";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                orders.add(new SupplyOrder(
                        rs.getInt("id"),
                        rs.getString("status"),
                        rs.getString("created_at"),
                        rs.getString("confirmed_at")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    public void replenishInventory() {
        String sql = "UPDATE inventory SET quantity_available = quantity_available + 100 WHERE quantity_available < min_stock_level";
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ==================== ROLE MANAGEMENT ====================

    public boolean assignRole(Long telegramId, String roleCode) {
        String sql = """
            INSERT OR IGNORE INTO user_roles (user_id, role_id)
            SELECT u.id, r.id FROM users u, roles r
            WHERE u.telegram_id = ? AND r.code = ?
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            pstmt.setString(2, roleCode);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean removeRole(Long telegramId, String roleCode) {
        String sql = """
            DELETE FROM user_roles WHERE user_id = (
                SELECT id FROM users WHERE telegram_id = ?
            ) AND role_id = (
                SELECT id FROM roles WHERE code = ?
            )
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            pstmt.setString(2, roleCode);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public List<String> getUserRoles(Long telegramId) {
        List<String> roles = new ArrayList<>();
        String sql = """
            SELECT r.code FROM roles r
            JOIN user_roles ur ON r.id = ur.role_id
            JOIN users u ON u.id = ur.user_id
            WHERE u.telegram_id = ?
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                roles.add(rs.getString("code"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return roles;
    }

    public User getUserByTelegramId(Long telegramId) {
        String sql = "SELECT id, telegram_id, full_name FROM users WHERE telegram_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new User(rs.getInt("id"), rs.getLong("telegram_id"), rs.getString("full_name"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== REVIEWS ====================

    public void ensureReviewsTable() {
        String sql = """
            CREATE TABLE IF NOT EXISTS reviews (
              id         INTEGER PRIMARY KEY AUTOINCREMENT,
              order_id   INTEGER NOT NULL REFERENCES orders(id),
              user_id    INTEGER NOT NULL REFERENCES users(id),
              text       TEXT NOT NULL DEFAULT '',
              rating     INTEGER NOT NULL DEFAULT 5,
              created_at TEXT NOT NULL DEFAULT (datetime('now'))
            )
            """;
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public boolean createReview(int orderId, int userId, String text, int rating) {
        String sql = "INSERT INTO reviews (order_id, user_id, text, rating) VALUES (?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            pstmt.setInt(2, userId);
            pstmt.setString(3, text);
            pstmt.setInt(4, rating);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean hasReview(int orderId) {
        String sql = "SELECT 1 FROM reviews WHERE order_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            return pstmt.executeQuery().next();
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // ==================== ADMIN: CATALOG ====================

    public int addProduct(String name, String composition, double price) {
        String sql = "INSERT INTO products (name, composition, price, is_active, status) VALUES (?, ?, ?, 1, 'available')";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, name);
            pstmt.setString(2, composition);
            pstmt.setDouble(3, price);
            pstmt.executeUpdate();
            ResultSet keys = pstmt.getGeneratedKeys();
            if (keys.next()) return keys.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        return -1;
    }

    public boolean deleteProduct(int productId) {
        String sql = "UPDATE products SET is_active = 0, status = 'unavailable' WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, productId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // ==================== ADMIN: STATISTICS ====================

    public OrderStats getOrderStats() {
        int total = 0, completed = 0, cancelled = 0, active = 0;
        double revenue = 0;
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM orders");
            if (rs.next()) total = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COUNT(*) FROM orders WHERE status = '" + OrderStatus.COMPLETED.getDisplayName() + "'");
            if (rs.next()) completed = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COUNT(*) FROM orders WHERE status = '" + OrderStatus.CANCELLED.getDisplayName() + "'");
            if (rs.next()) cancelled = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COUNT(*) FROM orders WHERE status NOT IN ('"
                    + OrderStatus.COMPLETED.getDisplayName() + "','"
                    + OrderStatus.CANCELLED.getDisplayName() + "','"
                    + OrderStatus.CANNOT_FULFILL.getDisplayName() + "')");
            if (rs.next()) active = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COALESCE(SUM(total_amount),0) FROM orders WHERE status = '"
                    + OrderStatus.COMPLETED.getDisplayName() + "'");
            if (rs.next()) revenue = rs.getDouble(1);
        } catch (SQLException e) { e.printStackTrace(); }
        return new OrderStats(total, completed, cancelled, active, revenue);
    }

    // ==================== ADMIN: USERS LIST ====================

    public List<UserInfo> getAllUsers() {
        List<UserInfo> users = new ArrayList<>();
        String sql = """
            SELECT u.id, u.telegram_id, u.full_name,
                   COALESCE(GROUP_CONCAT(r.name, ', '), 'нет ролей') as roles
            FROM users u
            LEFT JOIN user_roles ur ON u.id = ur.user_id
            LEFT JOIN roles r ON ur.role_id = r.id
            GROUP BY u.id
            ORDER BY u.id
            """;
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                users.add(new UserInfo(rs.getInt("id"), rs.getLong("telegram_id"),
                    rs.getString("full_name"), rs.getString("roles")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return users;
    }

    // ==================== ADMIN: ORDERS ====================

    public List<Order> getNewOrders() {
        return getOrdersByStatus(OrderStatus.CREATED.getDisplayName());
    }

    public List<Order> getAllActiveOrders() {
        List<Order> orders = new ArrayList<>();
        String sql = """
            SELECT id, user_id, florist_id, status, delivery_type,
                   address, scheduled_at, total_amount, created_at
            FROM orders WHERE status NOT IN (?, ?, ?)
            ORDER BY id DESC
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, OrderStatus.COMPLETED.getDisplayName());
            pstmt.setString(2, OrderStatus.CANCELLED.getDisplayName());
            pstmt.setString(3, OrderStatus.CANNOT_FULFILL.getDisplayName());
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                Integer floristId = rs.getObject("florist_id") != null ? rs.getInt("florist_id") : null;
                orders.add(new Order(
                        rs.getInt("id"), rs.getInt("user_id"), floristId,
                        rs.getString("status"), rs.getString("delivery_type"),
                        rs.getString("address"),
                        rs.getString("scheduled_at"), rs.getDouble("total_amount"),
                        rs.getString("created_at")
                ));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    // ==================== DISCOUNTS ====================

    public static double calculateDiscount(double subtotal) {
        if (subtotal >= 50000) return 0.15;
        if (subtotal >= 30000) return 0.10;
        if (subtotal >= 15000) return 0.07;
        if (subtotal >= 10000) return 0.05;
        if (subtotal >= 5000) return 0.03;
        return 0.0;
    }

    public static String getDiscountInfo() {
        return """
            💰 *Система скидок:*
            от 5 000 ₽ — скидка 3%
            от 10 000 ₽ — скидка 5%
            от 15 000 ₽ — скидка 7%
            от 30 000 ₽ — скидка 10%
            от 50 000 ₽ — скидка 15%""";
    }
}
