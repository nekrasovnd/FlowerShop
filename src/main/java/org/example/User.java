package org.example;

public class User {
    private final int id;
    private final Long telegramId;
    private final String username;

    public User(int id, Long telegramId, String username) {
        this.id = id;
        this.telegramId = telegramId;
        this.username = username;
    }

    public int getId() { return id; }
    public Long getTelegramId() { return telegramId; }
    public String getUsername() { return username; }
}