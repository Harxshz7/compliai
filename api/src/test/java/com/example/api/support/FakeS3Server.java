package com.example.api.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Minimal in-process S3-compatible HTTP server for tests. It accepts path-style
 * bucket/object requests from the AWS SDK: HEAD/PUT bucket, PUT/GET/HEAD/DELETE
 * object. It does not verify signatures, so presigned URLs work too.
 */
public final class FakeS3Server {

    public record StoredObject(byte[] data, String contentType, String encryption) {
    }

    private final HttpServer server;
    private final Map<String, StoredObject> objects = new ConcurrentHashMap<>();
    private final AtomicInteger putCount = new AtomicInteger();

    public FakeS3Server() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "fake-s3");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
    }

    public String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }

    public int putCount() {
        return putCount.get();
    }

    public StoredObject object(String bucket, String key) {
        return objects.get(bucket + "/" + key);
    }

    public boolean hasObject(String bucket, String key) {
        return objects.containsKey(bucket + "/" + key);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            String trimmed = path.startsWith("/") ? path.substring(1) : path;
            int slash = trimmed.indexOf('/');
            String bucket = slash < 0 ? trimmed : trimmed.substring(0, slash);
            String key = slash < 0 ? "" : trimmed.substring(slash + 1);

            if (key.isEmpty()) {
                if ("PUT".equals(method)) {
                    drain(exchange.getRequestBody());
                }
                exchange.sendResponseHeaders(200, -1);
                return;
            }

            String fullKey = bucket + "/" + key;
            switch (method) {
                case "PUT" -> {
                    byte[] body = readBody(exchange);
                    String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
                    String encryption = exchange.getRequestHeaders()
                            .getFirst("x-amz-server-side-encryption");
                    objects.put(fullKey, new StoredObject(body,
                            contentType == null ? "application/octet-stream" : contentType,
                            encryption));
                    putCount.incrementAndGet();
                    exchange.getResponseHeaders().set("ETag", "\"" + md5Hex(body) + "\"");
                    exchange.sendResponseHeaders(200, -1);
                }
                case "GET" -> {
                    StoredObject stored = objects.get(fullKey);
                    if (stored == null) {
                        sendNotFound(exchange, method);
                        return;
                    }
                    exchange.getResponseHeaders().set("Content-Type", stored.contentType());
                    exchange.getResponseHeaders().set("ETag", "\"" + md5Hex(stored.data()) + "\"");
                    exchange.sendResponseHeaders(200, stored.data().length);
                    exchange.getResponseBody().write(stored.data());
                }
                case "HEAD" -> {
                    StoredObject stored = objects.get(fullKey);
                    if (stored == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    exchange.getResponseHeaders().set("Content-Type", stored.contentType());
                    exchange.getResponseHeaders().set("ETag", "\"" + md5Hex(stored.data()) + "\"");
                    exchange.getResponseHeaders().set("Content-Length",
                            String.valueOf(stored.data().length));
                    exchange.sendResponseHeaders(200, -1);
                }
                case "DELETE" -> {
                    objects.remove(fullKey);
                    exchange.sendResponseHeaders(204, -1);
                }
                default -> exchange.sendResponseHeaders(405, -1);
            }
        } catch (RuntimeException ex) {
            exchange.sendResponseHeaders(500, -1);
        } finally {
            exchange.close();
        }
    }

    private static String md5Hex(byte[] data) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("MD5");
            return java.util.HexFormat.of().formatHex(digest.digest(data));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("MD5 is not available", ex);
        }
    }

    private static void sendNotFound(HttpExchange exchange, String method) throws IOException {
        if ("HEAD".equals(method)) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }
        byte[] body = "<Error><Code>NoSuchKey</Code></Error>"
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/xml");
        exchange.sendResponseHeaders(404, body.length);
        exchange.getResponseBody().write(body);
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        byte[] raw = exchange.getRequestBody().readAllBytes();
        String sha = exchange.getRequestHeaders().getFirst("x-amz-content-sha256");
        String encoding = exchange.getRequestHeaders().getFirst("Content-Encoding");
        boolean chunked = (sha != null && sha.startsWith("STREAMING-"))
                || (encoding != null && encoding.contains("aws-chunked"));
        return chunked ? decodeAwsChunked(raw) : raw;
    }

    /** Decodes AWS chunked signing format: sizes in hex followed by signed chunks. */
    private static byte[] decodeAwsChunked(byte[] raw) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int pos = 0;
        while (pos < raw.length) {
            int lineEnd = indexOfCrlf(raw, pos);
            if (lineEnd < 0) {
                break;
            }
            String line = new String(raw, pos, lineEnd - pos, StandardCharsets.US_ASCII);
            int semicolon = line.indexOf(';');
            String sizeText = (semicolon >= 0 ? line.substring(0, semicolon) : line).trim();
            int size;
            try {
                size = Integer.parseInt(sizeText, 16);
            } catch (NumberFormatException ex) {
                break;
            }
            pos = lineEnd + 2;
            if (size == 0) {
                break;
            }
            int end = Math.min(pos + size, raw.length);
            out.write(raw, pos, end - pos);
            pos = end;
            if (pos + 2 <= raw.length && raw[pos] == '\r' && raw[pos + 1] == '\n') {
                pos += 2;
            }
        }
        return out.toByteArray();
    }

    private static int indexOfCrlf(byte[] bytes, int from) {
        for (int i = from; i + 1 < bytes.length; i++) {
            if (bytes[i] == '\r' && bytes[i + 1] == '\n') {
                return i;
            }
        }
        return -1;
    }

    private static void drain(InputStream stream) throws IOException {
        stream.readAllBytes();
    }
}
