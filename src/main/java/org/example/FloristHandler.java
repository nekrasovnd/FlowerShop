package org.example;

import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;

import java.io.File;
import java.util.List;

public class FloristHandler {

    private final DatabaseService db;
    private final MessageSender sender;

    public FloristHandler(DatabaseService db, MessageSender sender) {
        this.db = db;
        this.sender = sender;
    }

    public void handleFloristMenu(Long chatId) {
        sender.send(UIBuilder.buildFloristMenu(chatId));
    }

    public void handleInventory(Long chatId) {
        List<InventoryItem> items = db.getAllInventory();
        sender.send(UIBuilder.buildAllInventory(chatId, items));
    }

    public void handleNewOrders(Long chatId) {
        List<Order> orders = db.getOrdersByStatus(OrderStatus.CREATED.getDisplayName());
        sender.send(UIBuilder.buildFloristNewOrders(chatId, orders));
    }

    public void handleMyOrders(Long chatId, UserSession session) {
        if (session.getUser() == null) {
            sender.sendText(chatId, "Сначала введите /start");
            return;
        }
        List<Order> orders = db.getFloristActiveOrders(session.getUser().getId());
        sender.send(UIBuilder.buildFloristMyOrders(chatId, orders));
    }

    public void handleViewOrder(Long chatId, int orderId) {
        Order order = db.getOrderById(orderId);
        if (order == null) {
            sender.sendText(chatId, "❌ Заказ не найден.");
            return;
        }
        List<OrderItemDetail> items = db.getOrderItems(orderId);
        sender.send(UIBuilder.buildFloristOrderDetail(chatId, order, items));
    }

    public void handleAcceptOrder(Long chatId, UserSession session, int orderId) {
        List<ComponentShortage> shortages = db.checkOrderInventory(orderId);
        if (!shortages.isEmpty()) {
            sender.send(UIBuilder.buildFloristShortageMessage(chatId, orderId, shortages));
            return;
        }

        int floristUserId = (session.getUser() != null) ? session.getUser().getId() : 0;
        if (db.assignFlorist(orderId, floristUserId)) {
            sender.sendText(chatId, "✅ Заказ №" + orderId + " принят в работу!\nСтатус: *"
                    + OrderStatus.IN_PROGRESS.getDisplayName() + "*");
        } else {
            sender.sendText(chatId, "❌ Ошибка при принятии заказа.");
        }
    }

    public void handleRejectOrder(Long chatId, int orderId) {
        db.updateOrderStatus(orderId, OrderStatus.CANNOT_FULFILL.getDisplayName());
        sender.sendText(chatId, "❌ Заказ №" + orderId + " отмечен как «"
                + OrderStatus.CANNOT_FULFILL.getDisplayName() + "».");

        Order order = db.getOrderById(orderId);
        if (order != null) {
            Long clientTelegramId = db.getUserTelegramId(order.getUserId());
            if (clientTelegramId != null) {
                sender.sendText(clientTelegramId,
                        "⚠️ К сожалению, заказ №" + orderId
                                + " невозможно выполнить. Обратитесь в поддержку или оформите новый заказ.");
            }
        }
    }

    public void handleAssembled(Long chatId, UserSession session, int orderId) {
        db.deductInventoryForOrder(orderId);
        session.setCurrentOrderId(orderId);
        session.setState(UserState.FLORIST_AWAITING_PHOTO);
        sender.sendText(chatId, "📸 Букет собран! Отправьте фото букета:");
    }

    public void handlePhotoReceived(Long chatId, UserSession session, String fileId) {
        Integer orderId = session.getCurrentOrderId();
        if (orderId == null) {
            sender.sendText(chatId, "❌ Нет активного заказа для прикрепления фото.");
            return;
        }

        int uploadedBy = (session.getUser() != null) ? session.getUser().getId() : 0;

        db.saveOrderPhoto(orderId, uploadedBy, fileId);
        db.updateOrderStatus(orderId, OrderStatus.AWAITING_CLIENT.getDisplayName());

        session.setState(UserState.DEFAULT);
        session.setCurrentOrderId(null);

        sender.sendText(chatId, "✅ Фото сохранено!\nЗаказ №" + orderId + " ожидает подтверждения клиентом.");

        Order order = db.getOrderById(orderId);
        if (order != null) {
            Long clientTelegramId = db.getUserTelegramId(order.getUserId());
            if (clientTelegramId != null) {
                sender.sendText(clientTelegramId,
                        "📸 Ваш букет для заказа №" + orderId + " готов!\n"
                                + "Флорист прикрепил фото. Перейдите в /orders для просмотра и подтверждения.");
            }
        }
    }
}
