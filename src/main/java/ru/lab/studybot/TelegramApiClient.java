package ru.lab.studybot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Выполняет HTTP-запросы к Telegram Bot API. */
public final class TelegramApiClient {
    private final String token;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public TelegramApiClient(String token, ObjectMapper mapper) {
        this.token = token;
        this.mapper = mapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public void deleteWebhook() throws IOException, InterruptedException {
        ObjectNode parameters = mapper.createObjectNode();
        parameters.put("drop_pending_updates", false);
        call("deleteWebhook", parameters, 15);
    }

    /** Получает новые сообщения методом long polling. */
    public List<JsonNode> getUpdates(Long offset, int timeoutSeconds)
            throws IOException, InterruptedException {
        ObjectNode parameters = mapper.createObjectNode();
        if (offset != null) {
            parameters.put("offset", offset);
        }
        parameters.put("timeout", timeoutSeconds);
        parameters.putArray("allowed_updates").add("message");

        JsonNode result = call("getUpdates", parameters, timeoutSeconds + 15);
        List<JsonNode> updates = new ArrayList<>();
        if (result.isArray()) {
            result.forEach(updates::add);
        }
        return updates;
    }

    /** Отправляет текстовый ответ в указанный чат. */
    public void sendMessage(long chatId, String text)
            throws IOException, InterruptedException {
        ObjectNode parameters = mapper.createObjectNode();
        parameters.put("chat_id", chatId);
        parameters.put("text", text);
        parameters.set("reply_markup", replyKeyboard());
        call("sendMessage", parameters, 15);
    }

    private ObjectNode replyKeyboard() {
        ObjectNode markup = mapper.createObjectNode();
        ArrayNode rows = markup.putArray("keyboard");
        addButtons(rows, "📅 Сегодня", "❓ Помощь");
        addButtons(rows, "➕ Добавить задачу", "📋 Мои задачи");
        addButtons(rows, "✅ Выполнить задачу", "🧹 Удалить выполненные");
        markup.put("resize_keyboard", true);
        markup.put("is_persistent", true);
        markup.put("input_field_placeholder", "Выберите действие");
        return markup;
    }

    private void addButtons(ArrayNode rows, String... labels) {
        ArrayNode row = rows.addArray();
        for (String label : labels) {
            row.addObject().put("text", label);
        }
    }

    private JsonNode call(String method, ObjectNode parameters, int timeoutSeconds)
            throws IOException, InterruptedException {
        URI uri = URI.create("https://api.telegram.org/bot" + token + "/" + method);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(parameters)))
                .build();

        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString());
        JsonNode body = mapper.readTree(response.body());

        if (response.statusCode() < 200 || response.statusCode() >= 300
                || !body.path("ok").asBoolean(false)) {
            String description = body.path("description").asText("неизвестная ошибка");
            throw new TelegramApiException(description);
        }
        return body.path("result");
    }

    public static final class TelegramApiException extends RuntimeException {
        public TelegramApiException(String message) {
            super(message);
        }
    }
}
