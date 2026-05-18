package org.example;

import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class FlowerShopBot extends TelegramLongPollingBot {

    private final ConcurrentHashMap<Long, UserSession> sessions = new ConcurrentHashMap<>();
    private final DatabaseService db = new DatabaseService();

    public FlowerShopBot() {
        super();
    }

    public FlowerShopBot(DefaultBotOptions options) {
        super(options);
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
        try {
            execute(msg);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void sendText(Long chatId, String text) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);
        send(msg);
    }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasMessage() && update.getMessage().hasText()) {
                handleText(update.getMessage().getChatId(), update.getMessage().getText());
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

    private void handleText(Long chatId, String text) {
        UserSession session = getSession(chatId);

        if (text.equals("/start")) {
            User user = db.getOrCreateUser(chatId, null);
            session.setUser(user);
            session.setState(UserState.DEFAULT);
            session.clearCart();
            sendText(chatId, "🌸 Добро пожаловать в цветочный магазин!\n\n/catalog — Каталог\n/cart — Корзина\n/admin — Админ-панель");
            return;
        }

        if (text.equals("/cancel")) {
            session.setState(UserState.DEFAULT);
            sendText(chatId, "❌ Действие отменено.");
            return;
        }

        if (text.equals("/admin")) {
            if (db.isAdmin(chatId)) {
                send(UIBuilder.buildAdminMenu(chatId));
            } else {
                sendText(chatId, "⛔ У вас нет прав администратора.");
            }
            return;
        }

        if (text.equals("/catalog")) {
            session.setState(UserState.VIEWING_CATALOG);
            for (Product p : db.getActiveProducts()) {
                SendMessage m = new SendMessage();
                m.setChatId(chatId.toString());
                m.setText("🌸 " + p.name + "\n💰 " + p.price + " ₽");

                InlineKeyboardButton btn = new InlineKeyboardButton("🛒 Добавить");
                btn.setCallbackData("add_" + p.id);

                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                markup.setKeyboard(List.of(List.of(btn)));
                m.setReplyMarkup(markup);

                send(m);
            }
            return;
        }

        if (text.equals("/cart")) {
            send(UIBuilder.buildCartMenu(chatId, session, db));
            return;
        }

        // Обработка состояний
        switch (session.getState()) {
            case AWAITING_ADDRESS:
                session.setAddress(text);
                session.setState(UserState.AWAITING_TIME);
                sendText(chatId, "📍 Адрес сохранён.\n\nВведите желаемое время доставки:");
                break;

            case AWAITING_TIME:
                session.setScheduledTime(text);
                session.setState(UserState.CONFIRMING_ORDER);
                send(UIBuilder.buildConfirmMenu(chatId, session));
                break;

            default:
                sendText(chatId, "Неизвестная команда.\nИспользуйте /catalog или /cart");
        }
    }

    private void handleCallback(Long chatId, String data) {
        UserSession session = getSession(chatId);

        if (data.startsWith("add_")) {
            int productId = Integer.parseInt(data.substring(4));
            session.addToCart(productId);
            sendText(chatId, "✅ Товар добавлен в корзину!");
        }
        else if (data.equals("clear_cart")) {
            session.clearCart();
            sendText(chatId, "🗑 Корзина очищена.");
        }
        else if (data.equals("checkout")) {
            if (session.getCart().isEmpty()) {
                sendText(chatId, "🛒 Корзина пуста!");
                return;
            }
            session.setState(UserState.AWAITING_DELIVERY_TYPE);
            send(UIBuilder.buildDeliveryMenu(chatId));
        }
        else if (data.equals("deliv_courier")) {
            session.setDeliveryType("Доставка");
            session.setState(UserState.AWAITING_ADDRESS);
            sendText(chatId, "🚚 Введите адрес доставки:");
        }
        else if (data.equals("deliv_pickup")) {
            session.setDeliveryType("Самовывоз");
            session.setAddress("Самовывоз из магазина");
            session.setState(UserState.AWAITING_TIME);
            sendText(chatId, "🏪 Введите удобное время самовывоза:");
        }
        else if (data.equals("confirm_yes")) {
            double total = calculateTotal(session);
            int userId = (session.getUser() != null) ? session.getUser().getId() : 1;

            if (db.createOrder(session, userId, total)) {
                sendText(chatId, "🎉 Заказ успешно оформлен!\nСумма: " + String.format("%.2f", total) + " ₽");
                session.setState(UserState.DEFAULT);
                session.clearCart();
            } else {
                sendText(chatId, "❌ Ошибка при создании заказа. Попробуйте позже.");
            }
        }
        else if (data.equals("admin_warehouse")) {
            List<InventoryItem> deficient = db.getDeficientInventory();
            if (deficient.isEmpty()) {
                sendText(chatId, "✅ На складе всё в порядке.");
            } else {
                send(UIBuilder.buildWarehouseDeficiencyMenu(chatId, deficient));
            }
        }
        else if (data.equals("admin_create_supply")) {
            db.replenishInventory();
            sendText(chatId, "✅ Поставка принята! Остатки на складе обновлены.");
        }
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