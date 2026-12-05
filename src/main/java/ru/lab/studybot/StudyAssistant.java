package ru.lab.studybot;

import ru.lab.studybot.TaskRepository.TaskItem;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Содержит команды и правила работы учебного бота. */
public final class StudyAssistant {
    private static final int MAX_TASK_LENGTH = 200;
    private static final int MAX_TASKS_IN_REPLY = 10;

    private final TaskRepository tasks;

    public StudyAssistant(TaskRepository tasks) {
        this.tasks = tasks;
    }

    /** Обрабатывает сообщение чата и возвращает текст ответа. */
    public String handleMessage(long chatId, String message) throws IOException {
        if (message == null || message.isBlank()) {
            return "Я понимаю только текстовые сообщения. Напишите /help.";
        }

        String[] parts = message.strip().split("\\s+", 2);
        String command = parts[0].split("@", 2)[0].toLowerCase(Locale.ROOT);
        String argument = parts.length > 1 ? parts[1].strip() : "";

        return switch (command) {
            case "/start" -> "Привет! Я учебный бот. Помогу вести список задач.\n\n"
                    + helpText();
            case "/help" -> helpText();
            case "/today" -> "Сегодня " + LocalDate.now()
                    .format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + ".";
            case "/add" -> addTask(chatId, argument);
            case "/list" -> listTasks(chatId);
            case "/done" -> completeTask(chatId, argument);
            case "/clear" -> clearCompleted(chatId);
            default -> command.startsWith("/")
                    ? "Неизвестная команда. Напишите /help."
                    : "Я отвечаю на команды. Напишите /help, чтобы посмотреть список.";
        };
    }

    private String addTask(long chatId, String text) throws IOException {
        if (text.isBlank()) {
            return "Напишите задачу после команды. Например: /add прочитать главу 2";
        }
        if (text.length() > MAX_TASK_LENGTH) {
            return "Слишком длинная задача. Ограничение — " + MAX_TASK_LENGTH + " символов.";
        }
        tasks.add(chatId, text);
        return "Добавил задачу: " + text;
    }

    private String listTasks(long chatId) {
        List<TaskItem> chatTasks = tasks.list(chatId);
        if (chatTasks.isEmpty()) {
            return "Список задач пуст. Добавьте задачу командой /add.";
        }

        StringBuilder reply = new StringBuilder("Ваши задачи:\n");
        int shown = Math.min(chatTasks.size(), MAX_TASKS_IN_REPLY);
        for (int i = 0; i < shown; i++) {
            TaskItem task = chatTasks.get(i);
            String mark = task.isCompleted() ? "✓" : " ";
            reply.append(i + 1).append(". [").append(mark).append("] ")
                    .append(task.getText()).append('\n');
        }
        if (chatTasks.size() > shown) {
            reply.append("Показаны первые ").append(shown).append(" задач из ")
                    .append(chatTasks.size()).append('.');
        }
        return reply.toString().stripTrailing();
    }

    private String completeTask(long chatId, String argument) throws IOException {
        int number;
        try {
            number = Integer.parseInt(argument);
        } catch (NumberFormatException exception) {
            return "Укажите номер задачи. Например: /done 1";
        }

        List<TaskItem> chatTasks = tasks.list(chatId);
        if (number < 1 || number > chatTasks.size()) {
            return "Задачи с таким номером нет. Проверьте список командой /list.";
        }
        TaskItem task = chatTasks.get(number - 1);
        if (task.isCompleted()) {
            return "Эта задача уже отмечена как выполненная.";
        }
        tasks.markCompleted(chatId, number - 1);
        return "Готово: " + task.getText();
    }

    private String clearCompleted(long chatId) throws IOException {
        int removed = tasks.clearCompleted(chatId);
        if (removed == 0) {
            return "Выполненных задач пока нет.";
        }
        return "Удалил выполненные задачи: " + removed + ".";
    }

    private String helpText() {
        return """
                Команды:
                /today — показать сегодняшнюю дату
                /add ТЕКСТ — добавить учебную задачу
                /list — показать задачи
                /done НОМЕР — отметить задачу выполненной
                /clear — удалить выполненные задачи
                /help — показать эту справку""";
    }
}
