package com.study.english.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Topic vocabulary and conversation scripts bundled with the app (see resources/.../data). */
public final class LearningContent {

    public record VocabWord(String topicId, String word, String ipa, String type,
                            String meaningVi, String example, String exampleVi) {}

    public record Topic(String id, String nameVi, String nameEn, List<VocabWord> words) {}

    public record DialogueLine(char role, String text, String translation) {}

    public record Dialogue(String id, String titleVi, String titleEn, String roleA, String roleB,
                           List<DialogueLine> lines) {
        public String roleName(char role) { return role == 'A' ? roleA : roleB; }
    }

    private static volatile LearningContent instance;

    private final List<Topic> topics;
    private final List<Dialogue> dialogues;

    private LearningContent(List<Topic> topics, List<Dialogue> dialogues) {
        this.topics = Collections.unmodifiableList(topics);
        this.dialogues = Collections.unmodifiableList(dialogues);
    }

    public static LearningContent get() {
        if (instance == null) {
            synchronized (LearningContent.class) {
                if (instance == null) {
                    instance = new LearningContent(loadTopics(), loadDialogues());
                }
            }
        }
        return instance;
    }

    public List<Topic> topics() { return topics; }

    public List<Dialogue> dialogues() { return dialogues; }

    public Optional<VocabWord> findWord(String text) {
        String key = text.trim().toLowerCase(Locale.ROOT);
        return topics.stream().flatMap(t -> t.words().stream())
                .filter(w -> w.word().equalsIgnoreCase(key)).findFirst();
    }

    private static List<Topic> loadTopics() {
        List<Topic> result = new ArrayList<>();
        String id = null, nameVi = null, nameEn = null;
        List<VocabWord> words = null;
        for (String[] cols : readRows("topics.txt")) {
            if (cols[0].equals("@topic")) {
                if (id != null) result.add(new Topic(id, nameVi, nameEn, List.copyOf(words)));
                id = col(cols, 1);
                nameVi = col(cols, 2);
                nameEn = col(cols, 3);
                words = new ArrayList<>();
            } else if (words != null && cols.length >= 4) {
                words.add(new VocabWord(id, col(cols, 0), col(cols, 1), col(cols, 2), col(cols, 3),
                        col(cols, 4), col(cols, 5)));
            }
        }
        if (id != null) result.add(new Topic(id, nameVi, nameEn, List.copyOf(words)));
        return result;
    }

    private static List<Dialogue> loadDialogues() {
        List<Dialogue> result = new ArrayList<>();
        String[] header = null;
        List<DialogueLine> lines = null;
        for (String[] cols : readRows("dialogues.txt")) {
            if (cols[0].equals("@dialogue")) {
                if (header != null) result.add(toDialogue(header, lines));
                header = cols;
                lines = new ArrayList<>();
            } else if (lines != null && cols.length >= 2 && (cols[0].equals("A") || cols[0].equals("B"))) {
                lines.add(new DialogueLine(cols[0].charAt(0), col(cols, 1), col(cols, 2)));
            }
        }
        if (header != null) result.add(toDialogue(header, lines));
        return result;
    }

    private static Dialogue toDialogue(String[] h, List<DialogueLine> lines) {
        return new Dialogue(col(h, 1), col(h, 2), col(h, 3), col(h, 4), col(h, 5), List.copyOf(lines));
    }

    private static String col(String[] cols, int i) {
        return i < cols.length ? cols[i].trim() : "";
    }

    private static List<String[]> readRows(String file) {
        String path = "/com/study/english/data/" + file;
        List<String[]> rows = new ArrayList<>();
        try (InputStream in = LearningContent.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("Không tìm thấy dữ liệu " + path);
                return rows;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();
                if (line.startsWith("﻿")) line = line.substring(1);
                if (line.isEmpty() || line.startsWith("#")) continue;
                rows.add(line.split("\\|", -1));
            }
        } catch (IOException e) {
            System.err.println("Lỗi đọc " + path + ": " + e.getMessage());
        }
        return rows;
    }
}
