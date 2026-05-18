package org.example;

import java.util.HashMap;
import java.util.Map;

enum UserState {
    DEFAULT,
    VIEWING_CATALOG,
    AWAITING_DELIVERY_TYPE,
    AWAITING_ADDRESS,
    AWAITING_TIME,
    CONFIRMING_ORDER
}

class UserSession {
    private final Long chatId;
    private UserState state = UserState.DEFAULT;
    private final Map<Integer, Integer> cart = new HashMap<>();
    private String deliveryType;
    private String address;
    private String scheduledTime;
    private User user;                    // ссылка на пользователя из БД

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
        return new HashMap<>(cart); // defensive copy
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
    public final double price;

    public Product(int id, String name, double price) {
        this.id = id;
        this.name = name;
        this.price = price;
    }
}

class InventoryItem {
    public final int id;
    public final String name;
    public final double available;
    public final double minLevel;

    public InventoryItem(int id, String name, double available, double minLevel) {
        this.id = id;
        this.name = name;
        this.available = available;
        this.minLevel = minLevel;
    }
}