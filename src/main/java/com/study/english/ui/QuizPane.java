package com.study.english.ui;

import com.study.english.AppServices;
import com.study.english.TextToSpeechHelper;
import com.study.english.data.LearningContent.Topic;
import com.study.english.data.LearningContent.VocabWord;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Ten multiple-choice questions per round: word → meaning, meaning → word, and listen → word. */
class QuizPane extends VBox {
    private static final int QUESTIONS_PER_ROUND = 10;

    private enum Kind { EN_TO_VI, VI_TO_EN, LISTEN }

    private record Question(VocabWord answer, Kind kind, List<VocabWord> options) {}

    private final Random random = new Random();
    private final Label progressLabel = new Label();
    private final ProgressBar progressBar = new ProgressBar(0);
    private final Label promptTitle = new Label();
    private final Label promptLabel = new Label();
    private final Label promptSub = new Label();
    private final Button listenButton = new Button("Nghe lại");
    private final Button[] optionButtons = new Button[4];
    private final Label feedbackLabel = new Label();
    private final Button nextButton = new Button("Câu tiếp →");
    private final VBox questionCard;
    private final VBox summaryCard = new VBox(12);

    private Topic topic;
    private List<Question> questions = List.of();
    private int current;
    private int correct;
    private final List<VocabWord> mistakes = new ArrayList<>();

    QuizPane() {
        setSpacing(14);
        getStyleClass().add("pane-content");

        progressLabel.getStyleClass().add("muted");
        progressBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progressBar, Priority.ALWAYS);
        HBox progressRow = new HBox(12, progressLabel, progressBar);
        progressRow.setAlignment(Pos.CENTER_LEFT);

        promptTitle.getStyleClass().add("muted");
        promptLabel.getStyleClass().add("quiz-prompt");
        promptLabel.setWrapText(true);
        promptSub.getStyleClass().add("card-ipa");
        listenButton.getStyleClass().add("outline-button");
        listenButton.setOnAction(e -> TextToSpeechHelper.speak(questions.get(current).answer().word()));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        for (int i = 0; i < 4; i++) {
            Button b = new Button();
            b.getStyleClass().add("quiz-option");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setWrapText(true);
            int choice = i;
            b.setOnAction(e -> answer(choice));
            GridPane.setHgrow(b, Priority.ALWAYS);
            grid.add(b, i % 2, i / 2);
            optionButtons[i] = b;
        }
        javafx.scene.layout.ColumnConstraints half = new javafx.scene.layout.ColumnConstraints();
        half.setPercentWidth(50);
        grid.getColumnConstraints().addAll(half, half);

        feedbackLabel.setWrapText(true);
        feedbackLabel.getStyleClass().add("quiz-feedback");
        nextButton.setOnAction(e -> showQuestion(current + 1));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bottom = new HBox(12, feedbackLabel, spacer, nextButton);
        bottom.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(feedbackLabel, Priority.SOMETIMES);

        questionCard = new VBox(12, promptTitle, promptLabel, promptSub, listenButton, grid, bottom);
        questionCard.getStyleClass().add("card");
        summaryCard.getStyleClass().add("card");

