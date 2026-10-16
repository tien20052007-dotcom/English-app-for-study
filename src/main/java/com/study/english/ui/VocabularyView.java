package com.study.english.ui;

import com.study.english.AppServices;
import com.study.english.data.LearningContent;
import com.study.english.data.LearningContent.Topic;
import com.study.english.data.LearningContent.VocabWord;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** "Từ vựng theo chủ đề": pick a topic, then study it as flashcards, a quiz or a word list. */
public class VocabularyView extends BorderPane {
    private final ListView<Topic> topicList = new ListView<>();
    private final Label topicTitle = new Label();
    private final Label topicSubtitle = new Label();
    private final ToggleGroup modeGroup = new ToggleGroup();
    private final ToggleButton cardsMode = modeButton("Thẻ từ");
    private final ToggleButton quizMode = modeButton("Trắc nghiệm");
    private final ToggleButton listMode = modeButton("Danh sách");
    private final StackPane modeContent = new StackPane();
    private final FlashcardPane flashcards = new FlashcardPane(this::refreshProgress);
    private final QuizPane quiz = new QuizPane();
    private final TableView<VocabWord> table = new TableView<>();
    private Topic currentTopic;

    public VocabularyView() {
        getStyleClass().add("learning-view");

        topicList.getItems().setAll(LearningContent.get().topics());
        topicList.getStyleClass().add("side-list");
        topicList.setPrefWidth(250);
        topicList.setCellFactory(lv -> new TopicCell());
        topicList.getSelectionModel().selectedItemProperty().addListener((obs, old, topic) -> {
            if (topic != null) openTopic(topic);
        });
        Label sideTitle = new Label("Chọn chủ đề");
        sideTitle.getStyleClass().add("side-title");
        VBox side = new VBox(8, sideTitle, topicList);
        VBox.setVgrow(topicList, Priority.ALWAYS);
        side.setPadding(new Insets(16, 0, 16, 16));
        setLeft(side);

        topicTitle.getStyleClass().add("section-title");
        topicSubtitle.getStyleClass().add("muted");
        HBox modes = new HBox(0, cardsMode, quizMode, listMode);
        modes.getStyleClass().add("segmented");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, new VBox(2, topicTitle, topicSubtitle), spacer, modes);
        header.getStyleClass().add("view-header");

        buildTable();
        modeGroup.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) { old.setSelected(true); return; }
            showMode();
        });
        cardsMode.setSelected(true);

        VBox center = new VBox(12, header, modeContent);
        VBox.setVgrow(modeContent, Priority.ALWAYS);
        center.setPadding(new Insets(16));
        setCenter(center);

        if (!topicList.getItems().isEmpty()) topicList.getSelectionModel().select(0);
    }

    private ToggleButton modeButton(String text) {
        ToggleButton b = new ToggleButton(text);
        b.setToggleGroup(modeGroup);
        b.getStyleClass().add("segment");
        return b;
    }

    private void openTopic(Topic topic) {
        currentTopic = topic;
        topicTitle.setText(topic.nameVi());
        refreshProgress();
        flashcards.setTopic(topic);
        table.getItems().setAll(topic.words());
        showMode();
    }

    private void showMode() {
        if (currentTopic == null) return;
        if (cardsMode.isSelected()) {
            modeContent.getChildren().setAll(flashcards);
        } else if (quizMode.isSelected()) {
            flashcards.leave();
            quiz.start(currentTopic);
            modeContent.getChildren().setAll(quiz);
        } else {
            flashcards.leave();
            modeContent.getChildren().setAll(table);
        }
    }

    private void refreshProgress() {
        if (currentTopic == null) return;
        topicSubtitle.setText(currentTopic.nameEn() + "  ·  " + currentTopic.words().size() + " từ  ·  đã thuộc "
                + AppServices.PROGRESS.learnedCount(currentTopic) + "/" + currentTopic.words().size());
        topicList.refresh();
        table.refresh();
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(column("Từ", 130, VocabWord::word));
        table.getColumns().add(column("Phiên âm", 130, VocabWord::ipa));
        table.getColumns().add(column("Loại", 60, VocabWord::type));
        table.getColumns().add(column("Nghĩa", 180, VocabWord::meaningVi));
        table.getColumns().add(column("Ví dụ", 260, VocabWord::example));
        table.getColumns().add(column("Đã thuộc", 80,
                w -> AppServices.PROGRESS.isLearned(w) ? "✓" : ""));
        table.setPlaceholder(new Label("Chưa có từ nào."));
        table.setRowFactory(tv -> {
            TableRow<VocabWord> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    flashcards.showWord(row.getItem());
                    cardsMode.setSelected(true);
                }
            });
            return row;
        });
        table.setTooltip(new javafx.scene.control.Tooltip("Nhấp đúp vào một từ để mở thẻ học."));
    }

    private static TableColumn<VocabWord, String> column(String title, double width,
                                                         java.util.function.Function<VocabWord, String> getter) {
        TableColumn<VocabWord, String> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setCellValueFactory(c -> new SimpleStringProperty(getter.apply(c.getValue())));
        return col;
    }

    private static class TopicCell extends ListCell<Topic> {
        @Override
        protected void updateItem(Topic topic, boolean empty) {
            super.updateItem(topic, empty);
            if (empty || topic == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            Label name = new Label(topic.nameVi());
            name.getStyleClass().add("item-title");
            int learned = AppServices.PROGRESS.learnedCount(topic);
            Label sub = new Label(topic.nameEn() + "  ·  " + learned + "/" + topic.words().size());
            sub.getStyleClass().add("item-sub");
            javafx.scene.control.ProgressBar bar = new javafx.scene.control.ProgressBar(
                    topic.words().isEmpty() ? 0 : learned / (double) topic.words().size());
            bar.getStyleClass().add("mini-progress");
            bar.setMaxWidth(Double.MAX_VALUE);
            VBox box = new VBox(3, name, sub, bar);
            setGraphic(box);
            setText(null);
        }
    }
}
