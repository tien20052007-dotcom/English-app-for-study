




package com.study.english;

import com.study.english.server.ServerMain;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class AppLauncher {
    public static volatile int ACTUAL_SERVER_PORT = 8080;

    public static void main(String[] args) {
        int preferredPort = 8080;
        if (args.length > 0) {
            try { preferredPort = Integer.parseInt(args[0]); }
            catch (NumberFormatException ignored) {}
        }

        final int port = preferredPort;
        CountDownLatch serverReady = new CountDownLatch(1);

        Thread serverThread = new Thread(() -> {
            try {
                ACTUAL_SERVER_PORT = ServerMain.startAndGetPort(port);
            } catch (Exception ex) {
                System.err.println("Server khởi động thất bại: " + ex.getMessage());
            } finally {
                serverReady.countDown();
            }
        }, "server-launcher");
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            serverReady.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {}

        ClientApp.main(args);
        // The embedded HTTP server keeps non-daemon threads alive; quit once the window closes.
        System.exit(0);
    }
}
