package com.study.english;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class ClientApp extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/study/english/main.fxml"));
        Parent root = loader.load();
        Scene scene = new Scene(root);
        scene.getStylesheets().add(getClass().getResource("/com/study/english/styles.css").toExternalForm());
        stage.setTitle("English Study");
        stage.setScene(scene);
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        stage.setWidth(1180);
        stage.setHeight(800);
        stage.show();
    }

    @Override
    public void stop() {
        TextToSpeechHelper.stop();
        AppServices.RECORDER.cancel();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
