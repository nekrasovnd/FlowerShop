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

    // ==================== CLIENT MENUS ====================

    public static SendMessage buildWelcome(Long chatId, boolean isAdmin, boolean isFlorist) {
        StringBuilder sb = new StringBuilder();
        sb.append("*Добро пожаловать в цветочный магазин!*\n\n");
        sb.append("/catalog — Каталог букетов\n");
        sb.append("/cart — Корзина\n");
        sb.append("/orders — Мои заказы\n");
        sb.append("/discounts — Скидки\n");
        if (isFlorist || isAdmin) sb.append("/florist — Панель флориста\n");
        if (isAdmin) sb.append("/admin — Панель администратора\n");
        return createMsg(chatId, sb.toString());
    }

    public static SendMessage buildCartMenu(Long chatId, UserSession session, DatabaseService db) {
        if (session.getCart().isEmpty()) {
            return createMsg(chatId, "*Ваша корзина пуста*\n\nПерейдите в /catalog");
        }

        StringBuilder sb = new StringBuilder("*ВАША КОРЗИНА:*\n\n");
        double total = 0.0;

        for (Map.Entry<Integer, Integer> entry : session.getCart().entrySet()) {
            Product p = db.getProductById(entry.getKey());
            if (p != null) {
                double rowTotal = p.price * entry.getValue();
                total += rowTotal;
                sb.append("- ").append(p.name).append("\n")
                        .append("  ").append(entry.getValue()).append(" шт. x ")
                        .append(String.format("%.0f", p.price)).append(" р. = ")
                        .append(String.format("%.0f", rowTotal)).append(" р.\n\n");
            }
        }

        double discountPct = db.getDiscountPercent(total);
        double finalAmount = total * (1 - discountPct / 100.0);

        sb.append("----------------\n");
        sb.append("*Сумма: ").append(String.format("%.0f", total)).append(" р.*\n");
        if (discountPct > 0) {
            sb.append("*Скидка: ").append(String.format("%.0f", discountPct)).append("%*\n");
            sb.append("*Итого к оплате: ").append(String.format("%.0f", finalAmount)).append(" р.*");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("Оформить заказ", "checkout")));
        rows.add(List.of(button("Очистить корзину", "clear_cart")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildDeliveryMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "*Выберите способ получения:*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("Доставка курьером", "deliv_courier"), button("Самовывоз", "deliv_pickup")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildConfirmMenu(Long chatId, UserSession session, double total, double discountPct, double finalAmount) {
        StringBuilder sb = new StringBuilder("*Подтверждение заказа*\n\n");
        sb.append("Способ: ").append(session.getDeliveryType()).append("\n");
        if (session.getAddress() != null && !session.getAddress().isEmpty()) {
            sb.append("Адрес: ").append(session.getAddress()).append("\n");
        }
        sb.append("Время: ").append(session.getScheduledTime()).append("\n\n");
        sb.append("Сумма: ").append(String.format("%.0f", total)).append(" р.\n");
        if (discountPct > 0) {
            sb.append("Скидка: ").append(String.format("%.0f", discountPct)).append("%\n");
            sb.append("*Итого: ").append(String.format("%.0f", finalAmount)).append(" р.*");
        } else {
            sb.append("*Итого: ").append(String.format("%.0f", total)).append(" р.*");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("Подтвердить заказ", "confirm_yes")));
        rows.add(List.of(button("Отменить", "cancel_order")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildDiscountInfo(Long chatId, List<DiscountTier> tiers) {
        StringBuilder sb = new StringBuilder("*Программа скидок:*\n\n");
        for (DiscountTier t : tiers) {
            sb.append("- от ").append(String.format("%.0f", t.minAmount))
              .append(" р. — скидка ").append(String.format("%.0f", t.percent)).append("%\n");
        }
        sb.append("\nСкидка применяется автоматически при оформлении заказа.");
        return createMsg(chatId, sb.toString());
    }

    public static SendMessage buildOrdersList(Long chatId, List<OrderInfo> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "*У вас пока нет заказов.*\n\nПерейдите в /catalog чтобы выбрать букет.");
        }
        StringBuilder sb = new StringBuilder("*Ваши заказы:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (OrderInfo o : orders) {
            sb.append("Заказ #").append(o.id)
              .append(" — ").append(o.status)
              .append(" — ").append(String.format("%.0f", o.finalAmount)).append(" р.\n");
            rows.add(List.of(button("Заказ #" + o.id + " (" + o.status + ")", "order_detail_" + o.id)));
        }
        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildOrderDetail(Long chatId, OrderInfo order, List<OrderItemInfo> items, boolean canConfirm, boolean canReview) {
        StringBuilder sb = new StringBuilder("*Заказ #").append(order.id).append("*\n\n");
        sb.append("Статус: ").append(order.status).append("\n");
        sb.append("Способ: ").append(order.deliveryType).append("\n");
        if (order.address != null && !order.address.isEmpty()) {
            sb.append("Адрес: ").append(order.address).append("\n");
        }
        sb.append("Время: ").append(order.scheduledAt).append("\n\n");
        sb.append("*Состав:*\n");
        for (OrderItemInfo item : items) {
            sb.append("- ").append(item.productName).append(" x").append(item.quantity)
              .append(" = ").append(String.format("%.0f", item.unitPrice * item.quantity)).append(" р.\n");
        }
        sb.append("\nСумма: ").append(String.format("%.0f", order.totalAmount)).append(" р.\n");
        if (order.discountPercent > 0) {
            sb.append("Скидка: ").append(String.format("%.0f", order.discountPercent)).append("%\n");
            sb.append("*Итого: ").append(String.format("%.0f", order.finalAmount)).append(" р.*");
        }

        SendMessage msg = createMsg(chatId, sb.toString());

        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        if (canConfirm) {
            rows.add(List.of(
                button("Подтвердить получение", "client_confirm_" + order.id),
                button("Отменить заказ", "client_cancel_" + order.id)
            ));
        } else if ("Создан".equals(order.status) || "Подтверждён".equals(order.status)) {
            rows.add(List.of(button("Отменить заказ", "client_cancel_" + order.id)));
        }
        if (canReview) {
            rows.add(List.of(button("Оставить отзыв", "leave_review_" + order.id)));
        }
        if (!rows.isEmpty()) {
            msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        }

        return msg;
    }

    // ==================== FLORIST MENUS ====================

    public static SendMessage buildFloristMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "*Панель флориста*\n\nВыберите действие:");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("Новые заказы (Подтверждён)", "florist_new_orders")));
        rows.add(List.of(button("Мои заказы в работе", "florist_my_orders")));
        rows.add(List.of(button("Остатки на складе", "florist_inventory")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildFloristOrdersList(Long chatId, List<OrderInfo> orders, String title) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "*" + title + "*\n\nЗаказов нет.");
        }
        StringBuilder sb = new StringBuilder("*").append(title).append(":*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (OrderInfo o : orders) {
            sb.append("Заказ #").append(o.id)
              .append(" — ").append(o.deliveryType)
              .append(" — ").append(o.scheduledAt).append("\n");
            rows.add(List.of(button("Заказ #" + o.id, "florist_order_" + o.id)));
        }
        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildFloristOrderDetail(Long chatId, OrderInfo order, List<OrderItemInfo> items) {
        StringBuilder sb = new StringBuilder("*Заказ #").append(order.id).append("*\n\n");
        sb.append("Статус: ").append(order.status).append("\n");
        sb.append("Доставка: ").append(order.deliveryType).append("\n");
        if (order.address != null && !order.address.isEmpty())
            sb.append("Адрес: ").append(order.address).append("\n");
        sb.append("Время: ").append(order.scheduledAt).append("\n\n");
        sb.append("*Состав букета:*\n");
        for (OrderItemInfo item : items) {
            sb.append("- ").append(item.productName).append(" x").append(item.quantity).append("\n");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        if ("Подтверждён".equals(order.status)) {
            rows.add(List.of(button("Взять в работу", "florist_take_" + order.id)));
        } else if ("В работе".equals(order.status)) {
            rows.add(List.of(button("Отметить как собранный (прикрепить фото)", "florist_done_" + order.id)));
            rows.add(List.of(button("Невозможно выполнить", "florist_impossible_" + order.id)));
        }

        if (!rows.isEmpty()) msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== ADMIN MENUS ====================

    public static SendMessage buildAdminMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "*Панель администратора*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("Склад", "admin_warehouse")));
        rows.add(List.of(button("Заказы (Создан)", "admin_orders_created")));
        rows.add(List.of(button("Управление каталогом", "admin_catalog")));
        rows.add(List.of(button("Управление ролями", "admin_roles")));
        rows.add(List.of(button("Статистика", "admin_stats")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildAdminOrdersList(Long chatId, List<OrderInfo> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "*Новых заказов нет.*");
        }
        StringBuilder sb = new StringBuilder("*Заказы на подтверждение:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (OrderInfo o : orders) {
            sb.append("Заказ #").append(o.id)
              .append(" — ").append(o.deliveryType)
              .append(" — ").append(String.format("%.0f", o.finalAmount)).append(" р.\n");
            rows.add(List.of(
                button("Подтвердить #" + o.id, "admin_confirm_" + o.id),
                button("Отменить #" + o.id, "admin_cancel_" + o.id)
            ));
        }
        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildWarehouseMenu(Long chatId, List<InventoryItem> allItems, List<InventoryItem> deficient) {
        StringBuilder sb = new StringBuilder("*Склад:*\n\n");
        for (InventoryItem item : allItems) {
            String marker = item.available < item.minLevel ? "! " : "  ";
            sb.append(marker).append(item.name).append(": ")
              .append(String.format("%.0f", item.available)).append(" ")
              .append(item.unit).append(" (мин: ").append(String.format("%.0f", item.minLevel)).append(")\n");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        if (!deficient.isEmpty()) {
            rows.add(List.of(button("Сформировать закупку (" + deficient.size() + " позиций)", "admin_create_supply")));
        }
        if (!rows.isEmpty()) msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildRolesMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "*Управление ролями*\n\nВведите Telegram ID пользователя и выберите действие:");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("Назначить роль", "admin_assign_role")));
        rows.add(List.of(button("Снять роль", "admin_remove_role")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildRoleSelectMenu(Long chatId, String action) {
        SendMessage msg = createMsg(chatId, "*Выберите роль:*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(
            button("Флорист", action + "_florist"),
            button("Администратор", action + "_admin")
        ));
        rows.add(List.of(button("Клиент", action + "_client")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== REVIEW MENUS ====================

    public static SendMessage buildReviewPrompt(Long chatId, int orderId) {
        SendMessage msg = createMsg(chatId, "*Оставить отзыв по заказу #" + orderId + "*\n\nНапишите текст отзыва:");
        return msg;
    }

    public static SendMessage buildRatingMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "*Оцените заказ от 1 до 5:*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(
            button("1", "rating_1"),
            button("2", "rating_2"),
            button("3", "rating_3"),
            button("4", "rating_4"),
            button("5", "rating_5")
        ));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== ADMIN: CATALOG MANAGEMENT ====================

    public static SendMessage buildCatalogManageMenu(Long chatId, List<Product> products) {
        StringBuilder sb = new StringBuilder("*Управление каталогом*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (Product p : products) {
            sb.append(p.name).append(" — ").append(String.format("%.0f", p.price)).append(" р.\n");
            rows.add(List.of(button("Удалить: " + p.name, "admin_del_product_" + p.id)));
        }
        rows.add(List.of(button("Добавить новый товар", "admin_add_product")));
        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== ADMIN: STATISTICS ====================

    public static SendMessage buildStatsMenu(Long chatId, OrderStats stats) {
        StringBuilder sb = new StringBuilder("*Статистика заказов*\n\n");
        sb.append("Всего заказов: ").append(stats.totalOrders).append("\n");
        sb.append("Выполнено: ").append(stats.completedOrders).append("\n");
        sb.append("Отменено: ").append(stats.cancelledOrders).append("\n");
        sb.append("Активных: ").append(stats.activeOrders).append("\n\n");
        sb.append("*Выручка: ").append(String.format("%.0f", stats.totalRevenue)).append(" р.*");
        return createMsg(chatId, sb.toString());
    }

    // ==================== ADMIN: USERS LIST ====================

    public static SendMessage buildUsersListMenu(Long chatId, List<UserInfo> users, String action) {
        if (users.isEmpty()) {
            return createMsg(chatId, "*Пользователей нет.*");
        }
        StringBuilder sb = new StringBuilder("*Выберите пользователя:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (UserInfo u : users) {
            String label = u.fullName + " [" + u.roles + "]";
            sb.append(u.fullName).append(" (ID: ").append(u.telegramId).append(") — ").append(u.roles).append("\n");
            rows.add(List.of(button(label, action + "_user_" + u.telegramId)));
        }
        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== FLORIST: INVENTORY VIEW ====================

    public static SendMessage buildFloristInventory(Long chatId, List<InventoryItem> items) {
        StringBuilder sb = new StringBuilder("*Остатки на складе:*\n\n");
        for (InventoryItem item : items) {
            String marker = item.available < item.minLevel ? "⚠ " : "  ";
            sb.append(marker).append(item.name).append(": ")
              .append(String.format("%.0f", item.available)).append(" ")
              .append(item.unit).append("\n");
        }
        return createMsg(chatId, sb.toString());
    }
}
