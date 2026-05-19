package org.example;

import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class FlowerShopBot extends TelegramLongPollingBot {

    private final ConcurrentHashMap<Long, UserSession> sessions = new ConcurrentHashMap<>();
    private final DatabaseService db = new DatabaseService();

    public FlowerShopBot() {
        super();
        db.initSchema();
    }

    public FlowerShopBot(DefaultBotOptions options) {
        super(options);
        db.initSchema();
    }

    @Override
    public String getBotUsername() {
        return "@flowershop_mln_bot";
    }

    @Override
    public String getBotToken() {
        return "8635667350:AAFkoeJc0RIcDSOh9hlDmJI2NVXSwFgl8PA";
    }

    private UserSession getSession(Long chatId) {
        return sessions.computeIfAbsent(chatId, UserSession::new);
    }

    private void send(SendMessage msg) {
        try { execute(msg); } catch (TelegramApiException e) { e.printStackTrace(); }
    }

    private void sendText(Long chatId, String text) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);
        send(msg);
    }

    private void sendMarkdown(Long chatId, String text) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);
        msg.setParseMode("Markdown");
        send(msg);
    }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasMessage()) {
                Message message = update.getMessage();
                Long chatId = message.getChatId();
                if (message.hasText()) {
                    handleText(chatId, message.getText(), message.getFrom());
                } else if (message.hasPhoto()) {
                    handlePhoto(chatId, message.getPhoto());
                }
            } else if (update.hasCallbackQuery()) {
                handleCallback(
                    update.getCallbackQuery().getMessage().getChatId(),
                    update.getCallbackQuery().getData()
                );
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleText(Long chatId, String text, org.telegram.telegrambots.meta.api.objects.User tgUser) {
        UserSession session = getSession(chatId);

        switch (text) {
            case "/start" -> {
                String fullName = tgUser != null
                    ? (tgUser.getFirstName() + (tgUser.getLastName() != null ? " " + tgUser.getLastName() : ""))
                    : null;
                User user = db.getOrCreateUser(chatId, fullName);
                session.setUser(user);
                session.setState(UserState.DEFAULT);
                session.clearCart();
                send(UIBuilder.buildWelcome(chatId, db.isAdmin(chatId), db.isFlorist(chatId)));
                return;
            }
            case "/cancel" -> {
                session.setState(UserState.DEFAULT);
                sendText(chatId, "Действие отменено.");
                return;
            }
            case "/catalog" -> {
                showCatalog(chatId, session);
                return;
            }
            case "/cart" -> {
                send(UIBuilder.buildCartMenu(chatId, session, db));
                return;
            }
            case "/orders" -> {
                ensureUser(chatId, session, tgUser);
                List<OrderInfo> orders = db.getOrdersByUser(session.getUser().getId());
                send(UIBuilder.buildOrdersList(chatId, orders));
                return;
            }
            case "/discounts" -> {
                send(UIBuilder.buildDiscountInfo(chatId, db.getAllDiscountTiers()));
                return;
            }
            case "/admin" -> {
                if (db.isAdmin(chatId)) {
                    send(UIBuilder.buildAdminMenu(chatId));
                } else {
                    sendText(chatId, "У вас нет прав администратора.");
                }
                return;
            }
            case "/florist" -> {
                if (db.isFlorist(chatId) || db.isAdmin(chatId)) {
                    send(UIBuilder.buildFloristMenu(chatId));
                } else {
                    sendText(chatId, "У вас нет прав флориста.");
                }
                return;
            }
        }

        // State-based input handling
        switch (session.getState()) {
            case AWAITING_ADDRESS -> {
                session.setAddress(text);
                session.setState(UserState.AWAITING_TIME);
                sendText(chatId, "Адрес сохранён.\n\nВведите желаемую дату и время доставки (например: 20.05 в 15:00):");
            }
            case AWAITING_TIME -> {
                session.setScheduledTime(text);
                double total = calculateTotal(session);
                double discountPct = db.getDiscountPercent(total);
                double finalAmount = total * (1 - discountPct / 100.0);
                session.setState(UserState.CONFIRMING_ORDER);
                send(UIBuilder.buildConfirmMenu(chatId, session, total, discountPct, finalAmount));
            }
            case ADMIN_ASSIGN_ROLE_WAIT_ID -> {
                try {
                    long targetId = Long.parseLong(text.trim());
                    User target = db.getUserByTelegramId(targetId);
                    if (target == null) {
                        sendText(chatId, "Пользователь с Telegram ID " + targetId + " не найден в базе. Он должен хотя бы раз написать боту /start.");
                        session.setState(UserState.DEFAULT);
                    } else {
                        session.setPendingRoleTargetId(targetId);
                        session.setState(UserState.ADMIN_ASSIGN_ROLE_WAIT_ROLE);
                        String currentRoles = db.getUserRoles(targetId);
                        sendMarkdown(chatId, "Пользователь: *" + target.getUsername() + "*\nТекущие роли: " + currentRoles);
                        send(UIBuilder.buildRoleSelectMenu(chatId, "assign_role"));
                    }
                } catch (NumberFormatException e) {
                    sendText(chatId, "Введите числовой Telegram ID.");
                }
            }
            case ADMIN_REMOVE_ROLE_WAIT_ID -> {
                try {
                    long targetId = Long.parseLong(text.trim());
                    User target = db.getUserByTelegramId(targetId);
                    if (target == null) {
                        sendText(chatId, "Пользователь не найден.");
                        session.setState(UserState.DEFAULT);
                    } else {
                        session.setPendingRoleTargetId(targetId);
                        session.setState(UserState.ADMIN_ASSIGN_ROLE_WAIT_ROLE);
                        String currentRoles = db.getUserRoles(targetId);
                        sendMarkdown(chatId, "Пользователь: *" + target.getUsername() + "*\nТекущие роли: " + currentRoles);
                        send(UIBuilder.buildRoleSelectMenu(chatId, "remove_role"));
                    }
                } catch (NumberFormatException e) {
                    sendText(chatId, "Введите числовой Telegram ID.");
                }
            }
            case AWAITING_REVIEW_TEXT -> {
                session.setPendingReviewText(text);
                session.setState(UserState.AWAITING_REVIEW_RATING);
                send(UIBuilder.buildRatingMenu(chatId));
            }
            case ADMIN_ADD_PRODUCT_NAME -> {
                session.setPendingProductName(text);
                session.setState(UserState.ADMIN_ADD_PRODUCT_DESC);
                sendText(chatId, "Введите описание товара:");
            }
            case ADMIN_ADD_PRODUCT_DESC -> {
                session.setPendingProductDesc(text);
                session.setState(UserState.ADMIN_ADD_PRODUCT_PRICE);
                sendText(chatId, "Введите цену (число):");
            }
            case ADMIN_ADD_PRODUCT_PRICE -> {
                try {
                    double price = Double.parseDouble(text.trim());
                    int newId = db.addProduct(session.getPendingProductName(), session.getPendingProductDesc(), price);
                    if (newId > 0) {
                        sendMarkdown(chatId, "Товар *" + session.getPendingProductName() + "* добавлен (ID: " + newId + ").");
                    } else {
                        sendText(chatId, "Ошибка при добавлении товара.");
                    }
                    session.setState(UserState.DEFAULT);
                } catch (NumberFormatException e) {
                    sendText(chatId, "Введите корректную цену (число).");
                }
            }
            default -> sendText(chatId, "Неизвестная команда. Используйте /catalog, /cart или /start.");
        }
    }

    private void handlePhoto(Long chatId, List<PhotoSize> photos) {
        UserSession session = getSession(chatId);
        if (session.getState() != UserState.FLORIST_UPLOADING_PHOTO) {
            sendText(chatId, "Фото получено, но сейчас не ожидается.");
            return;
        }

        // Pick the largest photo
        String fileId = photos.stream()
            .max(Comparator.comparingInt(PhotoSize::getFileSize))
            .map(PhotoSize::getFileId)
            .orElse(null);

        if (fileId == null) {
            sendText(chatId, "Не удалось получить фото. Попробуйте ещё раз.");
            return;
        }

        int orderId = session.getPendingOrderId();
        if (db.saveBouquetPhoto(orderId, fileId)) {
            sendText(chatId, "Фото сохранено! Статус заказа #" + orderId + " изменён на \"Ожидает подтверждения клиентом\".");
            session.setState(UserState.DEFAULT);

            // Notify client
            OrderInfo order = db.getOrderById(orderId);
            if (order != null) {
                notifyClientBouquetReady(order, fileId);
            }
        } else {
            sendText(chatId, "Ошибка при сохранении фото.");
        }
    }

    private void notifyClientBouquetReady(OrderInfo order, String photoFileId) {
        long clientChatId = order.clientTelegramId;
        try {
            SendPhoto sendPhoto = new SendPhoto();
            sendPhoto.setChatId(String.valueOf(clientChatId));
            sendPhoto.setPhoto(new InputFile(photoFileId));
            sendPhoto.setCaption("Ваш букет по заказу #" + order.id + " готов!\n\nПодтвердите получение или отмените заказ.");
            sendPhoto.setParseMode("Markdown");

            InlineKeyboardButton confirmBtn = new InlineKeyboardButton("Подтвердить получение");
            confirmBtn.setCallbackData("client_confirm_" + order.id);
            InlineKeyboardButton cancelBtn = new InlineKeyboardButton("Отменить заказ");
            cancelBtn.setCallbackData("client_cancel_" + order.id);

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            markup.setKeyboard(List.of(List.of(confirmBtn, cancelBtn)));
            sendPhoto.setReplyMarkup(markup);

            execute(sendPhoto);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void handleCallback(Long chatId, String data) {
        UserSession session = getSession(chatId);

        // --- CATALOG ---
        if (data.startsWith("add_")) {
            int productId = Integer.parseInt(data.substring(4));
            Product p = db.getProductById(productId);
            if (p != null) {
                session.addToCart(productId);
                sendText(chatId, "\"" + p.name + "\" добавлен в корзину!");
            }
        }
        // --- CART ---
        else if (data.equals("clear_cart")) {
            session.clearCart();
            sendText(chatId, "Корзина очищена.");
        }
        else if (data.equals("checkout")) {
            if (session.getCart().isEmpty()) {
                sendText(chatId, "Корзина пуста!");
                return;
            }
            session.setState(UserState.AWAITING_DELIVERY_TYPE);
            send(UIBuilder.buildDeliveryMenu(chatId));
        }
        else if (data.equals("deliv_courier")) {
            session.setDeliveryType("Доставка");
            session.setState(UserState.AWAITING_ADDRESS);
            sendText(chatId, "Введите адрес доставки:");
        }
        else if (data.equals("deliv_pickup")) {
            session.setDeliveryType("Самовывоз");
            session.setAddress("");
            session.setState(UserState.AWAITING_TIME);
            sendText(chatId, "Введите удобную дату и время самовывоза (например: 20.05 в 15:00):");
        }
        else if (data.equals("confirm_yes")) {
            if (session.getUser() == null) {
                sendText(chatId, "Ошибка сессии. Введите /start.");
                return;
            }
            double total = calculateTotal(session);
            int orderId = db.createOrder(session, session.getUser().getId(), total);
            if (orderId > 0) {
                double discountPct = db.getDiscountPercent(total);
                double finalAmount = total * (1 - discountPct / 100.0);
                StringBuilder sb = new StringBuilder("Заказ #").append(orderId).append(" успешно создан!\n\n");
                sb.append("Сумма: ").append(String.format("%.0f", total)).append(" р.");
                if (discountPct > 0) {
                    sb.append("\nСкидка: ").append(String.format("%.0f", discountPct)).append("%");
                    sb.append("\nК оплате: ").append(String.format("%.0f", finalAmount)).append(" р.");
                }
                sb.append("\n\nОжидайте подтверждения от администратора.");
                sendMarkdown(chatId, sb.toString());
                session.setState(UserState.DEFAULT);
                session.clearCart();
            } else {
                sendText(chatId, "Ошибка при создании заказа. Попробуйте позже.");
            }
        }
        else if (data.equals("cancel_order")) {
            session.setState(UserState.DEFAULT);
            sendText(chatId, "Оформление отменено.");
        }
        // --- CLIENT ORDER ACTIONS ---
        else if (data.startsWith("order_detail_")) {
            int orderId = Integer.parseInt(data.substring("order_detail_".length()));
            OrderInfo order = db.getOrderById(orderId);
            if (order == null) { sendText(chatId, "Заказ не найден."); return; }
            List<OrderItemInfo> items = db.getOrderItems(orderId);
            boolean canConfirm = "Ожидает подтверждения клиентом".equals(order.status);
            boolean canReview = "Выдан".equals(order.status) && !db.hasReview(orderId);
            send(UIBuilder.buildOrderDetail(chatId, order, items, canConfirm, canReview));
        }
        else if (data.startsWith("client_confirm_")) {
            int orderId = Integer.parseInt(data.substring("client_confirm_".length()));
            db.updateOrderStatus(orderId, "Выдан");
            sendMarkdown(chatId, "Спасибо! Заказ #" + orderId + " подтверждён. Приятного пользования!");
        }
        else if (data.startsWith("client_cancel_")) {
            int orderId = Integer.parseInt(data.substring("client_cancel_".length()));
            OrderInfo order = db.getOrderById(orderId);
            if (order != null && !List.of("Выдан", "Отменён").contains(order.status)) {
                db.updateOrderStatus(orderId, "Отменён");
                sendText(chatId, "Заказ #" + orderId + " отменён.");
            } else {
                sendText(chatId, "Этот заказ нельзя отменить.");
            }
        }
        // --- FLORIST PANEL ---
        else if (data.equals("florist_new_orders")) {
            List<OrderInfo> orders = db.getOrdersByStatus("Подтверждён");
            send(UIBuilder.buildFloristOrdersList(chatId, orders, "Подтверждённые заказы"));
        }
        else if (data.equals("florist_my_orders")) {
            List<OrderInfo> orders = db.getOrdersByStatus("В работе");
            send(UIBuilder.buildFloristOrdersList(chatId, orders, "Заказы в работе"));
        }
        else if (data.equals("florist_inventory")) {
            List<InventoryItem> items = db.getAllInventory();
            send(UIBuilder.buildFloristInventory(chatId, items));
        }
        else if (data.startsWith("florist_order_")) {
            int orderId = Integer.parseInt(data.substring("florist_order_".length()));
            OrderInfo order = db.getOrderById(orderId);
            if (order == null) { sendText(chatId, "Заказ не найден."); return; }
            List<OrderItemInfo> items = db.getOrderItems(orderId);
            send(UIBuilder.buildFloristOrderDetail(chatId, order, items));
        }
        else if (data.startsWith("florist_take_")) {
            int orderId = Integer.parseInt(data.substring("florist_take_".length()));
            if (session.getUser() == null) { sendText(chatId, "Введите /start."); return; }
            if (db.takeOrderAsFlorist(orderId, session.getUser().getId())) {
                sendMarkdown(chatId, "Заказ #" + orderId + " взят в работу!\n\nКогда букет будет готов — отметьте его как собранный и прикрепите фото.");
            } else {
                sendText(chatId, "Не удалось взять заказ. Возможно, он уже взят другим флористом.");
            }
        }
        else if (data.startsWith("florist_done_")) {
            int orderId = Integer.parseInt(data.substring("florist_done_".length()));
            // First deduct inventory
            if (db.deductInventoryForOrder(orderId)) {
                session.setPendingOrderId(orderId);
                session.setState(UserState.FLORIST_UPLOADING_PHOTO);
                sendText(chatId, "Остатки цветов списаны. Теперь отправьте фото готового букета:");
            } else {
                sendMarkdown(chatId, "Недостаточно цветов на складе для этого заказа!\n\nСообщите администратору о необходимости пополнить склад.");
            }
        }
        else if (data.startsWith("florist_impossible_")) {
            int orderId = Integer.parseInt(data.substring("florist_impossible_".length()));
            db.updateOrderStatus(orderId, "Невозможно выполнить");
            sendText(chatId, "Статус заказа #" + orderId + " изменён на \"Невозможно выполнить\".");
            // Notify admin (simplified: just log; in full impl notify all admins)
        }
        // --- ADMIN PANEL ---
        else if (data.equals("admin_warehouse")) {
            List<InventoryItem> all = db.getAllInventory();
            List<InventoryItem> deficient = db.getDeficientInventory();
            send(UIBuilder.buildWarehouseMenu(chatId, all, deficient));
        }
        else if (data.equals("admin_create_supply")) {
            db.replenishInventory();
            sendText(chatId, "Закупка оформлена! Остатки на складе пополнены до нормы.");
        }
        else if (data.equals("admin_orders_created")) {
            List<OrderInfo> orders = db.getOrdersByStatus("Создан");
            send(UIBuilder.buildAdminOrdersList(chatId, orders));
        }
        else if (data.startsWith("admin_confirm_")) {
            int orderId = Integer.parseInt(data.substring("admin_confirm_".length()));
            db.updateOrderStatus(orderId, "Подтверждён");
            sendMarkdown(chatId, "Заказ #" + orderId + " подтверждён и передан флористам.");
            // Notify client
            OrderInfo order = db.getOrderById(orderId);
            if (order != null) {
                sendMarkdown(order.clientTelegramId, "Ваш заказ #" + orderId + " подтверждён! Флорист уже приступает к сборке.");
            }
        }
        else if (data.startsWith("admin_cancel_")) {
            int orderId = Integer.parseInt(data.substring("admin_cancel_".length()));
            db.updateOrderStatus(orderId, "Отменён");
            sendMarkdown(chatId, "Заказ #" + orderId + " отменён.");
            OrderInfo order = db.getOrderById(orderId);
            if (order != null) {
                sendText(order.clientTelegramId, "Ваш заказ #" + orderId + " отменён администратором. Свяжитесь с магазином для уточнения.");
            }
        }
        else if (data.equals("admin_roles")) {
            send(UIBuilder.buildRolesMenu(chatId));
        }
        else if (data.equals("admin_assign_role")) {
            List<UserInfo> users = db.getAllUsers();
            send(UIBuilder.buildUsersListMenu(chatId, users, "assign_role"));
        }
        else if (data.equals("admin_remove_role")) {
            List<UserInfo> users = db.getAllUsers();
            send(UIBuilder.buildUsersListMenu(chatId, users, "remove_role"));
        }
        else if (data.startsWith("assign_role_user_")) {
            long targetId = Long.parseLong(data.substring("assign_role_user_".length()));
            session.setPendingRoleTargetId(targetId);
            session.setState(UserState.ADMIN_ASSIGN_ROLE_WAIT_ROLE);
            User target = db.getUserByTelegramId(targetId);
            String currentRoles = db.getUserRoles(targetId);
            sendMarkdown(chatId, "Пользователь: *" + (target != null ? target.getUsername() : String.valueOf(targetId)) + "*\nТекущие роли: " + currentRoles);
            send(UIBuilder.buildRoleSelectMenu(chatId, "assign_role"));
        }
        else if (data.startsWith("remove_role_user_")) {
            long targetId = Long.parseLong(data.substring("remove_role_user_".length()));
            session.setPendingRoleTargetId(targetId);
            session.setState(UserState.ADMIN_ASSIGN_ROLE_WAIT_ROLE);
            User target = db.getUserByTelegramId(targetId);
            String currentRoles = db.getUserRoles(targetId);
            sendMarkdown(chatId, "Пользователь: *" + (target != null ? target.getUsername() : String.valueOf(targetId)) + "*\nТекущие роли: " + currentRoles);
            send(UIBuilder.buildRoleSelectMenu(chatId, "remove_role"));
        }
        else if (data.startsWith("assign_role_")) {
            String roleCode = data.substring("assign_role_".length());
            Long targetId = session.getPendingRoleTargetId();
            if (targetId == null) { sendText(chatId, "Ошибка сессии."); return; }
            boolean ok = db.assignRoleByTelegramId(targetId, roleCode);
            String roleName = roleCodeToName(roleCode);
            if (ok) {
                sendMarkdown(chatId, "Роль *" + roleName + "* назначена пользователю " + targetId + ".");
            } else {
                sendText(chatId, "Не удалось назначить роль (возможно, уже назначена).");
            }
            session.setState(UserState.DEFAULT);
            session.setPendingRoleTargetId(null);
        }
        else if (data.startsWith("remove_role_")) {
            String roleCode = data.substring("remove_role_".length());
            Long targetId = session.getPendingRoleTargetId();
            if (targetId == null) { sendText(chatId, "Ошибка сессии."); return; }
            boolean ok = db.removeRoleByTelegramId(targetId, roleCode);
            String roleName = roleCodeToName(roleCode);
            if (ok) {
                sendMarkdown(chatId, "Роль *" + roleName + "* снята с пользователя " + targetId + ".");
            } else {
                sendText(chatId, "Не удалось снять роль (возможно, её нет у пользователя).");
            }
            session.setState(UserState.DEFAULT);
            session.setPendingRoleTargetId(null);
        }
        // --- REVIEWS ---
        else if (data.startsWith("leave_review_")) {
            int orderId = Integer.parseInt(data.substring("leave_review_".length()));
            if (db.hasReview(orderId)) {
                sendText(chatId, "Вы уже оставили отзыв к этому заказу.");
                return;
            }
            session.setPendingReviewOrderId(orderId);
            session.setState(UserState.AWAITING_REVIEW_TEXT);
            send(UIBuilder.buildReviewPrompt(chatId, orderId));
        }
        else if (data.startsWith("rating_")) {
            int rating = Integer.parseInt(data.substring("rating_".length()));
            if (session.getState() != UserState.AWAITING_REVIEW_RATING) {
                sendText(chatId, "Ошибка: отзыв не ожидается.");
                return;
            }
            ensureUser(chatId, session, null);
            if (session.getUser() == null) { sendText(chatId, "Введите /start."); return; }
            boolean ok = db.createReview(session.getPendingReviewOrderId(), session.getUser().getId(),
                session.getPendingReviewText(), rating);
            if (ok) {
                sendMarkdown(chatId, "Спасибо за отзыв! Оценка: " + rating + "/5");
            } else {
                sendText(chatId, "Ошибка при сохранении отзыва.");
            }
            session.setState(UserState.DEFAULT);
        }
        // --- ADMIN: CATALOG MANAGEMENT ---
        else if (data.equals("admin_catalog")) {
            List<Product> products = db.getAllProducts();
            send(UIBuilder.buildCatalogManageMenu(chatId, products));
        }
        else if (data.equals("admin_add_product")) {
            session.setState(UserState.ADMIN_ADD_PRODUCT_NAME);
            sendText(chatId, "Введите название нового товара:");
        }
        else if (data.startsWith("admin_del_product_")) {
            int productId = Integer.parseInt(data.substring("admin_del_product_".length()));
            Product p = db.getProductById(productId);
            if (db.deleteProduct(productId)) {
                sendMarkdown(chatId, "Товар *" + (p != null ? p.name : "#" + productId) + "* удалён из каталога.");
            } else {
                sendText(chatId, "Ошибка при удалении товара.");
            }
        }
        // --- ADMIN: STATISTICS ---
        else if (data.equals("admin_stats")) {
            OrderStats stats = db.getOrderStats();
            send(UIBuilder.buildStatsMenu(chatId, stats));
        }
    }

    private void showCatalog(Long chatId, UserSession session) {
        List<Product> products = db.getActiveProducts();
        if (products.isEmpty()) {
            sendText(chatId, "Каталог пуст. Попробуйте позже.");
            return;
        }
        sendMarkdown(chatId, "*Каталог букетов:*\n\nНажмите кнопку под букетом, чтобы добавить в корзину.");
        for (Product p : products) {
            SendMessage m = new SendMessage();
            m.setChatId(chatId.toString());
            m.setText("*" + p.name + "*\n" + p.description + "\n\nЦена: " + String.format("%.0f", p.price) + " р.");
            m.setParseMode("Markdown");

            InlineKeyboardButton btn = new InlineKeyboardButton("В корзину");
            btn.setCallbackData("add_" + p.id);
            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            markup.setKeyboard(List.of(List.of(btn)));
            m.setReplyMarkup(markup);
            send(m);
        }
    }

    private double calculateTotal(UserSession session) {
        double total = 0.0;
        for (Map.Entry<Integer, Integer> entry : session.getCart().entrySet()) {
            Product p = db.getProductById(entry.getKey());
            if (p != null) total += p.price * entry.getValue();
        }
        return total;
    }

    private void ensureUser(Long chatId, UserSession session, org.telegram.telegrambots.meta.api.objects.User tgUser) {
        if (session.getUser() == null) {
            String fullName = tgUser != null
                ? (tgUser.getFirstName() + (tgUser.getLastName() != null ? " " + tgUser.getLastName() : ""))
                : null;
            User user = db.getOrCreateUser(chatId, fullName);
            session.setUser(user);
        }
    }

    private String roleCodeToName(String code) {
        return switch (code) {
            case "admin" -> "Администратор";
            case "florist" -> "Флорист";
            default -> "Клиент";
        };
    }
}
