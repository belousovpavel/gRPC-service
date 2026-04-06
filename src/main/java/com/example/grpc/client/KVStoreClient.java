package com.example.grpc.client;

import com.example.grpc.proto.*;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

import java.util.Iterator;
import java.util.concurrent.TimeUnit;

public class KVStoreClient {
    private final KVStoreServiceGrpc.KVStoreServiceBlockingStub blockingStub;
    private final ManagedChannel channel;

    public KVStoreClient(String host, int port) {
        this.channel = ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build();
        this.blockingStub = KVStoreServiceGrpc.newBlockingStub(channel);
    }

    public void put(String key, String value) {
        PutRequest request = PutRequest.newBuilder()
                .setKey(key)
                .setValue(value != null ? com.google.protobuf.ByteString.copyFromUtf8(value) : com.google.protobuf.ByteString.EMPTY)
                .build();
        PutResponse response = blockingStub.put(request);
        System.out.println("Put result: " + response.getSuccess() + " - " + response.getMessage());
    }

    public void putBytes(String key, byte[] value) {
        PutRequest request = PutRequest.newBuilder()
                .setKey(key)
                .setValue(value != null ? com.google.protobuf.ByteString.copyFrom(value) : com.google.protobuf.ByteString.EMPTY)
                .build();
        PutResponse response = blockingStub.put(request);
        System.out.println("Put result: " + response.getSuccess() + " - " + response.getMessage());
    }

    public String get(String key) {
        GetRequest request = GetRequest.newBuilder()
                .setKey(key)
                .build();
        GetResponse response = blockingStub.get(request);
        if (response.getFound()) {
            return response.getValue().toStringUtf8();
        }
        return null;
    }

    public byte[] getBytes(String key) {
        GetRequest request = GetRequest.newBuilder()
                .setKey(key)
                .build();
        GetResponse response = blockingStub.get(request);
        if (response.getFound()) {
            return response.getValue().toByteArray();
        }
        return null;
    }

    public void delete(String key) {
        DeleteRequest request = DeleteRequest.newBuilder()
                .setKey(key)
                .build();
        DeleteResponse response = blockingStub.delete(request);
        System.out.println("Delete result: " + response.getSuccess());
    }

    public void range(String from, String to) {
        RangeRequest request = RangeRequest.newBuilder()
                .setKeySince(from)
                .setKeyTo(to)
                .build();
        Iterator<RangeResponse> iterator = blockingStub.range(request);
        int count = 0;
        System.out.println("Range results from '" + from + "' to '" + to + "':");
        while (iterator.hasNext()) {
            RangeResponse response = iterator.next();
            String value = response.getValue().isEmpty() ? "null" : response.getValue().toStringUtf8();
            System.out.println("  Key: " + response.getKey() + ", Value: " + value);
            count++;
        }
        System.out.println("Total records in range: " + count);
    }

    public long count() {
        CountResponse response = blockingStub.count(EmptyRequest.newBuilder().build());
        return response.getCount();
    }

    public void shutdown() throws InterruptedException {
        channel.shutdown().awaitTermination(5, TimeUnit.SECONDS);
    }

    public static void main(String[] args) {
        KVStoreClient client = new KVStoreClient("localhost", 8080);

        try {
            System.out.println("=== Testing KVStore Service ===");

            // PUT operations
            System.out.println("\n1. PUT operations:");
            client.put("key1", "Hello World");
            client.put("key2", "Tarantool gRPC");
            client.put("key3", null);
            client.putBytes("key4", "Binary data".getBytes());

            // GET operations
            System.out.println("\n2. GET operations:");
            System.out.println("  key1 = " + client.get("key1"));
            System.out.println("  key2 = " + client.get("key2"));
            System.out.println("  key3 = " + client.get("key3"));
            System.out.println("  key4 = " + new String(client.getBytes("key4")));
            System.out.println("  nonexistent = " + client.get("nonexistent"));

            // COUNT
            System.out.println("\n3. COUNT: " + client.count());

            // RANGE
            System.out.println("\n4. RANGE:");
            client.range("key1", "key4");

            // DELETE
            System.out.println("\n5. DELETE key1:");
            client.delete("key1");

            // COUNT after delete
            System.out.println("\n6. COUNT after delete: " + client.count());

            // Verify delete
            System.out.println("\n7. Verify delete:");
            System.out.println("  key1 = " + client.get("key1"));

        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            try {
                client.shutdown();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }
}
