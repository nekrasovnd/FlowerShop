package org.example;

import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;

import java.util.List;

public class ClientHandler {

    private final DatabaseService db;
    private final MessageSender sender;

    public ClientHandler(DatabaseService db, MessageSender sender) {
        this.db = db;
        this.sender = sender;
    }

    public void handleStart(Long chatId, UserSession session) {
        User user = db.getOrCreateUser(chatId, null);
        session.setUser(user);
        session.setState(UserState.DEFAULT);
        session.clearCart();
        sender.sendText(chatId, "🌸 Добро пожаловать в цветочный магазин!\n\n"
                + "/catalog — Каталог\n"
                + "/cart — Корзина\n"
                + "/orders — Мои заказы");
    }

    public void handleCatalog(Long chatId, UserSession session) {
        session.setState(UserState.VIEWING_CATALOG);
        List<Product> products = db.getActiveProducts();
        if (products.isEmpty()) {
            sender.sendText(chatId, "🌸 Каталог пуст. Загляните позже!");
            return;
        }
        for (Product p : products) {
            sender.send(UIBuilder.buildProductCard(chatId, p));
        }
    }

    public void handleCart(Long chatId, UserSession session) {
        sender.send(UIBuilder.buildCartMenu(chatId, session, db));
    }

    public void handleOrders(Long chatId, UserSession session) {
        if (session.getUser() == null) {
            sender.sendText(chatId, "Сначала введите /start");
            return;
        }
        List<Order> orders = db.getOrdersByUser(session.getUser().getId());
        sender.send(UIBuilder.buildClientOrdersList(chatId, orders));
    }

    public void handleAddToCart(Long chatId, UserSession session, int productId) {
        Product p = db.getProductById(productId);
        if (p == null) {
            sender.sendText(chatId, "❌ Товар не найден.");
            return;
        }
        session.addToCart(productId);
        sender.sendText(chatId, "✅ «" + p.name + "» добавлен в корзину!");
    }

    public void handleClearCart(Long chatId, UserSession session) {
        session.clearCart();
        sender.sendText(chatId, "🗑 Корзина очищена.");
    }

    public void handleCheckout(Long chatId, UserSession session) {
        if (session.getCart().isEmpty()) {
            sender.sendText(chatId, "🛒 Корзина пуста!");
            return;
        }
        session.setState(UserState.AWAITING_DELIVERY_TYPE);
        sender.send(UIBuilder.buildDeliveryMenu(chatId));
    }

    public void handleDeliveryCourier(Long chatId, UserSession session) {
        session.setDeliveryType("Доставка");
        session.setState(UserState.AWAITING_ADDRESS);
        sender.sendText(chatId, "🚚 Введите адрес доставки:");
    }

    public void handleDeliveryPickup(Long chatId, UserSession session) {
        session.setDeliveryType("Самовывоз");
        session.setAddress("Самовывоз из магазина");
        session.setState(UserState.AWAITING_TIME);
        sender.sendText(chatId, "🏪 Введите удобное время самовывоза:");
    }

    public void handleAddressInput(Long chatId, UserSession session, String text) {
        session.setAddress(text);
        session.setState(UserState.AWAITING_TIME);
        sender.sendText(chatId, "📍 Адрес сохранён.\n\nВведите желаемое время доставки:");
    }

    public void handleTimeInput(Long chatId, UserSession session, String text) {
        session.setScheduledTime(text);
        session.setState(UserState.CONFIRMING_ORDER);
        double subtotal = calculateTotal(session);
        sender.send(UIBuilder.buildConfirmMenu(chatId, session, subtotal));
    }

    public void handleConfirmOrder(Long chatId, UserSession session) {
        double subtotal = calculateTotal(session);
        double discount = DatabaseService.calculateDiscount(subtotal);
        double total = subtotal - (subtotal * discount);
        int userId = (session.getUser() != null) ? session.getUser().getId() : 1;

        int orderId = db.createOrder(session, userId, total);
        if (orderId > 0) {
            Order order = db.getOrderById(orderId);
            if (order != null) {
                sender.send(UIBuilder.buildOrderCreatedMessage(chatId, orderId, order));
            } else {
                sender.sendText(chatId, "🎉 Заказ №" + orderId + " успешно оформлен!\nСумма: "
                        + String.format("%.2f", total) + " ₽\n\nИспользуйте /orders для просмотра.");
            }
            session.setState(UserState.DEFAULT);
            session.clearCart();
        } else {
            sender.sendText(chatId, "❌ Ошибка при создании заказа. Попробуйте позже.");
        }
    }

