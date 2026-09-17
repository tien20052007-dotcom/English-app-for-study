package com.study.english;

import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;

public class TextToSpeechHelper {
    private static WebView webView;

    public static void speak(String text) {
        if (text == null || text.isBlank()) {
            return;
        }

        Platform.runLater(() -> {
            if (webView == null) {
                webView = new WebView();
                WebEngine engine = webView.getEngine();
                engine.loadContent("<html><body></body></html>");
                engine.getLoadWorker().stateProperty().addListener((obs, oldState, newState) -> {
                    if (newState == Worker.State.SUCCEEDED) {
                        executeSpeak(engine, text);
                    }
                });
            } else {
                executeSpeak(webView.getEngine(), text);
            }
        });
    }

    private static void executeSpeak(WebEngine engine, String text) {
        String escaped = text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
        String script = "if (window.speechSynthesis) { var u = new SpeechSynthesisUtterance(\"" + escaped + "\"); speechSynthesis.speak(u);} else { console.log('Speech API không được hỗ trợ'); }";
        engine.executeScript(script);
    }
}
