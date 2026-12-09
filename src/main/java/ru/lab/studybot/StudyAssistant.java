package ru.lab.studybot;

import ru.lab.studybot.TaskRepository.TaskItem;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Содержит команды и правила работы учебного бота. */
public final class StudyAssistant {
    private static final int MAX_TASK_LENGTH = 200;
    private static final int MAX_TASKS_IN_REPLY = 10;

    private static final String BUTTON_TODAY = "📅 Сегодня";
    private static final String BUTTON_HELP = "❓ Помощь";
    private static final String BUTTON_ADD = "➕ Добавить задачу";
    private static final String BUTTON_LIST = "📋 Мои задачи";
    private static final String BUTTON_DONE = "✅ Выполнить задачу";
    private static final String BUTTON_CLEAR = "🧹 Удалить выполненные";

    private final TaskRepository tasks;
    private final Map<Long, PendingAction> pendingActions = new HashMap<>();

    public StudyAssistant(TaskRepository tasks) {
        this.tasks = tasks;
    }

    /** Обрабатывает сообщение чата и возвращает текст ответа. */
    public String handleMessage(long chatId, String message) throws IOException {
        if (message == null || message.isBlank()) {
            return "Я понимаю только текстовые сообщения. Напишите /help.";
        }

        String normalizedMessage = normalizeButton(message.strip());
        String[] parts = normalizedMessage.split("\\s+", 2);
        String command = parts[0].split("@", 2)[0].toLowerCase(Locale.ROOT);
        String argument = parts.length > 1 ? parts[1].strip() : "";

        if ("/cancel".equals(command)) {
            pendingActions.remove(chatId);
            return "Действие отменено.";
        }
        if (command.startsWith("/")) {
            pendingActions.remove(chatId);
        } else {
            PendingAction pendingAction = pendingActions.get(chatId);
            if (pendingAction != null) {
                return continuePendingAction(chatId, pendingAction, normalizedMessage);
            }
        }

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

    private String normalizeButton(String message) {
        return switch (message) {
            case BUTTON_TODAY -> "/today";
            case BUTTON_HELP -> "/help";
            case BUTTON_ADD -> "/add";
            case BUTTON_LIST -> "/list";
            case BUTTON_DONE -> "/done";
            case BUTTON_CLEAR -> "/clear";
            default -> message;
        };
    }

    private String continuePendingAction(long chatId, PendingAction action, String input)
            throws IOException {
        return switch (action) {
            case ADD_TASK -> addTask(chatId, input);
            case COMPLETE_TASK -> completeTask(chatId, input);
        };
    }

    private String addTask(long chatId, String text) throws IOException {
        if (text.isBlank()) {
            pendingActions.put(chatId, PendingAction.ADD_TASK);
            return "Напишите текст задачи (до " + MAX_TASK_LENGTH
                    + " символов). Для отмены отправьте /cancel.";
        }
        if (text.length() > MAX_TASK_LENGTH) {
            return "Слишком длинная задача. Ограничение — " + MAX_TASK_LENGTH + " символов.";
        }
        tasks.add(chatId, text);
        pendingActions.remove(chatId);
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
        if (argument.isBlank()) {
            pendingActions.put(chatId, PendingAction.COMPLETE_TASK);
            return "Напишите номер задачи из списка. Для отмены отправьте /cancel.";
        }

        boolean waitingForNumber = pendingActions.containsKey(chatId);
        int number;
        try {
            number = Integer.parseInt(argument);
        } catch (NumberFormatException exception) {
            return waitingForNumber
                    ? "Введите номер задачи цифрами. Например: 1. Для отмены отправьте /cancel."
                    : "Укажите номер задачи цифрами. Например: /done 1";
        }

        List<TaskItem> chatTasks = tasks.list(chatId);
        if (number < 1 || number > chatTasks.size()) {
            return waitingForNumber
                    ? "Задачи с таким номером нет. Проверьте список /list и "
                            + "введите номер ещё раз."
                    : "Задачи с таким номером нет. Проверьте список командой /list.";
        }
        TaskItem task = chatTasks.get(number - 1);
        if (task.isCompleted()) {
            pendingActions.remove(chatId);
            return "Эта задача уже отмечена как выполненная.";
        }
        tasks.markCompleted(chatId, number - 1);
        pendingActions.remove(chatId);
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
                /help — показать эту справку
                /cancel — отменить ввод задачи или номера""";
    }

    private enum PendingAction {
        ADD_TASK,
        COMPLETE_TASK
    }
}
