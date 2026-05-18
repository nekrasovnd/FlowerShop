package org.example;

import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;

public interface MessageSender {
    void send(SendMessage msg);
    void sendText(Long chatId, String text);
    void sendPhoto(SendPhoto photo);
}
