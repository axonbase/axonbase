package com.axonbase.server;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Um cliente WebSocket de teste: separa respostas de avisos e guarda o código com que a conexão fechou. */
final class RpcSocket implements AutoCloseable, WebSocket.Listener {

    final BlockingQueue<String> replies = new LinkedBlockingQueue<>();
    final BlockingQueue<String> notifications = new LinkedBlockingQueue<>();
    final BlockingQueue<Integer> closed = new LinkedBlockingQueue<>();
    private final StringBuilder partial = new StringBuilder();
    private WebSocket socket;

    static RpcSocket open(int port) throws Exception {
        RpcSocket client = new RpcSocket();
        client.socket = HttpClient.newHttpClient().newWebSocketBuilder()
            .buildAsync(URI.create("ws://127.0.0.1:" + port + "/rpc/ws"), client).get(10, TimeUnit.SECONDS);
        return client;
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        partial.append(data);
        if (last) {
            String frame = partial.toString();
            partial.setLength(0);
            if (frame.startsWith("{\"notification\"")) {
                notifications.add(frame);
            } else if (frame.contains("\"result\"") || frame.contains("\"error\"")) {
                replies.add(frame);
            }
        }
        ws.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
        closed.add(status);
        return null;
    }

    String call(String method, String params) throws InterruptedException {
        socket.sendText("{\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}", true);
        String reply = replies.poll(20, TimeUnit.SECONDS);
        if (reply == null) {
            throw new AssertionError("sem resposta a " + method);
        }
        return reply;
    }

    String notification(int seconds) throws InterruptedException {
        return notifications.poll(seconds, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        socket.abort();
    }
}
