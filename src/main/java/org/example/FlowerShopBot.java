package org.example;

import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.PhotoSize;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class FlowerShopBot extends TelegramLongPollingBot implements MessageSender {

    private final ConcurrentHashMap<Long, UserSession> sessions = new ConcurrentHashMap<>();
    private final DatabaseService db = new DatabaseService();
    private final ClientHandler clientHandler;
    private final FloristHandler floristHandler;
    private final AdminHandler adminHandler;

    public FlowerShopBot() {
        super();
        db.ensureReviewsTable();
        this.clientHandler = new ClientHandler(db, this);
        this.floristHandler = new FloristHandler(db, this);
        this.adminHandler = new AdminHandler(db, this);
    }

    public FlowerShopBot(DefaultBotOptions options) {
        super(options);
        db.ensureReviewsTable();
        this.clientHandler = new ClientHandler(db, this);
        this.floristHandler = new FloristHandler(db, this);
        this.adminHandler = new AdminHandler(db, this);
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

    @Override
    public void send(SendMessage msg) {
        try {
            execute(msg);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void sendText(Long chatId, String text) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);
        msg.setParseMode("Markdown");
        send(msg);
    }

    @Override
    public void sendPhoto(SendPhoto photo) {
        try {
            execute(photo);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasMessage()) {
                Long chatId = update.getMessage().getChatId();

                if (update.getMessage().hasPhoto()) {
                    handlePhoto(chatId, update);
                } else if (update.getMessage().hasText()) {
                    handleText(chatId, update.getMessage().getText());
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

    private void handlePhoto(Long chatId, Update update) {
        UserSession session = getSession(chatId);

        if (session.getState() == UserState.FLORIST_AWAITING_PHOTO) {
            List<PhotoSize> photos = update.getMessage().getPhoto();
            PhotoSize largest = photos.stream()
                    .max(Comparator.comparingInt(PhotoSize::getFileSize))
                    .orElse(null);

            if (largest != null) {
                floristHandler.handlePhotoReceived(chatId, session,
                        largest.getFileId());
            } else {
                sendText(chatId, "❌ Не удалось получить фото. Попробуйте ещё раз.");
            }
        } else {
            sendText(chatId, "📸 Фото не ожидается в данный момент.");
        }
    }

    private void handleText(Long chatId, String text) {
        UserSession session = getSession(chatId);

        if (session.getUser() == null && !text.equals("/start")) {
            User user = db.getOrCreateUser(chatId, null);
            session.setUser(user);
        }

        switch (text) {
            case "/start":
                clientHandler.handleStart(chatId, session);
                return;
            case "/cancel":
                session.setState(UserState.DEFAULT);
                session.setCurrentOrderId(null);
                sendText(chatId, "❌ Действие отменено.");
                return;
            case "/catalog":
                clientHandler.handleCatalog(chatId, session);
                return;
            case "/cart":
                clientHandler.handleCart(chatId, session);
                return;
            case "/orders":
                clientHandler.handleOrders(chatId, session);
                return;
            case "/florist":
                if (db.isFlorist(chatId)) {
                    floristHandler.handleFloristMenu(chatId);
                } else {
                    sendText(chatId, "⛔ У вас нет прав флориста.");
                }
                return;
            case "/admin":
                if (db.isAdmin(chatId)) {
                    adminHandler.handleAdminMenu(chatId);
                } else {
                    sendText(chatId, "⛔ У вас нет прав администратора.");
                }
                return;
            default:
                break;
        }

        switch (session.getState()) {
            case AWAITING_ADDRESS:
                clientHandler.handleAddressInput(chatId, session, text);
                break;
            case AWAITING_TIME:
                clientHandler.handleTimeInput(chatId, session, text);
                break;
            case AWAITING_REVIEW_TEXT:
                clientHandler.handleReviewText(chatId, session, text);
                break;
            case ADMIN_AWAITING_ROLE_TELEGRAM_ID:
                if ("_view_".equals(session.getPendingRole())) {
                    adminHandler.handleViewUserRolesId(chatId, session, text);
                } else {
                    adminHandler.handleAssignRoleId(chatId, session, text);
                }
                break;
            case ADMIN_AWAITING_REMOVE_ROLE_TELEGRAM_ID:
                adminHandler.handleRemoveRoleId(chatId, session, text);
                break;
            case ADMIN_ADD_PRODUCT_NAME:
                adminHandler.handleAddProductName(chatId, session, text);
                break;
            case ADMIN_ADD_PRODUCT_DESC:
                adminHandler.handleAddProductDesc(chatId, session, text);
                break;
            case ADMIN_ADD_PRODUCT_PRICE:
                adminHandler.handleAddProductPrice(chatId, session, text);
                break;
            default:
                sendText(chatId, "Неизвестная команда.\n"
                        + "/catalog — Каталог\n"
                        + "/cart — Корзина\n"
                        + "/orders — Мои заказы");
        }
    }

    private void handleCallback(Long chatId, String data) {
        UserSession session = getSession(chatId);

        // ==================== CLIENT ====================
        if (data.startsWith("add_")) {
            int productId = Integer.parseInt(data.substring(4));
            clientHandler.handleAddToCart(chatId, session, productId);
        }
        else if (data.equals("clear_cart")) {
            clientHandler.handleClearCart(chatId, session);
        }
        else if (data.equals("checkout")) {
            clientHandler.handleCheckout(chatId, session);
        }
        else if (data.equals("deliv_courier")) {
            clientHandler.handleDeliveryCourier(chatId, session);
        }
        else if (data.equals("deliv_pickup")) {
            clientHandler.handleDeliveryPickup(chatId, session);
        }
        else if (data.equals("confirm_yes")) {
            clientHandler.handleConfirmOrder(chatId, session);
        }
        else if (data.startsWith("view_order_")) {
            int orderId = Integer.parseInt(data.substring(11));
            clientHandler.handleViewOrder(chatId, orderId);
        }
        else if (data.startsWith("photo_order_")) {
            int orderId = Integer.parseInt(data.substring(12));
            clientHandler.handleViewOrderPhoto(chatId, orderId);
        }
        else if (data.startsWith("client_confirm_")) {
            int orderId = Integer.parseInt(data.substring(15));
            clientHandler.handleClientConfirmOrder(chatId, orderId);
        }
        else if (data.startsWith("client_cancel_")) {
            int orderId = Integer.parseInt(data.substring(14));
            clientHandler.handleClientCancelOrder(chatId, orderId);
        }
        else if (data.equals("cancel_order")) {
            clientHandler.handleCancelCheckout(chatId, session);
        }
        else if (data.startsWith("review_order_")) {
            int orderId = Integer.parseInt(data.substring(13));
            clientHandler.handleStartReview(chatId, session, orderId);
        }
        else if (data.startsWith("review_rating_")) {
            int rating = Integer.parseInt(data.substring(14));
            clientHandler.handleReviewRating(chatId, session, rating);
        }

        // ==================== FLORIST ====================
        else if (data.startsWith("florist_")) {
            if (!db.isFlorist(chatId)) {
                sendText(chatId, "⛔ У вас нет прав флориста.");
                return;
            }
            if (data.equals("florist_inventory")) {
                floristHandler.handleInventory(chatId);
            } else if (data.equals("florist_new_orders")) {
                floristHandler.handleNewOrders(chatId);
            } else if (data.equals("florist_my_orders")) {
                floristHandler.handleMyOrders(chatId, session);
            } else if (data.startsWith("florist_view_")) {
                int orderId = Integer.parseInt(data.substring(13));
                floristHandler.handleViewOrder(chatId, orderId);
            } else if (data.startsWith("florist_accept_")) {
                int orderId = Integer.parseInt(data.substring(15));
                floristHandler.handleAcceptOrder(chatId, session, orderId);
            } else if (data.startsWith("florist_reject_")) {
                int orderId = Integer.parseInt(data.substring(15));
                floristHandler.handleRejectOrder(chatId, orderId);
            } else if (data.startsWith("florist_assembled_")) {
                int orderId = Integer.parseInt(data.substring(18));
                floristHandler.handleAssembled(chatId, session, orderId);
            }
        }

        // ==================== ADMIN ====================
        else if (data.startsWith("admin_")) {
            if (!db.isAdmin(chatId)) {
                sendText(chatId, "⛔ У вас нет прав администратора.");
                return;
            }
            if (data.equals("admin_menu")) {
                adminHandler.handleAdminMenu(chatId);
            } else if (data.equals("admin_orders")) {
                adminHandler.handleOrdersList(chatId);
            } else if (data.startsWith("admin_view_order_")) {
                int orderId = Integer.parseInt(data.substring(17));
                adminHandler.handleViewOrder(chatId, orderId);
            } else if (data.startsWith("admin_complete_order_")) {
                int orderId = Integer.parseInt(data.substring(21));
                adminHandler.handleCompleteOrder(chatId, orderId);
            } else if (data.startsWith("admin_cancel_order_")) {
                int orderId = Integer.parseInt(data.substring(19));
                adminHandler.handleCancelOrder(chatId, orderId);
            } else if (data.equals("admin_catalog")) {
                adminHandler.handleCatalogMenu(chatId);
            } else if (data.equals("admin_add_product")) {
                adminHandler.handleAddProductStart(chatId, session);
            } else if (data.startsWith("admin_delete_product_")) {
                int productId = Integer.parseInt(data.substring(21));
                adminHandler.handleDeleteProduct(chatId, productId);
            } else if (data.equals("admin_stats")) {
                adminHandler.handleStats(chatId);
            } else if (data.equals("admin_inventory")) {
                adminHandler.handleAllInventory(chatId);
            } else if (data.equals("admin_warehouse")) {
                adminHandler.handleWarehouseDeficiency(chatId);
            } else if (data.equals("admin_create_supply")) {
                adminHandler.handleCreateSupply(chatId);
            } else if (data.equals("admin_pending_supplies")) {
                adminHandler.handlePendingSupplies(chatId);
            } else if (data.startsWith("admin_confirm_supply_")) {
                int supplyOrderId = Integer.parseInt(data.substring(21));
                adminHandler.handleConfirmSupply(chatId, supplyOrderId);
            } else if (data.equals("admin_roles")) {
                adminHandler.handleRolesMenu(chatId);
            } else if (data.equals("admin_assign_florist")) {
                List<UserInfo> users = db.getAllUsers();
                send(UIBuilder.buildUserListForRole(chatId, users, "assign", "florist"));
            } else if (data.equals("admin_assign_admin")) {
                List<UserInfo> users = db.getAllUsers();
                send(UIBuilder.buildUserListForRole(chatId, users, "assign", "admin"));
            } else if (data.equals("admin_remove_florist")) {
                List<UserInfo> users = db.getAllUsers();
                send(UIBuilder.buildUserListForRole(chatId, users, "remove", "florist"));
            } else if (data.equals("admin_remove_admin")) {
                List<UserInfo> users = db.getAllUsers();
                send(UIBuilder.buildUserListForRole(chatId, users, "remove", "admin"));
            } else if (data.equals("admin_view_roles")) {
                adminHandler.handleViewUserRoles(chatId, session);
            }
        }

        // ==================== ADMIN: ROLE VIA USER LIST ====================
        else if (data.startsWith("assign_user_") || data.startsWith("remove_user_")) {
            if (!db.isAdmin(chatId)) {
                sendText(chatId, "⛔ У вас нет прав администратора.");
                return;
            }
            boolean isAssign = data.startsWith("assign_user_");
            String rest = data.substring(isAssign ? 12 : 12);
            int lastUnderscore = rest.lastIndexOf('_');
            long targetId = Long.parseLong(rest.substring(0, lastUnderscore));
            String roleCode = rest.substring(lastUnderscore + 1);
            String roleName = roleCode.equals("florist") ? "Флорист" : "Администратор";

            if (isAssign) {
                User targetUser = db.getUserByTelegramId(targetId);
                if (db.assignRole(targetId, roleCode)) {
                    String name = (targetUser != null) ? targetUser.getUsername() : String.valueOf(targetId);
                    sendText(chatId, "✅ Роль *" + roleName + "* назначена пользователю " + name + ".");
                } else {
                    sendText(chatId, "⚠️ Роль уже назначена или произошла ошибка.");
                }
            } else {
                if (db.removeRole(targetId, roleCode)) {
                    sendText(chatId, "✅ Роль *" + roleName + "* снята с пользователя (ID: " + targetId + ").");
                } else {
                    sendText(chatId, "⚠️ У пользователя нет этой роли или произошла ошибка.");
                }
            }
        }
    }
}
