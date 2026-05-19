package org.example;

import java.util.List;

public class AdminHandler {

    private final DatabaseService db;
    private final MessageSender sender;

    public AdminHandler(DatabaseService db, MessageSender sender) {
        this.db = db;
        this.sender = sender;
    }

    public void handleAdminMenu(Long chatId) {
        sender.send(UIBuilder.buildAdminMenu(chatId));
    }

    public void handleAllInventory(Long chatId) {
        List<InventoryItem> items = db.getAllInventory();
        sender.send(UIBuilder.buildAllInventory(chatId, items));
    }

    public void handleWarehouseDeficiency(Long chatId) {
        List<InventoryItem> deficient = db.getDeficientInventory();
        if (deficient.isEmpty()) {
            sender.sendText(chatId, "✅ На складе всё в порядке. Дефицита нет.");
        } else {
            sender.send(UIBuilder.buildWarehouseDeficiencyMenu(chatId, deficient));
        }
    }

    public void handleCreateSupply(Long chatId) {
        List<InventoryItem> deficient = db.getDeficientInventory();
        if (deficient.isEmpty()) {
            sender.sendText(chatId, "✅ Дефицита нет — закупка не требуется.");
            return;
        }

        int supplyOrderId = db.createSupplyOrder(deficient);
        if (supplyOrderId > 0) {
            sender.sendText(chatId, "📝 Закупка №" + supplyOrderId
                    + " сформирована!\nИспользуйте панель администратора для подтверждения поступления.");
        } else {
            sender.sendText(chatId, "❌ Ошибка при создании закупки.");
        }
    }

    public void handlePendingSupplies(Long chatId) {
        List<SupplyOrder> orders = db.getPendingSupplyOrders();
        sender.send(UIBuilder.buildPendingSupplyOrders(chatId, orders));
    }

    public void handleConfirmSupply(Long chatId, int supplyOrderId) {
        if (db.confirmSupplyOrder(supplyOrderId)) {
            sender.sendText(chatId, "✅ Поступление закупки №" + supplyOrderId
                    + " подтверждено! Остатки на складе обновлены.");

            List<InventoryItem> updated = db.getAllInventory();
            sender.send(UIBuilder.buildAllInventory(chatId, updated));
        } else {
            sender.sendText(chatId, "❌ Ошибка при подтверждении закупки.");
        }
    }

    // ==================== ORDER MANAGEMENT ====================

    public void handleOrdersList(Long chatId) {
        List<Order> orders = db.getAllActiveOrders();
        sender.send(UIBuilder.buildAdminOrdersList(chatId, orders));
    }

    public void handleViewOrder(Long chatId, int orderId) {
        Order order = db.getOrderById(orderId);
        if (order == null) {
            sender.sendText(chatId, "❌ Заказ не найден.");
            return;
        }
        List<OrderItemDetail> items = db.getOrderItems(orderId);
        sender.send(UIBuilder.buildAdminOrderDetail(chatId, order, items));
    }

    public void handleCompleteOrder(Long chatId, int orderId) {
        db.updateOrderStatus(orderId, OrderStatus.COMPLETED.getDisplayName());
        sender.sendText(chatId, "✅ Заказ №" + orderId + " выдан клиенту.\nСтатус: *"
                + OrderStatus.COMPLETED.getDisplayName() + "*");

        Order order = db.getOrderById(orderId);
        if (order != null) {
            Long clientTelegramId = db.getUserTelegramId(order.getUserId());
            if (clientTelegramId != null) {
                sender.sendText(clientTelegramId, "🎉 Заказ №" + orderId + " выдан! Спасибо за покупку!");
            }
        }
    }

    public void handleCancelOrder(Long chatId, int orderId) {
        db.updateOrderStatus(orderId, OrderStatus.CANCELLED.getDisplayName());
        sender.sendText(chatId, "❌ Заказ №" + orderId + " отменён администратором.");

        Order order = db.getOrderById(orderId);
        if (order != null) {
            Long clientTelegramId = db.getUserTelegramId(order.getUserId());
            if (clientTelegramId != null) {
                sender.sendText(clientTelegramId,
                        "⚠️ Заказ №" + orderId + " отменён администратором. Обратитесь в поддержку.");
            }
        }
    }

    // ==================== CATALOG MANAGEMENT ====================

    public void handleCatalogMenu(Long chatId) {
        List<Product> products = db.getActiveProducts();
        sender.send(UIBuilder.buildAdminCatalogMenu(chatId, products));
    }

    public void handleAddProductStart(Long chatId, UserSession session) {
        session.setState(UserState.ADMIN_ADD_PRODUCT_NAME);
        sender.sendText(chatId, "📝 Введите название нового товара:");
    }

    public void handleAddProductName(Long chatId, UserSession session, String text) {
        session.setPendingProductName(text);
        session.setState(UserState.ADMIN_ADD_PRODUCT_DESC);
        sender.sendText(chatId, "📝 Введите описание/состав товара:");
    }

    public void handleAddProductDesc(Long chatId, UserSession session, String text) {
        session.setPendingProductDesc(text);
        session.setState(UserState.ADMIN_ADD_PRODUCT_PRICE);
        sender.sendText(chatId, "💰 Введите цену товара (число):");
    }

