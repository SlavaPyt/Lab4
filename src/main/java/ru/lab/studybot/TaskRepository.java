package ru.lab.studybot;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Хранит задачи каждого чата в локальном JSON-файле. */
public final class TaskRepository {
    private static final TypeReference<Map<String, List<TaskItem>>> TASKS_TYPE =
            new TypeReference<>() {};

    private final Path file;
    private final ObjectMapper mapper;
    private final Map<String, List<TaskItem>> tasksByChat = new HashMap<>();

    public TaskRepository(Path file, ObjectMapper mapper) {
        this.file = file;
        this.mapper = mapper;
        load();
    }

    /** Возвращает неизменяемую копию списка задач чата. */
    public List<TaskItem> list(long chatId) {
        return List.copyOf(tasksByChat.getOrDefault(key(chatId), List.of()));
    }

    /** Добавляет задачу и сохраняет изменения на диск. */
    public void add(long chatId, String text) throws IOException {
        tasksByChat.computeIfAbsent(key(chatId), ignored -> new ArrayList<>())
                .add(new TaskItem(text, false));
        save();
    }

    /** Отмечает задачу по индексу как выполненную. */
    public void markCompleted(long chatId, int index) throws IOException {
        List<TaskItem> tasks = tasksByChat.get(key(chatId));
        TaskItem task = tasks.get(index);
        tasks.set(index, new TaskItem(task.getText(), true));
        save();
    }

    /** Удаляет выполненные задачи и возвращает их количество. */
    public int clearCompleted(long chatId) throws IOException {
        List<TaskItem> tasks = tasksByChat.get(key(chatId));
        if (tasks == null) {
            return 0;
        }

        int oldSize = tasks.size();
        tasks.removeIf(TaskItem::isCompleted);
        int removed = oldSize - tasks.size();
        if (removed > 0) {
            save();
        }
        return removed;
    }

    private String key(long chatId) {
        return Long.toString(chatId);
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Map<String, List<TaskItem>> loaded = mapper.readValue(file.toFile(), TASKS_TYPE);
            if (loaded != null) {
                tasksByChat.putAll(loaded);
            }
        } catch (IOException exception) {
            System.err.println("Не удалось прочитать data/tasks.json. Начинаю с пустого списка задач.");
        }
    }

    private void save() throws IOException {
        Files.createDirectories(file.getParent());
        Path temporaryFile = file.resolveSibling(file.getFileName() + ".tmp");
        mapper.writerWithDefaultPrettyPrinter().writeValue(temporaryFile.toFile(), tasksByChat);
        try {
            Files.move(temporaryFile, file, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporaryFile, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static final class TaskItem {
        private String text;
        private boolean completed;

        public TaskItem() {
        }

        public TaskItem(String text, boolean completed) {
            this.text = text;
            this.completed = completed;
        }

        public String getText() {
            return text;
        }

        public boolean isCompleted() {
            return completed;
        }

        public void setText(String text) {
            this.text = text;
        }

        public void setCompleted(boolean completed) {
            this.completed = completed;
        }
    }
}
