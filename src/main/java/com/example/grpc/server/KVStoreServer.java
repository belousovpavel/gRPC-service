package com.example.grpc.server;

import com.example.grpc.service.KVStoreServiceImpl;
import com.example.tarantool.TarantoolConfig;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class KVStoreServer {
    private static final Logger logger = LoggerFactory.getLogger(KVStoreServer.class);

    private final int port;
    private final Server server;

    public KVStoreServer(int port) {
        this.port = port;
        this.server = ServerBuilder.forPort(port)
                .addService(new KVStoreServiceImpl())
                .build();
    }

    public void start() throws IOException {
        server.start();
        logger.info("gRPC server started on port {}", port);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutting down gRPC server...");
            try {
                KVStoreServer.this.stop();
            } catch (InterruptedException e) {
                logger.error("Error during shutdown: {}", e.getMessage());
            }
        }));
    }

    public void stop() throws InterruptedException {
        if (server != null) {
            server.shutdown().awaitTermination(30, TimeUnit.SECONDS);
        }
        TarantoolConfig.closeClient();
    }

    public void blockUntilShutdown() throws InterruptedException {
        if (server != null) {
            server.awaitTermination();
        }
    }

    public static void main(String[] args) {
        int port = 8080;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }

        try {
            KVStoreServer server = new KVStoreServer(port);
            server.start();
            server.blockUntilShutdown();
        } catch (IOException | InterruptedException e) {
            logger.error("Server error: {}", e.getMessage());
            System.exit(1);
        }
    }
}