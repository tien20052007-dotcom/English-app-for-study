package com.study.english.data;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Learning progress (words learned, best scores) saved in ~/.english-study/progress.properties. */
public class ProgressStore {
    private final Path file = Path.of(System.getProperty("user.home"), ".english-study", "progress.properties");
    private final Properties props = new Properties();

    public ProgressStore() {
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                props.load(reader);
            } catch (IOException e) {
                System.err.println("Không đọc được tiến độ học: " + e.getMessage());
            }
        }
    }

    public synchronized boolean isLearned(LearningContent.VocabWord w) {
        return Boolean.parseBoolean(props.getProperty(learnedKey(w)));
    }

    public synchronized void setLearned(LearningContent.VocabWord w, boolean learned) {
        if (learned) props.setProperty(learnedKey(w), "true");
        else props.remove(learnedKey(w));
        save();
    }

    public synchronized int learnedCount(LearningContent.Topic topic) {
        int count = 0;
        for (LearningContent.VocabWord w : topic.words()) {
            if (isLearned(w)) count++;
        }
        return count;
    }

    /** Best score so far for a key, or -1 if never practised. */
    public synchronized int bestScore(String key) {
        try {
            return Integer.parseInt(props.getProperty("best." + key, "-1"));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Records a score, keeping the best one. Returns true if it is a new best. */
    public synchronized boolean recordScore(String key, int score) {
        if (score <= bestScore(key)) return false;
        props.setProperty("best." + key, String.valueOf(score));
        save();
        return true;
    }

    public static String wordKey(LearningContent.VocabWord w) {
        return "word." + w.topicId() + "." + w.word();
    }

    public static String exampleKey(LearningContent.VocabWord w) {
        return "example." + w.topicId() + "." + w.word();
    }

    private static String learnedKey(LearningContent.VocabWord w) {
        return "learned." + w.topicId() + "." + w.word();
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                props.store(writer, "English Study progress");
            }
        } catch (IOException e) {
            System.err.println("Không lưu được tiến độ học: " + e.getMessage());
        }
    }
}
