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
}
