package org.example;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DatabaseService {
    private static final String DB_URL = "jdbc:sqlite:flower_shop.db";

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    // ==================== INIT ====================
    public void initSchema() {
        String[] ddl = {
            """
            CREATE TABLE IF NOT EXISTS roles (
              id   INTEGER PRIMARY KEY AUTOINCREMENT,
              code TEXT UNIQUE NOT NULL,
              name TEXT NOT NULL
            )
            """,
            "INSERT OR IGNORE INTO roles (code, name) VALUES ('client','Клиент'),('florist','Флорист'),('admin','Администратор')",
            """
            CREATE TABLE IF NOT EXISTS users (
              id          INTEGER PRIMARY KEY AUTOINCREMENT,
              telegram_id INTEGER UNIQUE NOT NULL,
              full_name   TEXT NOT NULL DEFAULT '',
              is_active   INTEGER NOT NULL DEFAULT 1,
              created_at  TEXT NOT NULL DEFAULT (datetime('now'))
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS user_roles (
              user_id INTEGER NOT NULL REFERENCES users(id),
              role_id INTEGER NOT NULL REFERENCES roles(id),
              PRIMARY KEY (user_id, role_id)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS inventory (
              id                 INTEGER PRIMARY KEY AUTOINCREMENT,
              item_name          TEXT NOT NULL,
              quantity_available REAL NOT NULL DEFAULT 0,
              min_stock_level    REAL NOT NULL DEFAULT 10,
              unit               TEXT NOT NULL DEFAULT 'шт'
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS products (
              id          INTEGER PRIMARY KEY AUTOINCREMENT,
              name        TEXT NOT NULL,
              description TEXT NOT NULL DEFAULT '',
              price       REAL NOT NULL,
              is_active   INTEGER NOT NULL DEFAULT 1,
              status      TEXT NOT NULL DEFAULT 'available'
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS product_components (
              id               INTEGER PRIMARY KEY AUTOINCREMENT,
              product_id       INTEGER NOT NULL REFERENCES products(id),
              inventory_id     INTEGER NOT NULL REFERENCES inventory(id),
              quantity_needed  REAL NOT NULL DEFAULT 1
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS discount_tiers (
              id               INTEGER PRIMARY KEY AUTOINCREMENT,
              min_amount       REAL NOT NULL,
              discount_percent REAL NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS orders (
              id               INTEGER PRIMARY KEY AUTOINCREMENT,
              user_id          INTEGER NOT NULL REFERENCES users(id),
              status           TEXT NOT NULL DEFAULT 'Создан',
              delivery_type    TEXT NOT NULL DEFAULT 'Самовывоз',
              address          TEXT NOT NULL DEFAULT '',
              scheduled_at     TEXT NOT NULL DEFAULT '',
              total_amount     REAL NOT NULL DEFAULT 0,
              discount_percent REAL NOT NULL DEFAULT 0,
              final_amount     REAL NOT NULL DEFAULT 0,
              florist_id       INTEGER,
              bouquet_photo    TEXT,
              created_at       TEXT NOT NULL DEFAULT (datetime('now'))
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS order_items (
              id         INTEGER PRIMARY KEY AUTOINCREMENT,
              order_id   INTEGER NOT NULL REFERENCES orders(id),
              product_id INTEGER NOT NULL REFERENCES products(id),
              quantity   INTEGER NOT NULL DEFAULT 1,
              unit_price REAL NOT NULL DEFAULT 0
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS reviews (
              id         INTEGER PRIMARY KEY AUTOINCREMENT,
              order_id   INTEGER NOT NULL REFERENCES orders(id),
              user_id    INTEGER NOT NULL REFERENCES users(id),
              text       TEXT NOT NULL DEFAULT '',
              rating     INTEGER NOT NULL DEFAULT 5,
              created_at TEXT NOT NULL DEFAULT (datetime('now'))
            )
            """
        };

        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            for (String sql : ddl) {
                stmt.execute(sql);
            }
            seedData(conn);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void seedData(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM discount_tiers")) {
            if (rs.next() && rs.getInt(1) == 0) {
                stmt.executeUpdate("INSERT INTO discount_tiers (min_amount, discount_percent) VALUES (1000,3),(3000,5),(5000,8),(10000,12)");
            }
        }

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM inventory")) {
            if (rs.next() && rs.getInt(1) == 0) {
                stmt.executeUpdate("""
                    INSERT INTO inventory (item_name, quantity_available, min_stock_level, unit) VALUES
                    ('Роза красная', 50, 10, 'шт'),('Роза белая', 40, 10, 'шт'),
                    ('Тюльпан', 60, 15, 'шт'),('Хризантема', 30, 10, 'шт'),
                    ('Гипсофила', 20, 5, 'шт'),('Упаковочная лента', 100, 20, 'шт')
                """);
            }
        }

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM products")) {
            if (rs.next() && rs.getInt(1) == 0) {
                stmt.executeUpdate("""
                    INSERT INTO products (name, description, price, is_active, status) VALUES
                    ('Букет "Классика"', '5 красных роз с гипсофилой', 800, 1, 'available'),
                    ('Букет "Нежность"', '7 белых роз с упаковкой', 1200, 1, 'available'),
                    ('Букет "Весна"', '10 тюльпанов в крафтовой упаковке', 1500, 1, 'available'),
                    ('Букет "Роскошь"', '15 красных роз премиум', 3500, 1, 'available'),
                    ('Композиция "Сад"', 'Хризантемы, розы, зелень', 2200, 1, 'available')
                """);
                stmt.executeUpdate("""
                    INSERT INTO product_components (product_id, inventory_id, quantity_needed) VALUES
                    (1,1,5),(1,5,2),(2,2,7),(2,6,1),(3,3,10),(3,6,1),
                    (4,1,15),(4,6,1),(5,4,5),(5,1,3),(5,5,3)
                """);
            }
        }
    }

    // ==================== USERS ====================
    public User getOrCreateUser(Long telegramId, String fullName) {
        String checkSql = "SELECT id, full_name FROM users WHERE telegram_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(checkSql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new User(rs.getInt("id"), telegramId, rs.getString("full_name"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        String insertSql = "INSERT INTO users (telegram_id, full_name) VALUES (?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setLong(1, telegramId);
            pstmt.setString(2, fullName != null ? fullName : "Пользователь " + telegramId);
            pstmt.executeUpdate();
            ResultSet keys = pstmt.getGeneratedKeys();
            if (keys.next()) {
                int newUserId = keys.getInt(1);
                assignRole(newUserId, "client");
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

    public boolean isAdmin(Long telegramId) { return hasRole(telegramId, "admin"); }
    public boolean isFlorist(Long telegramId) { return hasRole(telegramId, "florist"); }

    public void assignRole(int userId, String roleCode) {
        String sql = "INSERT OR IGNORE INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE code = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            pstmt.setString(2, roleCode);
            pstmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public boolean assignRoleByTelegramId(Long telegramId, String roleCode) {
        String sql = "INSERT OR IGNORE INTO user_roles (user_id, role_id) SELECT u.id, r.id FROM users u, roles r WHERE u.telegram_id = ? AND r.code = ?";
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

    public boolean removeRoleByTelegramId(Long telegramId, String roleCode) {
        String sql = """
            DELETE FROM user_roles WHERE
            user_id = (SELECT id FROM users WHERE telegram_id = ?)
            AND role_id = (SELECT id FROM roles WHERE code = ?)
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

    public String getUserRoles(Long telegramId) {
        String sql = """
            SELECT r.name FROM roles r
            JOIN user_roles ur ON r.id = ur.role_id
            JOIN users u ON ur.user_id = u.id
            WHERE u.telegram_id = ?
            """;
        List<String> roles = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) roles.add(rs.getString("name"));
        } catch (SQLException e) { e.printStackTrace(); }
        return roles.isEmpty() ? "нет ролей" : String.join(", ", roles);
    }

    public User getUserByTelegramId(Long telegramId) {
        String sql = "SELECT id, full_name FROM users WHERE telegram_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) return new User(rs.getInt("id"), telegramId, rs.getString("full_name"));
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== PRODUCTS ====================
    public List<Product> getActiveProducts() {
        List<Product> products = new ArrayList<>();
        String sql = "SELECT id, name, description, price FROM products WHERE is_active = 1 AND status = 'available'";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                products.add(new Product(rs.getInt("id"), rs.getString("name"), rs.getString("description"), rs.getDouble("price")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return products;
    }

    public Product getProductById(int id) {
        String sql = "SELECT id, name, description, price FROM products WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) return new Product(rs.getInt("id"), rs.getString("name"), rs.getString("description"), rs.getDouble("price"));
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    // ==================== DISCOUNT ====================
    public double getDiscountPercent(double totalAmount) {
        String sql = "SELECT discount_percent FROM discount_tiers WHERE min_amount <= ? ORDER BY min_amount DESC LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setDouble(1, totalAmount);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) return rs.getDouble("discount_percent");
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    public List<DiscountTier> getAllDiscountTiers() {
        List<DiscountTier> tiers = new ArrayList<>();
        String sql = "SELECT min_amount, discount_percent FROM discount_tiers ORDER BY min_amount";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) tiers.add(new DiscountTier(rs.getDouble("min_amount"), rs.getDouble("discount_percent")));
        } catch (SQLException e) { e.printStackTrace(); }
        return tiers;
    }

    // ==================== ORDERS ====================
    public int createOrder(UserSession session, int userId, double totalAmount) {
        double discountPct = getDiscountPercent(totalAmount);
        double finalAmount = totalAmount * (1 - discountPct / 100.0);

        String insertOrder = """
            INSERT INTO orders (user_id, status, delivery_type, address, scheduled_at, total_amount, discount_percent, final_amount)
            VALUES (?, 'Создан', ?, ?, ?, ?, ?, ?)
            """;

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement pstmt = conn.prepareStatement(insertOrder, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, userId);
                pstmt.setString(2, session.getDeliveryType() != null ? session.getDeliveryType() : "Самовывоз");
                pstmt.setString(3, session.getAddress() != null ? session.getAddress() : "");
                pstmt.setString(4, session.getScheduledTime() != null ? session.getScheduledTime() : "");
                pstmt.setDouble(5, totalAmount);
                pstmt.setDouble(6, discountPct);
                pstmt.setDouble(7, finalAmount);
                pstmt.executeUpdate();

                ResultSet keys = pstmt.getGeneratedKeys();
                if (keys.next()) {
                    int orderId = keys.getInt(1);
                    String insertItem = "INSERT INTO order_items (order_id, product_id, quantity, unit_price) VALUES (?, ?, ?, ?)";
                    try (PreparedStatement pstmtItems = conn.prepareStatement(insertItem)) {
                        for (var entry : session.getCart().entrySet()) {
                            Product p = getProductById(entry.getKey());
                            pstmtItems.setInt(1, orderId);
                            pstmtItems.setInt(2, entry.getKey());
                            pstmtItems.setInt(3, entry.getValue());
                            pstmtItems.setDouble(4, p != null ? p.price : 0);
                            pstmtItems.executeUpdate();
                        }
                    }
                    conn.commit();
                    return orderId;
                }
                conn.rollback();
            } catch (SQLException ex) {
                conn.rollback();
                ex.printStackTrace();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return -1;
    }

    public boolean updateOrderStatus(int orderId, String status) {
        String sql = "UPDATE orders SET status = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, status);
            pstmt.setInt(2, orderId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean takeOrderAsFlorist(int orderId, int floristUserId) {
        String sql = "UPDATE orders SET florist_id = ?, status = 'В работе' WHERE id = ? AND status = 'Подтверждён'";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, floristUserId);
            pstmt.setInt(2, orderId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean deductInventoryForOrder(int orderId) {
        String itemsSql = "SELECT product_id, quantity FROM order_items WHERE order_id = ?";
        String compSql = "SELECT inventory_id, quantity_needed FROM product_components WHERE product_id = ?";
        String updateSql = "UPDATE inventory SET quantity_available = quantity_available - ? WHERE id = ? AND quantity_available >= ?";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement pstmtItems = conn.prepareStatement(itemsSql)) {
                    pstmtItems.setInt(1, orderId);
                    ResultSet items = pstmtItems.executeQuery();
                    while (items.next()) {
                        int productId = items.getInt("product_id");
                        int orderQty = items.getInt("quantity");
                        try (PreparedStatement pstmtComp = conn.prepareStatement(compSql)) {
                            pstmtComp.setInt(1, productId);
                            ResultSet comps = pstmtComp.executeQuery();
                            while (comps.next()) {
                                int invId = comps.getInt("inventory_id");
                                double needed = comps.getDouble("quantity_needed") * orderQty;
                                try (PreparedStatement pstmtUpdate = conn.prepareStatement(updateSql)) {
                                    pstmtUpdate.setDouble(1, needed);
                                    pstmtUpdate.setInt(2, invId);
                                    pstmtUpdate.setDouble(3, needed);
                                    if (pstmtUpdate.executeUpdate() == 0) {
                                        conn.rollback();
                                        return false;
                                    }
                                }
                            }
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

    public boolean saveBouquetPhoto(int orderId, String fileId) {
        String sql = "UPDATE orders SET bouquet_photo = ?, status = 'Ожидает подтверждения клиентом' WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, fileId);
            pstmt.setInt(2, orderId);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public OrderInfo getOrderById(int orderId) {
        String sql = "SELECT o.*, u.telegram_id as client_tg FROM orders o JOIN users u ON o.user_id = u.id WHERE o.id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) return mapOrderInfo(rs);
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    public List<OrderInfo> getOrdersByUser(int userId) {
        List<OrderInfo> orders = new ArrayList<>();
        String sql = "SELECT o.*, u.telegram_id as client_tg FROM orders o JOIN users u ON o.user_id = u.id WHERE o.user_id = ? ORDER BY o.created_at DESC";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) orders.add(mapOrderInfo(rs));
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    public List<OrderInfo> getOrdersByStatus(String status) {
        List<OrderInfo> orders = new ArrayList<>();
        String sql = "SELECT o.*, u.telegram_id as client_tg FROM orders o JOIN users u ON o.user_id = u.id WHERE o.status = ? ORDER BY o.created_at ASC";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, status);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) orders.add(mapOrderInfo(rs));
        } catch (SQLException e) { e.printStackTrace(); }
        return orders;
    }

    private OrderInfo mapOrderInfo(ResultSet rs) throws SQLException {
        return new OrderInfo(
            rs.getInt("id"), rs.getString("status"),
            rs.getString("delivery_type"), rs.getString("address"),
            rs.getString("scheduled_at"), rs.getDouble("total_amount"),
            rs.getDouble("discount_percent"), rs.getDouble("final_amount"),
            rs.getLong("client_tg"), rs.getString("bouquet_photo"),
            rs.getInt("user_id")
        );
    }

    public List<OrderItemInfo> getOrderItems(int orderId) {
        List<OrderItemInfo> items = new ArrayList<>();
        String sql = "SELECT oi.quantity, oi.unit_price, p.name FROM order_items oi JOIN products p ON oi.product_id = p.id WHERE oi.order_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, orderId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) items.add(new OrderItemInfo(rs.getString("name"), rs.getInt("quantity"), rs.getDouble("unit_price")));
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    // ==================== INVENTORY ====================
    public List<InventoryItem> getAllInventory() {
        List<InventoryItem> items = new ArrayList<>();
        String sql = "SELECT id, item_name, quantity_available, min_stock_level, unit FROM inventory ORDER BY item_name";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                items.add(new InventoryItem(rs.getInt("id"), rs.getString("item_name"),
                    rs.getDouble("quantity_available"), rs.getDouble("min_stock_level"), rs.getString("unit")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    public List<InventoryItem> getDeficientInventory() {
        List<InventoryItem> items = new ArrayList<>();
        String sql = "SELECT id, item_name, quantity_available, min_stock_level, unit FROM inventory WHERE quantity_available < min_stock_level";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                items.add(new InventoryItem(rs.getInt("id"), rs.getString("item_name"),
                    rs.getDouble("quantity_available"), rs.getDouble("min_stock_level"), rs.getString("unit")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return items;
    }

    public void replenishInventory() {
        String sql = "UPDATE inventory SET quantity_available = min_stock_level * 3 WHERE quantity_available < min_stock_level";
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ==================== REVIEWS ====================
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

    public List<ReviewInfo> getReviewsByProduct(int productId) {
        List<ReviewInfo> reviews = new ArrayList<>();
        String sql = """
            SELECT r.id, r.order_id, r.text, r.rating, r.created_at
            FROM reviews r
            JOIN order_items oi ON r.order_id = oi.order_id
            WHERE oi.product_id = ?
            ORDER BY r.created_at DESC
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, productId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                reviews.add(new ReviewInfo(rs.getInt("id"), rs.getInt("order_id"),
                    rs.getString("text"), rs.getInt("rating"), rs.getString("created_at")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return reviews;
    }

    // ==================== ADMIN: CATALOG ====================
    public int addProduct(String name, String description, double price) {
        String sql = "INSERT INTO products (name, description, price, is_active, status) VALUES (?, ?, ?, 1, 'available')";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, name);
            pstmt.setString(2, description);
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

    public List<Product> getAllProducts() {
        List<Product> products = new ArrayList<>();
        String sql = "SELECT id, name, description, price FROM products WHERE is_active = 1";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                products.add(new Product(rs.getInt("id"), rs.getString("name"), rs.getString("description"), rs.getDouble("price")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return products;
    }

    // ==================== ADMIN: STATISTICS ====================
    public OrderStats getOrderStats() {
        int total = 0, completed = 0, cancelled = 0, active = 0;
        double revenue = 0;
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM orders");
            if (rs.next()) total = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COUNT(*) FROM orders WHERE status = 'Выдан'");
            if (rs.next()) completed = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COUNT(*) FROM orders WHERE status = 'Отменён'");
            if (rs.next()) cancelled = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COUNT(*) FROM orders WHERE status NOT IN ('Выдан','Отменён','Невозможно выполнить')");
            if (rs.next()) active = rs.getInt(1);

            rs = stmt.executeQuery("SELECT COALESCE(SUM(final_amount),0) FROM orders WHERE status = 'Выдан'");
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
}
