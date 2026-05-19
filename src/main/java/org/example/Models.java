package org.example;

import java.util.HashMap;
import java.util.Map;

enum UserState {
    DEFAULT,
    VIEWING_CATALOG,
    AWAITING_DELIVERY_TYPE,
    AWAITING_ADDRESS,
    AWAITING_TIME,
    CONFIRMING_ORDER,
    FLORIST_AWAITING_PHOTO,
    ADMIN_AWAITING_ROLE_TELEGRAM_ID,
    ADMIN_AWAITING_REMOVE_ROLE_TELEGRAM_ID,
    AWAITING_REVIEW_TEXT,
    AWAITING_REVIEW_RATING,
    ADMIN_ADD_PRODUCT_NAME,
    ADMIN_ADD_PRODUCT_DESC,
    ADMIN_ADD_PRODUCT_PRICE
}

class UserSession {
    private final Long chatId;
    private UserState state = UserState.DEFAULT;
    private final Map<Integer, Integer> cart = new HashMap<>();
    private String deliveryType;
    private String address;
    private String scheduledTime;
    private User user;
    private Integer currentOrderId;
    private String pendingRole;
    private int pendingReviewOrderId;
    private String pendingReviewText;
    private String pendingProductName;
    private String pendingProductDesc;

    public UserSession(Long chatId) {
        this.chatId = chatId;
    }

    public Long getChatId() { return chatId; }
    public UserState getState() { return state; }
    public void setState(UserState state) { this.state = state; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Integer getCurrentOrderId() { return currentOrderId; }
    public void setCurrentOrderId(Integer orderId) { this.currentOrderId = orderId; }

    public String getPendingRole() { return pendingRole; }
    public void setPendingRole(String role) { this.pendingRole = role; }

    public int getPendingReviewOrderId() { return pendingReviewOrderId; }
    public void setPendingReviewOrderId(int id) { this.pendingReviewOrderId = id; }

    public String getPendingReviewText() { return pendingReviewText; }
    public void setPendingReviewText(String text) { this.pendingReviewText = text; }

    public String getPendingProductName() { return pendingProductName; }
    public void setPendingProductName(String name) { this.pendingProductName = name; }

    public String getPendingProductDesc() { return pendingProductDesc; }
    public void setPendingProductDesc(String desc) { this.pendingProductDesc = desc; }

    public void addToCart(int productId) {
        cart.put(productId, cart.getOrDefault(productId, 0) + 1);
    }

    public Map<Integer, Integer> getCart() {
        return new HashMap<>(cart);
    }

    public void clearCart() {
        cart.clear();
    }

    public void setDeliveryType(String type) { this.deliveryType = type; }
    public String getDeliveryType() { return deliveryType; }

    public void setAddress(String address) { this.address = address; }
    public String getAddress() { return address; }

    public void setScheduledTime(String time) { this.scheduledTime = time; }
    public String getScheduledTime() { return scheduledTime; }
}

class Product {
    public final int id;
    public final String name;
    public final String composition;
    public final double price;

    public Product(int id, String name, double price) {
        this(id, name, null, price);
    }

    public Product(int id, String name, String composition, double price) {
        this.id = id;
        this.name = name;
        this.composition = composition;
        this.price = price;
    }
}

class InventoryItem {
    public final int id;
    public final String name;
    public final String varietyColor;
    public final String unit;
    public final double available;
    public final double minLevel;

    public InventoryItem(int id, String name, double available, double minLevel) {
        this(id, name, null, null, available, minLevel);
    }

    public InventoryItem(int id, String name, String varietyColor, String unit,
                         double available, double minLevel) {
        this.id = id;
        this.name = name;
        this.varietyColor = varietyColor;
        this.unit = unit;
        this.available = available;
        this.minLevel = minLevel;
    }
}

class ComponentShortage {
    public final int inventoryId;
    public final String itemName;
    public final String varietyColor;
    public final double required;
    public final double available;

    public ComponentShortage(int inventoryId, String itemName, String varietyColor,
                             double required, double available) {
        this.inventoryId = inventoryId;
        this.itemName = itemName;
        this.varietyColor = varietyColor;
        this.required = required;
        this.available = available;
    }
}

class SupplyOrder {
    public final int id;
    public final String status;
    public final String createdAt;
    public final String confirmedAt;

    public SupplyOrder(int id, String status, String createdAt, String confirmedAt) {
        this.id = id;
        this.status = status;
        this.createdAt = createdAt;
        this.confirmedAt = confirmedAt;
    }
}

class OrderItemDetail {
    public final String productName;
    public final int quantity;
    public final double price;

    public OrderItemDetail(String productName, int quantity, double price) {
        this.productName = productName;
        this.quantity = quantity;
        this.price = price;
    }
}

class ReviewInfo {
    public final int id;
    public final int orderId;
    public final String text;
    public final int rating;
    public final String createdAt;

    public ReviewInfo(int id, int orderId, String text, int rating, String createdAt) {
        this.id = id;
        this.orderId = orderId;
        this.text = text;
        this.rating = rating;
        this.createdAt = createdAt;
    }
}

class UserInfo {
    public final int id;
    public final long telegramId;
    public final String fullName;
    public final String roles;

    public UserInfo(int id, long telegramId, String fullName, String roles) {
        this.id = id;
        this.telegramId = telegramId;
        this.fullName = fullName;
        this.roles = roles;
    }
}

class OrderStats {
    public final int totalOrders;
    public final int completedOrders;
    public final int cancelledOrders;
    public final int activeOrders;
    public final double totalRevenue;

    public OrderStats(int totalOrders, int completedOrders, int cancelledOrders,
                      int activeOrders, double totalRevenue) {
        this.totalOrders = totalOrders;
        this.completedOrders = completedOrders;
        this.cancelledOrders = cancelledOrders;
        this.activeOrders = activeOrders;
        this.totalRevenue = totalRevenue;
    }
}
