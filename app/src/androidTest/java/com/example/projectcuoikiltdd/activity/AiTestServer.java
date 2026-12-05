package com.example.projectcuoikiltdd.activity;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import com.example.projectcuoikiltdd.BuildConfig;

/** Real HTTP fixture on the device; never calls Gemini or uses a real API key. */
final class AiTestServer implements Closeable {
    static final class Reply {
        final int status;
        final String body;
        final CountDownLatch release = new CountDownLatch(0);
        CountDownLatch gate = release;
        final CountDownLatch completed = new CountDownLatch(1);
        String retryAfter;
        boolean disconnect;

        Reply(int status, String body) { this.status = status; this.body = body; }
        Reply hold() { gate = new CountDownLatch(1); return this; }
    }

    static final class Request {
        final String path;
        final String body;
        Request(String path, String body) { this.path = path; this.body = body; }
        JSONObject json() throws Exception { return new JSONObject(body); }
    }

    final BlockingQueue<Reply> replies = new LinkedBlockingQueue<>();
    final BlockingQueue<Request> requests = new LinkedBlockingQueue<>();
    final AtomicInteger calls = new AtomicInteger();
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private final ServerSocket listener;

    AiTestServer() throws Exception {
        URI base = URI.create(BuildConfig.API_BASE_URL);
        if (!"127.0.0.1".equals(base.getHost()) || base.getPort() != 18081) {
            throw new IllegalStateException("Build AiFlowTest with -PVIET_HANH_API_URL=http://127.0.0.1:18081");
        }
        ServerSocket bound = null;
        for (int attempt = 0; attempt < 20; attempt++) {
            ServerSocket candidate = new ServerSocket();
            candidate.setReuseAddress(true);
            try {
                candidate.bind(new InetSocketAddress("127.0.0.1", 18081));
                bound = candidate;
                break;
            } catch (java.net.BindException busy) {
                candidate.close();
                if (attempt == 19) throw busy;
                Thread.sleep(50);
            }
        }
        listener = bound;
        workers.execute(() -> {
            while (!listener.isClosed()) {
                try {
                    Socket socket = listener.accept();
                    try { workers.execute(() -> serve(socket)); }
                    catch (java.util.concurrent.RejectedExecutionException closing) { socket.close(); return; }
                } catch (java.io.IOException ignored) { return; }
            }
        });
    }

    private void serve(Socket socket) {
        Reply reply = null;
        try (Socket connection = socket) {
            connection.setSoTimeout(5000);
            InputStream input = connection.getInputStream();
            String first = line(input);
            if (first.isEmpty()) return;
            int length = 0;
            String header;
            while (!(header = line(input)).isEmpty()) {
                if (header.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) {
                    length = Integer.parseInt(header.substring(header.indexOf(':') + 1).trim());
                }
            }
            byte[] bytes = new byte[length];
            int offset = 0;
            while (offset < length) {
                int read = input.read(bytes, offset, length - offset);
                if (read < 0) throw new java.io.EOFException();
                offset += read;
            }
            reply = replies.poll(5, TimeUnit.SECONDS);
            if (reply == null) reply = new Reply(500, "{\"message\":\"Unexpected test request\",\"retryable\":false}");
            calls.incrementAndGet();
            requests.add(new Request(first.split(" ")[1], new String(bytes, StandardCharsets.UTF_8)));
            if (!reply.gate.await(60, TimeUnit.SECONDS) || reply.disconnect) return;
            byte[] body = reply.body.getBytes(StandardCharsets.UTF_8);
            String headers = "HTTP/1.1 " + reply.status + " Test\r\nContent-Type: application/json; charset=utf-8\r\n"
                    + "Content-Length: " + body.length + "\r\nConnection: close\r\n"
                    + (reply.retryAfter == null ? "" : "Retry-After: " + reply.retryAfter + "\r\n") + "\r\n";
            connection.getOutputStream().write(headers.getBytes(StandardCharsets.US_ASCII));
            connection.getOutputStream().write(body);
            connection.getOutputStream().flush();
        } catch (Exception ignored) {
            // Disconnects and timeouts are intentional fault scenarios.
        } finally {
            if (reply != null) reply.completed.countDown();
        }
    }

    private String line(InputStream input) throws Exception {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        int value;
        while ((value = input.read()) != -1 && value != '\n') {
            if (value != '\r') text.write(value);
        }
        return text.toString(StandardCharsets.US_ASCII.name());
    }

    Request takeRequest() throws Exception {
        Request request = requests.poll(8, TimeUnit.SECONDS);
        if (request == null) throw new AssertionError("No HTTP request received");
        return request;
    }

    @Override public void close() throws java.io.IOException {
        listener.close();
        workers.shutdownNow();
        try { workers.awaitTermination(2, TimeUnit.SECONDS); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
