package com.example.tarantool;

import org.tarantool.TarantoolClient;
import org.tarantool.TarantoolClientImpl;
import org.tarantool.TarantoolClientConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TarantoolConfig {
    private static final Logger logger = LoggerFactory.getLogger(TarantoolConfig.class);
    private static TarantoolClient client;

    public static synchronized TarantoolClient getClient() {
        if (client == null) {
            client = createClient();
        }
        return client;
    }

    private static TarantoolClient createClient() {
        TarantoolClientConfig config = new TarantoolClientConfig();
        config.username = "guest";
        config.password = "";
        config.connectionTimeout = 5000;
        config.retryCount = 3;

        logger.info("Creating Tarantool client connection to localhost:3301");

        return new TarantoolClientImpl("localhost:3301", config);
    }

    public static void closeClient() {
        if (client != null) {
            client.close();
            logger.info("Tarantool client closed");
        }
    }
}