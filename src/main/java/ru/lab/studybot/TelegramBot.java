package ru.lab.studybot;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;

public final class TelegramBot {
    private static final int LONG_POLL_SECONDS = 30;

    private final TelegramApiClient api;
    private final StudyAssistant assistant;

    public TelegramBot(TelegramApiClient api, StudyAssistant assistant) {
        this.api = api;
        this.assistant = assistant;
    }

    public void run() {
        System.out.println("Бот запущен. Для остановки нажмите Ctrl+C.");
        try {
            api.deleteWebhook();
        } catch (IOException | InterruptedException | TelegramApiClient.TelegramApiException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                return;
            }
            System.err.println("Не удалось подготовить long polling. Повторяю запросы.");
        }

        Long offset = null;
        while (!Thread.currentThread().isInterrupted()) {
            try {
                List<JsonNode> updates = api.getUpdates(offset, LONG_POLL_SECONDS);
                for (JsonNode update : updates) {
                    long updateId = update.path("update_id").asLong(-1);
                    if (updateId >= 0) {
                        offset = updateId + 1;
                    }
                    handleUpdate(update);
                }
            } catch (TelegramApiClient.TelegramApiException exception) {
                System.err.println("Ошибка Telegram API: " + exception.getMessage()
                        + ". Повтор через 3 секунды.");
                pauseBeforeRetry();
            } catch (IOException exception) {
                System.err.println("Ошибка связи с Telegram (" + exception.getClass().getSimpleName()
                        + "). Повтор через 3 секунды.");
                pauseBeforeRetry();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void handleUpdate(JsonNode update) throws IOException, InterruptedException {
        JsonNode message = update.path("message");
        JsonNode chat = message.path("chat");
        if (!chat.hasNonNull("id")) {
            return;
        }

        long chatId = chat.path("id").asLong();
        String text = message.path("text").isTextual()
                ? message.path("text").asText()
                : null;
        String answer = assistant.handleMessage(chatId, text);
        api.sendMessage(chatId, answer);
    }

    private void pauseBeforeRetry() {
        try {
            Thread.sleep(3_000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
