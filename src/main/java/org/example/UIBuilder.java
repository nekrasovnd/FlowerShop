package org.example;

import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class UIBuilder {

    private static final DateTimeFormatter DB_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    static String formatDate(String dbDate) {
        if (dbDate == null || dbDate.isEmpty()) return "";
        try {
            LocalDateTime dt = LocalDateTime.parse(dbDate, DB_FORMAT);
            return dt.format(DISPLAY_FORMAT);
        } catch (Exception e) {
            return dbDate;
        }
    }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("_", "\\_").replace("*", "\\*").replace("`", "\\`").replace("[", "\\[");
    }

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

    public static SendMessage buildProductCard(Long chatId, Product p) {
        StringBuilder sb = new StringBuilder();
        sb.append("🌸 *").append(esc(p.name)).append("*\n");
        if (p.composition != null && !p.composition.isEmpty()) {
            sb.append("📝 Состав: ").append(esc(p.composition)).append("\n");
        }
        sb.append("💰 ").append(String.format("%.0f", p.price)).append(" ₽");

        SendMessage msg = createMsg(chatId, sb.toString());

        InlineKeyboardButton btn = new InlineKeyboardButton("🛒 Добавить");
        btn.setCallbackData("add_" + p.id);

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(List.of(List.of(btn)));
        msg.setReplyMarkup(markup);

        return msg;
    }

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
                sb.append("🔸 ").append(esc(p.name)).append("\n")
                        .append("   ").append(entry.getValue()).append(" шт. × ")
                        .append(String.format("%.0f", p.price)).append(" ₽ = ")
                        .append(String.format("%.0f", rowTotal)).append(" ₽\n\n");
            }
        }
        sb.append("━━━━━━━━━━━━━━\n");

        double discount = DatabaseService.calculateDiscount(total);
        if (discount > 0) {
            double discountAmount = total * discount;
            double finalTotal = total - discountAmount;
            sb.append("🧾 Подытог: ").append(String.format("%.0f", total)).append(" ₽\n");
            sb.append("🎉 Скидка ").append(String.format("%.0f", discount * 100)).append("%: -")
                    .append(String.format("%.0f", discountAmount)).append(" ₽\n");
            sb.append("💰 *ИТОГО: ").append(String.format("%.2f", finalTotal)).append(" ₽*");
        } else {
            sb.append("🧾 *ИТОГО: ").append(String.format("%.2f", total)).append(" ₽*");
        }

        sb.append("\n\n").append(DatabaseService.getDiscountInfo());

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

    public static SendMessage buildConfirmMenu(Long chatId, UserSession session, double subtotal) {
        StringBuilder sb = new StringBuilder("📋 *Подтверждение заказа*\n\n");
        sb.append("📦 Способ: ").append(session.getDeliveryType()).append("\n");
        if (session.getAddress() != null && !session.getAddress().isEmpty()) {
            sb.append("📍 Адрес: ").append(session.getAddress()).append("\n");
        }
        sb.append("🕐 Время: ").append(session.getScheduledTime()).append("\n\n");

        double discount = DatabaseService.calculateDiscount(subtotal);
        if (discount > 0) {
            double discountAmount = subtotal * discount;
            double finalTotal = subtotal - discountAmount;
            sb.append("🧾 Подытог: ").append(String.format("%.0f", subtotal)).append(" ₽\n");
            sb.append("🎉 Скидка ").append(String.format("%.0f", discount * 100)).append("%: -")
                    .append(String.format("%.0f", discountAmount)).append(" ₽\n");
            sb.append("💰 *Итого к оплате: ").append(String.format("%.2f", finalTotal)).append(" ₽*");
        } else {
            sb.append("💰 *Итого к оплате: ").append(String.format("%.2f", subtotal)).append(" ₽*");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("✅ Подтвердить заказ", "confirm_yes")));
        rows.add(List.of(button("❌ Отменить", "cancel_order")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildOrderCreatedMessage(Long chatId, int orderId, Order order) {
        String text = String.format("""
                🎉 *Заказ успешно оформлен!*
                
                📌 Номер заказа: *%d*
                📦 Способ: %s
                📍 Адрес: %s
                🕐 Время: %s
                💰 Сумма: *%.2f ₽*
                📋 Статус: %s
                
                Используйте /orders для просмотра заказов.
                """,
                orderId,
                order.getDeliveryType(),
                order.getAddress() != null ? order.getAddress() : "",
                formatDate(order.getScheduledAt()),
                order.getTotalAmount(),
                order.getStatus());

        return createMsg(chatId, text);
    }

    // ==================== КЛИЕНТ: ЗАКАЗЫ ====================

    public static SendMessage buildClientOrdersList(Long chatId, List<Order> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "📋 *У вас нет заказов.*\n\nПерейдите в /catalog для оформления.");
        }

        StringBuilder sb = new StringBuilder("📋 *ВАШИ ЗАКАЗЫ:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        for (Order order : orders) {
            sb.append("📌 Заказ №").append(order.getId())
                    .append(" | ").append(esc(order.getStatus()))
                    .append(" | ").append(String.format("%.2f", order.getTotalAmount())).append(" ₽\n");

            rows.add(List.of(button("📋 Заказ №" + order.getId(), "view_order_" + order.getId())));
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildClientOrderDetail(Long chatId, Order order, List<OrderItemDetail> items,
                                                      boolean hasPhoto) {
        StringBuilder sb = new StringBuilder();
        sb.append("📌 *Заказ №").append(order.getId()).append("*\n\n");
        sb.append("📋 Статус: *").append(esc(order.getStatus())).append("*\n");
        sb.append("📦 Способ: ").append(esc(order.getDeliveryType())).append("\n");
        sb.append("🕐 Время: ").append(esc(formatDate(order.getScheduledAt()))).append("\n\n");

        if (!items.isEmpty()) {
            sb.append("🛍 *Состав заказа:*\n");
            for (OrderItemDetail item : items) {
                sb.append("  🔸 ").append(esc(item.productName))
                        .append(" × ").append(item.quantity)
                        .append(" = ").append(String.format("%.0f", item.price * item.quantity)).append(" ₽\n");
            }
            sb.append("\n");
        }

        sb.append("💰 *Итого: ").append(String.format("%.2f", order.getTotalAmount())).append(" ₽*");

        if (hasPhoto) {
            sb.append("\n\n📸 К заказу прикреплено фото букета от флориста.");
        }

        SendMessage msg = createMsg(chatId, sb.toString());

        String status = order.getStatus();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        if (OrderStatus.AWAITING_CLIENT.getDisplayName().equals(status)) {
            if (hasPhoto) {
                rows.add(List.of(button("📸 Посмотреть фото", "photo_order_" + order.getId())));
            }
            rows.add(List.of(
                    button("✅ Подтвердить", "client_confirm_" + order.getId()),
                    button("❌ Отменить", "client_cancel_" + order.getId())
            ));
        }
        if (OrderStatus.CONFIRMED.getDisplayName().equals(status)
                || OrderStatus.COMPLETED.getDisplayName().equals(status)) {
            rows.add(List.of(button("📝 Оставить отзыв", "review_order_" + order.getId())));
        }
        if (!rows.isEmpty()) {
            msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        }

        return msg;
    }

    // ==================== ФЛОРИСТ ====================

    public static SendMessage buildFloristMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "💐 *Панель флориста*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("📋 Новые заказы", "florist_new_orders")));
        rows.add(List.of(button("🔨 Мои заказы в работе", "florist_my_orders")));
        rows.add(List.of(button("📦 Остатки на складе", "florist_inventory")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildFloristNewOrders(Long chatId, List<Order> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "📋 *Новых заказов нет.*");
        }

        StringBuilder sb = new StringBuilder("📋 *НОВЫЕ ЗАКАЗЫ:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        for (Order order : orders) {
            sb.append("📌 Заказ №").append(order.getId())
                    .append(" | ").append(String.format("%.2f", order.getTotalAmount())).append(" ₽")
                    .append(" | ").append(esc(order.getDeliveryType())).append("\n");

            rows.add(List.of(button("📦 Заказ №" + order.getId(), "florist_view_" + order.getId())));
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildFloristOrderDetail(Long chatId, Order order, List<OrderItemDetail> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("📦 *Заказ №").append(order.getId()).append("*\n\n");
        sb.append("📋 Статус: *").append(esc(order.getStatus())).append("*\n");
        sb.append("📦 Способ: ").append(esc(order.getDeliveryType())).append("\n");
        sb.append("🕐 Время: ").append(esc(formatDate(order.getScheduledAt()))).append("\n\n");

        sb.append("🛍 *Состав заказа:*\n");
        for (OrderItemDetail item : items) {
            sb.append("  🔸 ").append(esc(item.productName))
                    .append(" × ").append(item.quantity).append("\n");
        }
        sb.append("\n💰 *Итого: ").append(String.format("%.2f", order.getTotalAmount())).append(" ₽*");

        SendMessage msg = createMsg(chatId, sb.toString());

        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        String status = order.getStatus();

        if (OrderStatus.CREATED.getDisplayName().equals(status)) {
            rows.add(List.of(button("✅ Принять в работу", "florist_accept_" + order.getId())));
            rows.add(List.of(button("❌ Невозможно выполнить", "florist_reject_" + order.getId())));
        } else if (OrderStatus.IN_PROGRESS.getDisplayName().equals(status)) {
            rows.add(List.of(button("✅ Собран — прикрепить фото", "florist_assembled_" + order.getId())));
        }

        if (!rows.isEmpty()) {
            msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        }
        return msg;
    }

    public static SendMessage buildFloristShortageMessage(Long chatId, int orderId,
                                                          List<ComponentShortage> shortages) {
        StringBuilder sb = new StringBuilder("⚠️ *Недостаточно материалов для заказа №")
                .append(orderId).append(":*\n\n");
        for (ComponentShortage s : shortages) {
            sb.append("🔸 ").append(esc(s.itemName));
            if (s.varietyColor != null) sb.append(" (").append(esc(s.varietyColor)).append(")");
            sb.append("\n   Нужно: ").append(String.format("%.0f", s.required))
                    .append(" | Есть: ").append(String.format("%.0f", s.available)).append("\n\n");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("❌ Невозможно выполнить", "florist_reject_" + orderId)));
        rows.add(List.of(button("⬅️ Назад", "florist_new_orders")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildFloristMyOrders(Long chatId, List<Order> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "📋 *У вас нет заказов в работе.*");
        }

        StringBuilder sb = new StringBuilder("🔨 *МОИ ЗАКАЗЫ В РАБОТЕ:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        for (Order order : orders) {
            sb.append("📌 Заказ №").append(order.getId())
                    .append(" | ").append(esc(order.getStatus())).append("\n");

            rows.add(List.of(button("📦 Заказ №" + order.getId(), "florist_view_" + order.getId())));
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== АДМИНКА ====================

    public static SendMessage buildAdminMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "⚙️ *Панель администратора*");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("📋 Управление заказами", "admin_orders")));
        rows.add(List.of(button("🌺 Управление каталогом", "admin_catalog")));
        rows.add(List.of(button("📦 Текущие остатки", "admin_inventory")));
        rows.add(List.of(button("⚠️ Дефицит на складе", "admin_warehouse")));
        rows.add(List.of(button("📝 Ожидающие закупки", "admin_pending_supplies")));
        rows.add(List.of(button("👥 Управление ролями", "admin_roles")));
        rows.add(List.of(button("📊 Статистика", "admin_stats")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildRolesMenu(Long chatId) {
        SendMessage msg = createMsg(chatId, "👥 *Управление ролями*\n\nВыберите действие:");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("➕ Назначить флориста", "admin_assign_florist")));
        rows.add(List.of(button("➕ Назначить админа", "admin_assign_admin")));
        rows.add(List.of(button("➖ Снять роль флориста", "admin_remove_florist")));
        rows.add(List.of(button("➖ Снять роль админа", "admin_remove_admin")));
        rows.add(List.of(button("🔍 Посмотреть роли пользователя", "admin_view_roles")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildAllInventory(Long chatId, List<InventoryItem> items) {
        StringBuilder sb = new StringBuilder("📦 *ТЕКУЩИЕ ОСТАТКИ НА СКЛАДЕ:*\n\n");
        for (InventoryItem item : items) {
            String statusIcon = item.available < item.minLevel ? "🔴" : "🟢";
            sb.append(statusIcon).append(" ").append(esc(item.name));
            if (item.varietyColor != null) sb.append(" (").append(esc(item.varietyColor)).append(")");
            sb.append("\n   ").append(String.format("%.0f", item.available));
            if (item.unit != null) sb.append(" ").append(esc(item.unit));
            sb.append(" (мин: ").append(String.format("%.0f", item.minLevel)).append(")\n");
        }

        return createMsg(chatId, sb.toString());
    }

    public static SendMessage buildWarehouseDeficiencyMenu(Long chatId, List<InventoryItem> items) {
        StringBuilder sb = new StringBuilder("⚠️ *Недостаток на складе:*\n\n");
        for (InventoryItem item : items) {
            sb.append("🔸 ").append(esc(item.name));
            if (item.varietyColor != null) sb.append(" (").append(esc(item.varietyColor)).append(")");
            sb.append("\n   Остаток: ").append(String.format("%.0f", item.available))
                    .append(" / Мин: ").append(String.format("%.0f", item.minLevel)).append("\n\n");
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(button("📝 Сформировать закупку", "admin_create_supply")));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildPendingSupplyOrders(Long chatId, List<SupplyOrder> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "📝 *Нет ожидающих закупок.*");
        }

        StringBuilder sb = new StringBuilder("📝 *ОЖИДАЮЩИЕ ЗАКУПКИ:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        for (SupplyOrder order : orders) {
            sb.append("📌 Закупка №").append(order.id)
                    .append(" | ").append(esc(order.status))
                    .append(" | ").append(esc(formatDate(order.createdAt))).append("\n");

            rows.add(List.of(button("✅ Подтвердить поступление №" + order.id,
                    "admin_confirm_supply_" + order.id)));
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== ADMIN: ORDERS ====================

    public static SendMessage buildAdminOrdersList(Long chatId, List<Order> orders) {
        if (orders.isEmpty()) {
            return createMsg(chatId, "📋 *Нет активных заказов.*");
        }

        StringBuilder sb = new StringBuilder("📋 *АКТИВНЫЕ ЗАКАЗЫ:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        for (Order order : orders) {
            sb.append("📌 Заказ №").append(order.getId())
                    .append(" | ").append(esc(order.getStatus()))
                    .append(" | ").append(String.format("%.2f", order.getTotalAmount())).append(" ₽\n");

            rows.add(List.of(button("📋 Заказ №" + order.getId(), "admin_view_order_" + order.getId())));
        }

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    public static SendMessage buildAdminOrderDetail(Long chatId, Order order, List<OrderItemDetail> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("📌 *Заказ №").append(order.getId()).append("*\n\n");
        sb.append("📋 Статус: *").append(esc(order.getStatus())).append("*\n");
        sb.append("📦 Способ: ").append(esc(order.getDeliveryType())).append("\n");
        sb.append("🕐 Время: ").append(esc(formatDate(order.getScheduledAt()))).append("\n\n");

        if (!items.isEmpty()) {
            sb.append("🛍 *Состав заказа:*\n");
            for (OrderItemDetail item : items) {
                sb.append("  🔸 ").append(esc(item.productName))
                        .append(" × ").append(item.quantity)
                        .append(" = ").append(String.format("%.0f", item.price * item.quantity)).append(" ₽\n");
            }
            sb.append("\n");
        }

        sb.append("💰 *Итого: ").append(String.format("%.2f", order.getTotalAmount())).append(" ₽*");

        SendMessage msg = createMsg(chatId, sb.toString());

        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        String status = order.getStatus();

        if (OrderStatus.CONFIRMED.getDisplayName().equals(status)) {
            rows.add(List.of(button("✅ Выдан", "admin_complete_order_" + order.getId())));
        }
        if (!OrderStatus.COMPLETED.getDisplayName().equals(status)
                && !OrderStatus.CANCELLED.getDisplayName().equals(status)) {
            rows.add(List.of(button("❌ Отменить", "admin_cancel_order_" + order.getId())));
        }
        rows.add(List.of(button("⬅️ Назад к заказам", "admin_orders")));

        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== ADMIN: CATALOG ====================

    public static SendMessage buildAdminCatalogMenu(Long chatId, List<Product> products) {
        StringBuilder sb = new StringBuilder("🌺 *УПРАВЛЕНИЕ КАТАЛОГОМ:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        if (products.isEmpty()) {
            sb.append("Каталог пуст.\n");
        } else {
            for (Product p : products) {
                sb.append("🔸 ").append(esc(p.name))
                        .append(" — ").append(String.format("%.0f", p.price)).append(" ₽\n");
                rows.add(List.of(button("🗑 Удалить «" + p.name + "»", "admin_delete_product_" + p.id)));
            }
            sb.append("\n");
        }
        rows.add(List.of(button("➕ Добавить товар", "admin_add_product")));
        rows.add(List.of(button("⬅️ Назад", "admin_menu")));

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== ADMIN: STATISTICS ====================

    public static SendMessage buildStatsMessage(Long chatId, OrderStats stats) {
        String text = String.format("""
                📊 *СТАТИСТИКА ЗАКАЗОВ:*
                
                📦 Всего заказов: *%d*
                ✅ Выполнено: *%d*
                ❌ Отменено: *%d*
                🔄 Активных: *%d*
                
                💰 Выручка (выполненные): *%.2f ₽*
                """,
                stats.totalOrders, stats.completedOrders,
                stats.cancelledOrders, stats.activeOrders,
                stats.totalRevenue);

        return createMsg(chatId, text);
    }

    // ==================== ADMIN: USERS LIST FOR ROLES ====================

    public static SendMessage buildUserListForRole(Long chatId, List<UserInfo> users, String action, String roleCode) {
        if (users.isEmpty()) {
            return createMsg(chatId, "👥 *Нет зарегистрированных пользователей.*");
        }

        StringBuilder sb = new StringBuilder("👥 *Выберите пользователя:*\n\n");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        for (UserInfo u : users) {
            String label = u.fullName + " (" + u.roles + ")";
            sb.append("• ").append(esc(u.fullName)).append(" — ID: ").append(u.telegramId)
                    .append(" (").append(esc(u.roles)).append(")\n");
            String callbackData = action + "_user_" + u.telegramId + "_" + roleCode;
            rows.add(List.of(button(label, callbackData)));
        }

        rows.add(List.of(button("⬅️ Назад", "admin_roles")));

        SendMessage msg = createMsg(chatId, sb.toString());
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }

    // ==================== CLIENT: REVIEW ====================

    public static SendMessage buildReviewRatingMenu(Long chatId, int orderId) {
        SendMessage msg = createMsg(chatId, "⭐ Выберите оценку для заказа №" + orderId + ":");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(
                button("1⭐", "review_rating_1"),
                button("2⭐", "review_rating_2"),
                button("3⭐", "review_rating_3"),
                button("4⭐", "review_rating_4"),
                button("5⭐", "review_rating_5")
        ));
        msg.setReplyMarkup(new InlineKeyboardMarkup(rows));
        return msg;
    }
}
