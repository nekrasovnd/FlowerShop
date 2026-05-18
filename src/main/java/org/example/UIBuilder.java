package org.example;

import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class UIBuilder {

    private static SendMessage createMsg(Long chatId, String text) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);
        msg.setParseMode("Markdown");
        return msg;
    }

    private static InlineKeyboardButton button(String text, String callbackData) {
        InlineKeyboardButton btn = new InlineKeyboardButton(text);
        btn.setCallbackData(callbackData);
        return btn;
    }

    // ==================== КЛИЕНТСКИЕ МЕНЮ ====================

    public static SendMessage buildCartMenu(Long chatId, UserSession session, DatabaseService db) {
        if (session.getCart().isEmpty()) {
            return createMsg(chatId, "🛒 *Ваша корзина пуста*\n\nПерейдите в /catalog");
        }

        StringBuilder sb = new StringBuilder("🛒 *ВАША КОРЗИНА:*\n\n");
        double total = 0.0;

        for (Map.Entry<Integer, Integer> entry : session.getCart().entrySet()) {
            Product p = db.getProductById(entry.getKey());
            if (p != null) {
                double rowTotal = p.price * entry.getValue();
                total += rowTotal;
                sb.append("🔸 ").append(p.name).append("\n")
                        .append("   ").append(entry.getValue()).append(" шт. × ")
                        .append(p.price).append(" ₽ = ").append(rowTotal).append(" ₽\n\n");
            }
        }
        sb.append("━━━━━━━━━━━━━━\n");
        sb.append("🧾 *ИТОГО: ").append(String.format("%.2f", total)).append(" ₽*");

        SendMessage msg = createMsg(chatId, sb.toString());

        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("✅ Оформить заказ", "checkout")));
        rows.add(List.of(button("🗑 Очистить корзину", "clear_cart")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));

        return msg;
    }

    public static SendMessage buildDeliveryMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "🚚 *Выберите способ получения:*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(
                button("🚚 Доставка", "deliv_courier"),
                button("🏪 Самовывоз", "deliv_pickup")
        ));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildConfirmMenu(Long chatId, UserSession session) {
        String text = String.format("""
                📋 *Подтверждение заказа*
                
                Способ: %s
                Адрес: %s
                Время: %s
                """,
                session.getDeliveryType(),
                session.getAddress(),
                session.getScheduledTime());

        SendMessage msg = createMsg(chatId, text);
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("✅ Подтвердить заказ", "confirm_yes")));
        rows.add(List.of(button("❌ Отменить", "cancel_order")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== АДМИНКА ====================

    public static SendMessage buildAdminMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "⚙️ *Панель администратора*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("📦 Склад", "admin_warehouse")));
        rows.add(List.of(button("📊 Статистика", "admin_stats"))); // пока заглушка
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildWarehouseDeficiencyMenu(Long chatId, List<InventoryItem> items) {
        StringBuilder sb = new StringBuilder("⚠️ *Недостаток на складе:*\n\n");
        for (InventoryItem item : items) {
            sb.append("🔸 ").append(item.name)
                    .append("\n   Остаток: ").append(item.available)
                    .append(" / Мин: ").append(item.minLevel).append("\n\n");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("📝 Сформировать закупку", "admin_create_supply")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }
}