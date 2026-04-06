package com.example.grpc.service;

import com.example.grpc.proto.*;
import com.example.tarantool.TarantoolConfig;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tarantool.TarantoolClient;
import org.tarantool.Iterator;

import java.util.*;

public class KVStoreServiceImpl extends KVStoreServiceGrpc.KVStoreServiceImplBase {

    private static final Logger logger = LoggerFactory.getLogger(KVStoreServiceImpl.class);
    private final TarantoolClient client;
    private final int spaceId;
    private final int indexId;

    public KVStoreServiceImpl() {
        this.client = TarantoolConfig.getClient();
        // В connector используются числовые ID для space и index
        this.spaceId = 512; // ID спейса KV (обычно первый пользовательский спейс имеет ID 512)
        this.indexId = 0;   // ID первичного индекса (обычно 0)
        initSpace();
    }

    private void initSpace() {
        try {
            // Проверяем существование спейса
            List<?> checkResult = client.syncOps().eval("return box.space.KV ~= nil");

            if (checkResult.isEmpty() || !(Boolean) checkResult.get(0)) {
                String createSpaceScript =
                        "box.schema.space.create('KV', { if_not_exists = true, engine = 'memtx' })\n" +
                                "box.space.KV:format({\n" +
                                "    {name = 'key', type = 'string'},\n" +
                                "    {name = 'value', type = 'varbinary', is_nullable = true}\n" +
                                "})\n" +
                                "box.space.KV:create_index('primary', {\n" +
                                "    type = 'tree',\n" +
                                "    parts = {'key'},\n" +
                                "    if_not_exists = true\n" +
                                "})\n" +
                                "return true";

                client.syncOps().eval(createSpaceScript);
                logger.info("Space KV created successfully");
            } else {
                logger.info("Space KV already exists");
            }
        } catch (Exception e) {
            logger.error("Failed to initialize space: {}", e.getMessage());
        }
    }

    @Override
    public void put(PutRequest request, StreamObserver<PutResponse> responseObserver) {
        try {
            String key = request.getKey();
            byte[] value = request.getValue().isEmpty() ? null : request.getValue().toByteArray();

            // Используем eval для простоты (работает всегда)
            String putScript =
                    "box.space.KV:replace{" +
                            "['key'] = ?, " +
                            "['value'] = ?" +
                            "}";

            client.syncOps().eval(putScript, key, value);

            responseObserver.onNext(PutResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("OK")
                    .build());
            responseObserver.onCompleted();

            logger.debug("Put operation completed for key: {}", key);

        } catch (Exception e) {
            logger.error("Error in put operation: {}", e.getMessage());
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to put key: " + e.getMessage())
                    .asRuntimeException());
        }
    }

    @Override
    public void get(GetRequest request, StreamObserver<GetResponse> responseObserver) {
        try {
            String key = request.getKey();

            // Используем eval для получения данных
            String getScript =
                    "local tuple = box.space.KV:select{?}[1]\n" +
                            "if tuple == nil then\n" +
                            "    return nil\n" +
                            "else\n" +
                            "    return tuple[2]\n" +
                            "end";

            List<?> result = client.syncOps().eval(getScript, key);

            GetResponse.Builder responseBuilder = GetResponse.newBuilder();

            if (result != null && !result.isEmpty() && result.get(0) != null) {
                byte[] value = (byte[]) result.get(0);
                if (value != null) {
                    responseBuilder.setValue(com.google.protobuf.ByteString.copyFrom(value));
                }
                responseBuilder.setFound(true);
            } else {
                responseBuilder.setFound(false);
            }

            responseObserver.onNext(responseBuilder.build());
            responseObserver.onCompleted();

        } catch (Exception e) {
            logger.error("Error in get operation for key {}: {}", request.getKey(), e.getMessage());
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to get key: " + e.getMessage())
                    .asRuntimeException());
        }
    }

    @Override
    public void delete(DeleteRequest request, StreamObserver<DeleteResponse> responseObserver) {
        try {
            String key = request.getKey();

            // Используем eval для удаления
            String deleteScript = "return box.space.KV:delete{?}";
            client.syncOps().eval(deleteScript, key);

            responseObserver.onNext(DeleteResponse.newBuilder()
                    .setSuccess(true)
                    .build());
            responseObserver.onCompleted();

            logger.debug("Delete operation completed for key: {}", key);

        } catch (Exception e) {
            logger.error("Error in delete operation: {}", e.getMessage());
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to delete key: " + e.getMessage())
                    .asRuntimeException());
        }
    }

    @Override
    public void range(RangeRequest request, StreamObserver<RangeResponse> responseObserver) {
        try {
            String keySince = request.getKeySince();
            String keyTo = request.getKeyTo();

            // eval с несколькими параметрами
            String rangeScript =
                    "local key_since = ...\n" +
                            "local key_to = ...\n" +
                            "local result = {}\n" +
                            "local iterator = box.space.KV:pairs()\n" +
                            "for tuple in iterator do\n" +
                            "    local key = tuple[1]\n" +
                            "    if key >= key_since and key <= key_to then\n" +
                            "        table.insert(result, {key = key, value = tuple[2]})\n" +
                            "    end\n" +
                            "    if key > key_to then\n" +
                            "        break\n" +
                            "    end\n" +
                            "end\n" +
                            "return result\n";

            List<?> results = client.syncOps().eval(rangeScript, keySince, keyTo);

            if (results != null && !results.isEmpty()) {
                for (Object item : results) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> tuple = (Map<String, Object>) item;
                    String key = (String) tuple.get("key");
                    byte[] value = (byte[]) tuple.get("value");

                    RangeResponse response = RangeResponse.newBuilder()
                            .setKey(key)
                            .setValue(value != null ?
                                    com.google.protobuf.ByteString.copyFrom(value) :
                                    com.google.protobuf.ByteString.EMPTY)
                            .build();

                    responseObserver.onNext(response);
                }
            }

            responseObserver.onCompleted();

        } catch (Exception e) {
            logger.error("Error in range operation: {}", e.getMessage());
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to execute range query: " + e.getMessage())
                    .asRuntimeException());
        }
    }

    @Override
    public void count(EmptyRequest request, StreamObserver<CountResponse> responseObserver) {
        try {
            List<?> result = client.syncOps().eval("return box.space.KV:count()");

            long count = 0;
            if (result != null && !result.isEmpty()) {
                count = ((Number) result.get(0)).longValue();
            }

            responseObserver.onNext(CountResponse.newBuilder()
                    .setCount(count)
                    .build());
            responseObserver.onCompleted();

            logger.debug("Count operation returned: {}", count);

        } catch (Exception e) {
            logger.error("Error in count operation: {}", e.getMessage());
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to get count: " + e.getMessage())
                    .asRuntimeException());
        }
    }
}