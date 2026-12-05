package ru.lab.studybot;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Scanner;

/** Точка входа приложения. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        TaskRepository repository = new TaskRepository(
                Path.of("data", "tasks.json"), mapper);
        StudyAssistant assistant = new StudyAssistant(repository);

        if (args.length > 0 && "--demo".equals(args[0])) {
            runDemo(assistant);
            return;
        }

        String token = loadToken();
        if (token == null || token.isBlank() || token.startsWith("вставьте_сюда")) {
            System.err.println("Добавьте токен Telegram-бота в .env. "
                    + "Для локального режима запустите программу с аргументом --demo.");
            return;
        }

        TelegramApiClient api = new TelegramApiClient(token, mapper);
        new TelegramBot(api, assistant).run();
    }

    private static String loadToken() throws IOException {
        String environmentToken = System.getenv("TELEGRAM_BOT_TOKEN");
        if (environmentToken != null && !environmentToken.isBlank()) {
            return environmentToken.strip();
        }

        Path envFile = Path.of(".env");
        if (!Files.exists(envFile)) {
            return null;
        }

        for (String line : Files.readAllLines(envFile, StandardCharsets.UTF_8)) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            int separator = trimmed.indexOf('=');
            if (separator < 0 || !"TELEGRAM_BOT_TOKEN".equals(trimmed.substring(0, separator).strip())) {
                continue;
            }

            String value = trimmed.substring(separator + 1).strip();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length() - 1);
            }
            return value;
        }
        return null;
    }

    private static void runDemo(StudyAssistant assistant) throws IOException {
        System.out.println("Локальный демо-режим. Введите /help для списка команд, /exit для выхода.");
        try (Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
            while (true) {
                System.out.print("> ");
                if (!scanner.hasNextLine()) {
                    return;
                }
                String message = scanner.nextLine();
                if ("/exit".equalsIgnoreCase(message.strip())) {
                    return;
                }
                System.out.println(assistant.handleMessage(1, message));
            }
        }
    }
}
