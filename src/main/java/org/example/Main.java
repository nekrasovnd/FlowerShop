package org.example;

import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

public class Main {

    public static void main(String[] args) {

        DefaultBotOptions botOptions = new DefaultBotOptions();

        // ==================== НАСТРОЙКИ ПРОКСИ ====================
        boolean useProxy = true;   // ← Поставь false, если не нужен прокси

        if (useProxy) {
            botOptions.setProxyHost("168.0.215.111");
            botOptions.setProxyPort(9649);
            botOptions.setProxyType(DefaultBotOptions.ProxyType.HTTP);

            // Если у прокси есть логин/пароль
            System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
            java.net.Authenticator.setDefault(new java.net.Authenticator() {
                @Override
                protected java.net.PasswordAuthentication getPasswordAuthentication() {
                    return new java.net.PasswordAuthentication("cUmjdJ", "cRt27g".toCharArray());
                }
            });
        }
        // =========================================================

        try {
            TelegramBotsApi botsApi = new TelegramBotsApi(DefaultBotSession.class);
            botsApi.registerBot(new FlowerShopBot(botOptions));

            System.out.println("✅ Бот успешно запущен! (Прокси: " + (useProxy ? "включён" : "выключен") + ")");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}