    public void handleAddProductPrice(Long chatId, UserSession session, String text) {
        double price;
        try {
            price = Double.parseDouble(text.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            sender.sendText(chatId, "❌ Некорректная цена. Введите число:");
            return;
        }

        int productId = db.addProduct(session.getPendingProductName(),
                session.getPendingProductDesc(), price);

        if (productId > 0) {
            sender.sendText(chatId, "✅ Товар «" + session.getPendingProductName()
                    + "» добавлен (ID: " + productId + ", цена: " + String.format("%.0f", price) + " ₽).");
        } else {
            sender.sendText(chatId, "❌ Ошибка при добавлении товара.");
        }

        session.setState(UserState.DEFAULT);
        session.setPendingProductName(null);
        session.setPendingProductDesc(null);
    }

    public void handleDeleteProduct(Long chatId, int productId) {
        Product p = db.getProductById(productId);
        if (p == null) {
            sender.sendText(chatId, "❌ Товар не найден.");
            return;
        }
        if (db.deleteProduct(productId)) {
            sender.sendText(chatId, "🗑 Товар «" + p.name + "» удалён из каталога.");
        } else {
            sender.sendText(chatId, "❌ Ошибка при удалении товара.");
        }
    }

    // ==================== STATISTICS ====================

    public void handleStats(Long chatId) {
        OrderStats stats = db.getOrderStats();
        sender.send(UIBuilder.buildStatsMessage(chatId, stats));
    }

    // ==================== ROLE MANAGEMENT ====================

    public void handleRolesMenu(Long chatId) {
        sender.send(UIBuilder.buildRolesMenu(chatId));
    }

    public void handleAssignRoleStart(Long chatId, UserSession session, String roleCode) {
        session.setPendingRole(roleCode);
        session.setState(UserState.ADMIN_AWAITING_ROLE_TELEGRAM_ID);
        String roleName = roleCode.equals("florist") ? "Флорист" : "Администратор";
        sender.sendText(chatId, "👤 Введите Telegram ID пользователя для назначения роли *" + roleName + "*:\n\n"
                + "_(Пользователь должен предварительно написать боту /start)_");
    }

    public void handleAssignRoleId(Long chatId, UserSession session, String text) {
        long targetId;
        try {
            targetId = Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            sender.sendText(chatId, "❌ Некорректный Telegram ID. Введите числовой ID:");
            return;
        }

        String roleCode = session.getPendingRole();
        String roleName = roleCode.equals("florist") ? "Флорист" : "Администратор";

        User targetUser = db.getUserByTelegramId(targetId);
        if (targetUser == null) {
            sender.sendText(chatId, "❌ Пользователь с ID " + targetId
                    + " не найден. Он должен сначала написать боту /start.");
            session.setState(UserState.DEFAULT);
            session.setPendingRole(null);
            return;
        }

        if (db.assignRole(targetId, roleCode)) {
            sender.sendText(chatId, "✅ Роль *" + roleName + "* назначена пользователю "
                    + targetUser.getUsername() + " (ID: " + targetId + ").");
        } else {
            sender.sendText(chatId, "⚠️ Роль уже назначена или произошла ошибка.");
        }

        session.setState(UserState.DEFAULT);
        session.setPendingRole(null);
    }

    public void handleRemoveRoleStart(Long chatId, UserSession session, String roleCode) {
        session.setPendingRole(roleCode);
        session.setState(UserState.ADMIN_AWAITING_REMOVE_ROLE_TELEGRAM_ID);
        String roleName = roleCode.equals("florist") ? "Флорист" : "Администратор";
        sender.sendText(chatId, "👤 Введите Telegram ID пользователя для снятия роли *" + roleName + "*:");
    }

    public void handleRemoveRoleId(Long chatId, UserSession session, String text) {
        long targetId;
        try {
            targetId = Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            sender.sendText(chatId, "❌ Некорректный Telegram ID. Введите числовой ID:");
            return;
        }

        String roleCode = session.getPendingRole();
        String roleName = roleCode.equals("florist") ? "Флорист" : "Администратор";

        if (db.removeRole(targetId, roleCode)) {
            sender.sendText(chatId, "✅ Роль *" + roleName + "* снята с пользователя (ID: " + targetId + ").");
        } else {
            sender.sendText(chatId, "⚠️ У пользователя нет этой роли или произошла ошибка.");
        }

        session.setState(UserState.DEFAULT);
        session.setPendingRole(null);
    }

    public void handleViewUserRoles(Long chatId, UserSession session) {
        session.setState(UserState.ADMIN_AWAITING_ROLE_TELEGRAM_ID);
        session.setPendingRole("_view_");
        sender.sendText(chatId, "👤 Введите Telegram ID пользователя для просмотра ролей:");
    }

    public void handleViewUserRolesId(Long chatId, UserSession session, String text) {
        long targetId;
        try {
            targetId = Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            sender.sendText(chatId, "❌ Некорректный Telegram ID. Введите числовой ID:");
            return;
        }

        User targetUser = db.getUserByTelegramId(targetId);
        if (targetUser == null) {
            sender.sendText(chatId, "❌ Пользователь с ID " + targetId + " не найден.");
        } else {
            List<String> roles = db.getUserRoles(targetId);
            StringBuilder sb = new StringBuilder("👤 *Пользователь:* " + targetUser.getUsername()
                    + " (ID: " + targetId + ")\n\n*Роли:*\n");
            if (roles.isEmpty()) {
                sb.append("Нет назначенных ролей.");
            } else {
                for (String r : roles) {
                    String display = switch (r) {
                        case "customer" -> "Клиент";
                        case "florist" -> "Флорист";
                        case "admin" -> "Администратор";
                        default -> r;
                    };
                    sb.append("• ").append(display).append("\n");
                }
            }
            sender.sendText(chatId, sb.toString());
        }

        session.setState(UserState.DEFAULT);
        session.setPendingRole(null);
    }
}