    public void handleViewOrder(Long chatId, int orderId) {
        Order order = db.getOrderById(orderId);
        if (order == null) {
            sender.sendText(chatId, "❌ Заказ не найден.");
            return;
        }
        List<OrderItemDetail> items = db.getOrderItems(orderId);
        String photoPath = db.getOrderPhotoPath(orderId);
        sender.send(UIBuilder.buildClientOrderDetail(chatId, order, items, photoPath != null));
    }

    public void handleViewOrderPhoto(Long chatId, int orderId) {
        String fileId = db.getOrderPhotoPath(orderId);
        if (fileId == null) {
            sender.sendText(chatId, "📸 Фото пока не загружено.");
            return;
        }
        SendPhoto sendPhoto = new SendPhoto();
        sendPhoto.setChatId(chatId.toString());
        sendPhoto.setPhoto(new InputFile(fileId));
        sendPhoto.setCaption("📸 Фото букета для заказа №" + orderId);
        sender.sendPhoto(sendPhoto);
    }

    public void handleClientConfirmOrder(Long chatId, int orderId) {
        Order order = db.getOrderById(orderId);
        if (order == null) {
            sender.sendText(chatId, "❌ Заказ не найден.");
            return;
        }
        db.updateOrderStatus(orderId, OrderStatus.CONFIRMED.getDisplayName());
        sender.sendText(chatId, "✅ Заказ №" + orderId + " подтверждён!\nСтатус: *"
                + OrderStatus.CONFIRMED.getDisplayName() + "*");
    }

    public void handleClientCancelOrder(Long chatId, int orderId) {
        Order order = db.getOrderById(orderId);
        if (order == null) {
            sender.sendText(chatId, "❌ Заказ не найден.");
            return;
        }
        db.updateOrderStatus(orderId, OrderStatus.CANCELLED.getDisplayName());
        sender.sendText(chatId, "❌ Заказ №" + orderId + " отменён.\nСтатус: *"
                + OrderStatus.CANCELLED.getDisplayName() + "*");
    }

    public void handleCancelCheckout(Long chatId, UserSession session) {
        session.setState(UserState.DEFAULT);
        sender.sendText(chatId, "❌ Оформление заказа отменено.");
    }

    // ==================== REVIEWS ====================

    public void handleStartReview(Long chatId, UserSession session, int orderId) {
        if (db.hasReview(orderId)) {
            sender.sendText(chatId, "📝 Вы уже оставили отзыв для этого заказа.");
            return;
        }
        session.setPendingReviewOrderId(orderId);
        session.setState(UserState.AWAITING_REVIEW_TEXT);
        sender.sendText(chatId, "📝 Напишите ваш отзыв для заказа №" + orderId + ":");
    }

    public void handleReviewText(Long chatId, UserSession session, String text) {
        session.setPendingReviewText(text);
        session.setState(UserState.AWAITING_REVIEW_RATING);
        sender.send(UIBuilder.buildReviewRatingMenu(chatId, session.getPendingReviewOrderId()));
    }

    public void handleReviewRating(Long chatId, UserSession session, int rating) {
        int userId = (session.getUser() != null) ? session.getUser().getId() : 1;
        boolean ok = db.createReview(session.getPendingReviewOrderId(), userId,
                session.getPendingReviewText(), rating);
        if (ok) {
            sender.sendText(chatId, "✅ Спасибо за отзыв! Оценка: " + "⭐".repeat(rating));
        } else {
            sender.sendText(chatId, "❌ Ошибка при сохранении отзыва.");
        }
        session.setState(UserState.DEFAULT);
        session.setPendingReviewText(null);
    }

    private double calculateTotal(UserSession session) {
        double total = 0.0;
        for (var entry : session.getCart().entrySet()) {
            Product p = db.getProductById(entry.getKey());
            if (p != null) {
                total += p.price * entry.getValue();
            }
        }
        return total;
    }
}