        getChildren().addAll(progressRow, questionCard);
    }

    void start(Topic topic) {
        if (topic == null || topic.words().size() < 4) return;
        this.topic = topic;
        List<VocabWord> pool = new ArrayList<>(topic.words());
        Collections.shuffle(pool, random);
        List<Question> list = new ArrayList<>();
        Kind[] kinds = Kind.values();
        for (VocabWord answer : pool.subList(0, Math.min(QUESTIONS_PER_ROUND, pool.size()))) {
            List<VocabWord> others = new ArrayList<>(topic.words());
            others.remove(answer);
            Collections.shuffle(others, random);
            List<VocabWord> options = new ArrayList<>(others.subList(0, 3));
            options.add(answer);
            Collections.shuffle(options, random);
            list.add(new Question(answer, kinds[random.nextInt(kinds.length)], options));
        }
        questions = list;
        correct = 0;
        mistakes.clear();
        getChildren().setAll(getChildren().get(0), questionCard);
        showQuestion(0);
    }

    private void showQuestion(int i) {
        if (i >= questions.size()) {
            showSummary();
            return;
        }
        current = i;
        Question q = questions.get(i);
        progressLabel.setText("Câu " + (i + 1) + "/" + questions.size() + "  ·  Đúng: " + correct);
        progressBar.setProgress(i / (double) questions.size());
        switch (q.kind()) {
            case EN_TO_VI -> {
                promptTitle.setText("Từ này nghĩa là gì?");
                promptLabel.setText(q.answer().word());
                promptSub.setText(q.answer().ipa());
            }
            case VI_TO_EN -> {
                promptTitle.setText("Chọn từ tiếng Anh có nghĩa:");
                promptLabel.setText(q.answer().meaningVi());
                promptSub.setText("");
            }
            case LISTEN -> {
                promptTitle.setText("Nghe và chọn từ đúng:");
                promptLabel.setText("? ? ?");
                promptSub.setText("");
                TextToSpeechHelper.speak(q.answer().word());
            }
        }
        listenButton.setVisible(q.kind() != Kind.VI_TO_EN);
        listenButton.setManaged(q.kind() != Kind.VI_TO_EN);
        for (int k = 0; k < 4; k++) {
            VocabWord option = q.options().get(k);
            Button b = optionButtons[k];
            b.setText(q.kind() == Kind.EN_TO_VI ? option.meaningVi() : option.word());
            b.setDisable(false);
            b.getStyleClass().removeAll("quiz-correct", "quiz-wrong");
        }
        feedbackLabel.setText("");
        nextButton.setVisible(false);
    }

    private void answer(int choice) {
        Question q = questions.get(current);
        VocabWord picked = q.options().get(choice);
        boolean right = picked.equals(q.answer());
        for (int k = 0; k < 4; k++) {
            optionButtons[k].setDisable(true);
            if (q.options().get(k).equals(q.answer())) optionButtons[k].getStyleClass().add("quiz-correct");
        }
        VocabWord a = q.answer();
        if (right) {
            correct++;
            feedbackLabel.setText("Đúng rồi!  " + a.word() + " " + a.ipa() + " = " + a.meaningVi());
        } else {
            optionButtons[choice].getStyleClass().add("quiz-wrong");
            mistakes.add(a);
            feedbackLabel.setText("Chưa đúng. Đáp án: " + a.word() + " " + a.ipa() + " = " + a.meaningVi());
        }
        if (q.kind() == Kind.LISTEN) promptLabel.setText(a.word());
        TextToSpeechHelper.speak(a.word());
        progressLabel.setText("Câu " + (current + 1) + "/" + questions.size() + "  ·  Đúng: " + correct);
        nextButton.setText(current + 1 >= questions.size() ? "Xem kết quả" : "Câu tiếp →");
        nextButton.setVisible(true);
        nextButton.requestFocus();
    }

    private void showSummary() {
        progressBar.setProgress(1);
        progressLabel.setText("Hoàn thành");
        int percent = (int) Math.round(100.0 * correct / questions.size());
        boolean best = AppServices.PROGRESS.recordScore("quiz." + topic.id(), percent);

        Label title = new Label("Bạn trả lời đúng " + correct + "/" + questions.size() + " câu");
        title.getStyleClass().add("section-title");
        Label sub = new Label(best ? "Kỷ lục mới cho chủ đề này!"
                : "Điểm cao nhất: " + AppServices.PROGRESS.bestScore("quiz." + topic.id()) + "%");
        sub.getStyleClass().add("muted");
        summaryCard.getChildren().setAll(title, sub);
        if (!mistakes.isEmpty()) {
            Label reviewTitle = new Label("Cần ôn lại:");
            reviewTitle.getStyleClass().add("field-title");
            summaryCard.getChildren().add(reviewTitle);
            for (VocabWord w : mistakes) {
                Button say = new Button("Nghe");
                say.getStyleClass().add("outline-button");
                say.setOnAction(e -> TextToSpeechHelper.speak(w.word()));
                Label line = new Label(w.word() + "  " + w.ipa() + "  —  " + w.meaningVi());
                HBox row = new HBox(10, say, line);
                row.setAlignment(Pos.CENTER_LEFT);
                summaryCard.getChildren().add(row);
            }
        }
        Button again = new Button("Làm lượt mới");
        again.setOnAction(e -> start(topic));
        summaryCard.getChildren().add(again);
        getChildren().setAll(getChildren().get(0), summaryCard);
    }
}
