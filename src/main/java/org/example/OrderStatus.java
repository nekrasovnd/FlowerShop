package org.example;

public enum OrderStatus {
    CREATED("Создан"),
    IN_PROGRESS("В работе"),
    CANNOT_FULFILL("Невозможно выполнить"),
    AWAITING_CLIENT("Ожидает подтверждения клиентом"),
    CONFIRMED("Подтверждён"),
    CANCELLED("Отменён"),
    COMPLETED("completed");

    private final String displayName;

    OrderStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static OrderStatus fromString(String s) {
        if (s == null) return null;
        for (OrderStatus os : values()) {
            if (os.displayName.equalsIgnoreCase(s)) return os;
        }
        return null;
    }
}
