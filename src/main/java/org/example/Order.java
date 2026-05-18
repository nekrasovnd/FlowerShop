package org.example;

public class Order {
    private final int id;
    private final int userId;
    private final Integer floristId;
    private String status;
    private final String deliveryType;
    private final String address;
    private final String scheduledAt;
    private final double totalAmount;
    private final String createdAt;

    public Order(int id, int userId, Integer floristId, String status,
                 String deliveryType, String address, String scheduledAt,
                 double totalAmount, String createdAt) {
        this.id = id;
        this.userId = userId;
        this.floristId = floristId;
        this.status = status;
        this.deliveryType = deliveryType;
        this.address = address;
        this.scheduledAt = scheduledAt;
        this.totalAmount = totalAmount;
        this.createdAt = createdAt;
    }

    public int getId() { return id; }
    public int getUserId() { return userId; }
    public Integer getFloristId() { return floristId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDeliveryType() { return deliveryType; }
    public String getAddress() { return address; }
    public String getScheduledAt() { return scheduledAt; }
    public double getTotalAmount() { return totalAmount; }
    public String getCreatedAt() { return createdAt; }
}
