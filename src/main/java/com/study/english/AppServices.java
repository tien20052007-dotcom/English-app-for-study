package com.study.english;

import com.study.english.data.ProgressStore;

/** Shared, app-wide services used by the different learning screens. */
public final class AppServices {
    public static final AudioRecorder RECORDER = new AudioRecorder();
    public static final ProgressStore PROGRESS = new ProgressStore();

    private static volatile String host = "127.0.0.1";
    private static volatile int port = AppLauncher.ACTUAL_SERVER_PORT;

    private AppServices() {}

    public static void setServer(String newHost, int newPort) {
        host = newHost;
        port = newPort;
    }

    public static ServerApiClient api() {
        return new ServerApiClient(host, port);
    }

    public static void runBackground(Runnable task) {
        Thread thread = new Thread(task, "client-background");
        thread.setDaemon(true);
        thread.start();
    }
}
