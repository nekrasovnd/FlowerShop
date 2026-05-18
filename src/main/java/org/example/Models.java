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
    // Admin states
    ADMIN_ASSIGN_ROLE_WAIT_ID,
    ADMIN_ASSIGN_ROLE_WAIT_ROLE,
    ADMIN_REMOVE_ROLE_WAIT_ID,
    // Florist states
    FLORIST_UPLOADING_PHOTO
}

class UserSession {
    private final Long chatId;
    private UserState state = UserState.DEFAULT;
    private final Map<Integer, Integer> cart = new HashMap<>();
    private String deliveryType;
    private String address;
    private String scheduledTime;
    private User user;
    private Long pendingRoleTargetId;
    private int pendingOrderId;

    public UserSession(Long chatId) {
        this.chatId = chatId;
    }

    public Long getChatId() { return chatId; }
    public UserState getState() { return state; }
    public void setState(UserState state) { this.state = state; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public void addToCart(int productId) {
        cart.put(productId, cart.getOrDefault(productId, 0) + 1);
    }

    public Map<Integer, Integer> getCart() {
        return new HashMap<>(cart);
    }

    public void clearCart() { cart.clear(); }

    public void setDeliveryType(String type) { this.deliveryType = type; }
    public String getDeliveryType() { return deliveryType; }

    public void setAddress(String address) { this.address = address; }
    public String getAddress() { return address; }

    public void setScheduledTime(String time) { this.scheduledTime = time; }
    public String getScheduledTime() { return scheduledTime; }

    public Long getPendingRoleTargetId() { return pendingRoleTargetId; }
    public void setPendingRoleTargetId(Long id) { this.pendingRoleTargetId = id; }

    public int getPendingOrderId() { return pendingOrderId; }
    public void setPendingOrderId(int id) { this.pendingOrderId = id; }
}

class Product {
    public final int id;
    public final String name;
    public final String description;
    public final double price;

    public Product(int id, String name, String description, double price) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
    }
}

class InventoryItem {
    public final int id;
    public final String name;
    public final double available;
    public final double minLevel;
    public final String unit;

    public InventoryItem(int id, String name, double available, double minLevel, String unit) {
        this.id = id;
        this.name = name;
        this.available = available;
        this.minLevel = minLevel;
        this.unit = unit;
    }
}

class DiscountTier {
    public final double minAmount;
    public final double percent;

    public DiscountTier(double minAmount, double percent) {
        this.minAmount = minAmount;
        this.percent = percent;
    }
}

class OrderInfo {
    public final int id;
    public final String status;
    public final String deliveryType;
    public final String address;
    public final String scheduledAt;
    public final double totalAmount;
    public final double discountPercent;
    public final double finalAmount;
    public final long clientTelegramId;
    public final String bouquetPhoto;
    public final int userId;

    public OrderInfo(int id, String status, String deliveryType, String address,
                     String scheduledAt, double totalAmount, double discountPercent,
                     double finalAmount, long clientTelegramId, String bouquetPhoto, int userId) {
        this.id = id;
        this.status = status;
        this.deliveryType = deliveryType;
        this.address = address;
        this.scheduledAt = scheduledAt;
        this.totalAmount = totalAmount;
        this.discountPercent = discountPercent;
        this.finalAmount = finalAmount;
        this.clientTelegramId = clientTelegramId;
        this.bouquetPhoto = bouquetPhoto;
        this.userId = userId;
    }
}

class OrderItemInfo {
    public final String productName;
    public final int quantity;
    public final double unitPrice;

    public OrderItemInfo(String productName, int quantity, double unitPrice) {
        this.productName = productName;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }
}
