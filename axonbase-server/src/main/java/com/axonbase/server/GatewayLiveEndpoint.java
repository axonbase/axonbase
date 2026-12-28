package com.axonbase.server;

import com.axonbase.core.shard.GatewaySession;
import com.axonbase.core.shard.ShardGateway;
import com.axonbase.core.shard.ShardInfo;
import com.axonbase.core.shard.ShardMessages;
import com.axonbase.parser.AxonQl;
import com.axonbase.parser.ast.Statement;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.WebSocketAdapter;
import org.eclipse.jetty.websocket.api.WriteCallback;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Um cliente WebSocket do gateway (piloto experimental de shards): aceita só o necessário para uma assinatura
 * {@code LIVE SELECT} e a repassa ao líder do shard dono da chave. Os avisos voltam como o nó os manda.
 *
 * <p>A assinatura não sobrevive a troca de líder, movimentação de slots ou queda do nó: o gateway fecha a conexão com
 * {@value #RESUBSCRIBE} e o cliente assina de novo (e relê o que perdeu no intervalo).</p>
 */
final class GatewayLiveEndpoint extends WebSocketAdapter {

    /** Reinício do serviço: o cliente deve reconectar. */
    static final int RESUBSCRIBE = 1012;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final long CHECK_MILLIS = 1000;
    /** Avisos esperando um cliente lento antes de o gateway desistir dele. */
    private static final int PENDING_LIMIT = 1000;
    /** Conferências seguidas sem o líder responder antes de fechar: uma falha isolada não derruba ninguém. */
    private static final int MISSES_LIMIT = 2;

    private final ShardGateway gateway;
    private final List<String> signin;
    private final HttpClient http;
    private final ScheduledExecutorService checks;

    private String namespace;
    private String database;
    private String authorization;
    private volatile Upstream upstream;
    private ScheduledFuture<?> check;
    private final Outbox outbox = new Outbox(this::write, PENDING_LIMIT, this::abandon);
    private final AtomicBoolean checking = new AtomicBoolean();
    private final AtomicBoolean finished = new AtomicBoolean();
    private final Runnable onFinish;
    private int misses;

    GatewayLiveEndpoint(ShardGateway gateway, List<String> signin, HttpClient http, ScheduledExecutorService checks,
                        String authorization, Runnable onFinish) {
        this.onFinish = onFinish;
        this.gateway = gateway;
        this.signin = signin;
        this.http = http;
        this.checks = checks;
        this.authorization = authorization;
    }

    @Override
    public void onWebSocketText(String message) {
        AxonValue id = AxonValue.nul();
        try {
            Map<String, AxonValue> frame = AxonJson.parseDocument(message).asObject();
            id = frame.getOrDefault("id", id);
            String method = frame.containsKey("method") ? frame.get("method").asString() : "";
            List<AxonValue> params = frame.containsKey("params") && frame.get("params").isArray()
                ? frame.get("params").asArray() : List.of();
            switch (method) {
                case "signin" -> result(id, signin(params));
                case "authenticate" -> {
                    authorization = "Bearer " + params.get(0).asString();
                    result(id, AxonValue.nul());
                }
                case "use" -> result(id, use(params));
                case "query" -> subscribe(id, message, params);
                case "kill" -> kill(id, message);
                default -> error(id, "no gateway o WebSocket aceita só signin, authenticate, use, query e kill");
            }
        } catch (RuntimeException e) {
            error(id, e.getMessage());
        }
    }

    private AxonValue signin(List<AxonValue> params) {
        String body = AxonJson.write(params.get(0));
        for (String endpoint : signin) {
            try {
                HttpResponse<String> answer = http.send(HttpRequest.newBuilder(
                        URI.create(endpoint.replaceAll("/+$", "") + "/signin")).timeout(TIMEOUT)
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
                if (answer.statusCode() != 200) {
                    throw new IllegalArgumentException("credenciais inválidas");
                }
                AxonValue token = AxonJson.parseDocument(answer.body()).asObject().get("token");
                authorization = "Bearer " + token.asString();
                return token;
            } catch (IOException unreachable) {
                // tenta o próximo nó
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IllegalStateException("shard base inalcançável");
    }

    private AxonValue use(List<AxonValue> params) {
        if (upstream != null) {
            throw new IllegalStateException("encerre a assinatura antes de trocar de banco de dados");
        }
        if (params.size() > 0 && params.get(0).isString()) {
            namespace = params.get(0).asString();
        }
        if (params.size() > 1 && params.get(1).isString()) {
            database = params.get(1).asString();
        }
        Map<String, AxonValue> out = new LinkedHashMap<>();
        out.put("namespace", AxonValue.str(namespace == null ? "" : namespace));
        out.put("database", AxonValue.str(database == null ? "" : database));
        return AxonValue.object(out);
    }

    private void subscribe(AxonValue id, String message, List<AxonValue> params) {
        if (upstream != null) {
            throw new IllegalStateException("uma assinatura por conexão");
        }
        List<Statement> statements = AxonQl.parse(params.get(0).asString()).statements();
        if (statements.size() != 1 || !(statements.get(0) instanceof Statement.Live live)) {
            throw new IllegalArgumentException("o WebSocket do gateway só executa um LIVE SELECT; use /sql");
        }
        Map<String, AxonValue> vars = params.size() > 1 && params.get(1).isObject()
            ? params.get(1).asObject() : Map.of();
        GatewaySession session = session(vars);
        ShardInfo shard = gateway.liveShard(session, live);
        Upstream next = new Upstream(shard, leader(shard));
        boolean keep = false;
        try {
            // o banco vem antes: o nó confere o escopo do token contra o banco escolhido
            requireResult(next.call(request("use", text(namespace), text(database))));
            if (authorization != null && authorization.startsWith("Bearer ")) {
                requireResult(next.call(request("authenticate", AxonValue.str(authorization.substring(7)))));
            }
            String reply = next.call(message);
            keep = AxonJson.parseDocument(reply).asObject().containsKey("result");
            if (keep) {
                upstream = next;
                check = checks.scheduleWithFixedDelay(() -> startCheck(next, vars, live),
                    CHECK_MILLIS, CHECK_MILLIS, TimeUnit.MILLISECONDS);
            }
            send(reply);
        } finally {
            if (!keep) {
                next.close();
            }
        }
    }

    private GatewaySession session(Map<String, AxonValue> vars) {
        GatewaySession session = new GatewaySession(namespace, database, authorization);
        session.vars().putAll(vars);
        return session;
    }

    private void kill(AxonValue id, String message) {
        Upstream current = upstream;
        if (current == null) {
            result(id, AxonValue.bool(false));
            return;
        }
        String reply = current.call(message);
        release();
        send(reply);
    }

    /** Cada conferência corre na própria thread: um cliente ou nó lento não atrasa os outros. */
    private void startCheck(Upstream current, Map<String, AxonValue> vars, Statement.Live live) {
        if (checking.compareAndSet(false, true)) {
            Thread.ofVirtual().start(() -> {
                try {
                    verify(current, session(vars), live);
                } finally {
                    checking.set(false);
                }
            });
        }
    }

    /** Fecha a conexão quando o nó assinado deixou de ser o lugar certo. */
    private void verify(Upstream current, GatewaySession session, Statement.Live live) {
        // o líder primeiro: ler o mapa pode esperar o prazo inteiro quando o grupo de metadados está sem maioria
        if (!leads(current)) {
            if (++misses < MISSES_LIMIT) {
                return;
            }
        } else {
            misses = 0;
            try {
                if (gateway.liveShard(session, live).id().equals(current.shard.id())) {
                    ping(current);
                    return;
                }
            } catch (RuntimeException e) {
                // a chave não tem mais um dono único, ou o mapa não pôde ser lido
            }
        }
        drop(current);
    }

    /** O ping mantém as duas pontas abertas enquanto não há avisos. */
    private void ping(Upstream current) {
        current.socket.sendPing(ByteBuffer.allocate(0));
        try {
            if (isConnected()) {
                getRemote().sendPing(ByteBuffer.allocate(0));
            }
        } catch (IOException gone) {
            release();
        }
    }

    private void drop(Upstream current) {
        if (upstream != current) {
            return;
        }
        release();
        Session client = getSession();
        if (client != null && client.isOpen()) {
            client.close(RESUBSCRIBE, "assine de novo");
        }
    }

    private synchronized void release() {
        Upstream current = upstream;
        upstream = null;
        if (check != null) {
            check.cancel(false);
            check = null;
        }
        if (current != null) {
            current.close();
        }
    }

    private String leader(ShardInfo shard) {
        for (String endpoint : shard.endpoints()) {
            if (shard.endpoints().size() == 1 || ready(endpoint).contains("\"LEADER\"")) {
                return endpoint;
            }
        }
        throw new IllegalStateException(ShardMessages.get("shard_unavailable", shard.id(), "sem líder"));
    }

    private boolean leads(Upstream current) {
        // shard de um nó só não elege ninguém: basta ele estar pronto
        String answer = ready(current.endpoint);
        return current.shard.endpoints().size() == 1 ? !answer.isEmpty() : answer.contains("\"LEADER\"");
    }

    /**
     * A resposta de {@code /ready}, ou vazio quando o nó não está pronto. Um líder sem maioria não renuncia: continua
     * a se declarar líder, mas responde 503.
     */
    private String ready(String endpoint) {
        try {
            HttpResponse<String> answer = http.send(HttpRequest.newBuilder(
                    URI.create(endpoint.replaceAll("/+$", "") + "/ready")).timeout(Duration.ofSeconds(2)).build(),
                HttpResponse.BodyHandlers.ofString());
            return answer.statusCode() == 200 ? answer.body() : "";
        } catch (IOException down) {
            return "";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        }
    }

    private static AxonValue text(String value) {
        return value == null ? AxonValue.nul() : AxonValue.str(value);
    }

    private static String request(String method, AxonValue... params) {
        Map<String, AxonValue> frame = new LinkedHashMap<>();
        frame.put("id", AxonValue.str("gateway"));
        frame.put("method", AxonValue.str(method));
        frame.put("params", AxonValue.array(List.of(params)));
        return AxonJson.write(AxonValue.object(frame));
    }

    private static void requireResult(String reply) {
        Map<String, AxonValue> frame = AxonJson.parseDocument(reply).asObject();
        if (!frame.containsKey("result")) {
            throw new IllegalStateException(frame.containsKey("error")
                ? frame.get("error").asObject().get("message").asString() : reply);
        }
    }

    private void result(AxonValue id, AxonValue value) {
        Map<String, AxonValue> frame = new LinkedHashMap<>();
        frame.put("id", id);
        frame.put("result", value);
        send(AxonJson.write(AxonValue.object(frame)));
    }

    private void error(AxonValue id, String detail) {
        Map<String, AxonValue> error = new LinkedHashMap<>();
        error.put("code", AxonValue.num(-32003));
        error.put("message", AxonValue.str(String.valueOf(detail)));
        Map<String, AxonValue> frame = new LinkedHashMap<>();
        frame.put("id", id);
        frame.put("error", AxonValue.object(error));
        send(AxonJson.write(AxonValue.object(frame)));
    }

    private void send(String payload) {
        outbox.send(payload);
    }

    private void write(String payload, Runnable done) {
        if (!isConnected()) {
            done.run();
            return;
        }
        getRemote().sendString(payload, new WriteCallback() {
            @Override
            public void writeSuccess() {
                done.run();
            }

            @Override
            public void writeFailed(Throwable cause) {
                done.run();
            }
        });
    }

    /** O cliente não está lendo: corta a conexão em vez de acumular. */
    private void abandon() {
        release();
        Session client = getSession();
        if (client != null) {
            client.disconnect();
        }
    }

    private void finish() {
        release();
        if (finished.compareAndSet(false, true)) {
            onFinish.run();
        }
    }

    @Override
    public void onWebSocketClose(int status, String reason) {
        finish();
        super.onWebSocketClose(status, reason);
    }

    @Override
    public void onWebSocketError(Throwable cause) {
        finish();
        super.onWebSocketError(cause);
    }

    /** A conexão do gateway com o nó líder. */
    private final class Upstream implements WebSocket.Listener {

        final ShardInfo shard;
        final String endpoint;
        final WebSocket socket;
        private final LinkedBlockingQueue<String> replies = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();
        private volatile boolean closing;

        Upstream(ShardInfo shard, String endpoint) {
            this.shard = shard;
            this.endpoint = endpoint;
            URI target = URI.create(endpoint.replaceFirst("^http", "ws").replaceAll("/+$", "") + "/rpc/ws");
            try {
                this.socket = http.newWebSocketBuilder().connectTimeout(TIMEOUT).buildAsync(target, this)
                    .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ShardMessages.get("shard_unavailable", shard.id(), "interrompido"), e);
            } catch (ExecutionException | TimeoutException e) {
                throw new IllegalStateException(ShardMessages.get("shard_unavailable", shard.id(), e.getMessage()), e);
            }
        }

        String call(String frame) {
            socket.sendText(frame, true);
            try {
                String reply = replies.poll(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                if (reply == null) {
                    throw new IllegalStateException(ShardMessages.get("shard_unavailable", shard.id(), "sem resposta"));
                }
                return reply;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ShardMessages.get("shard_unavailable", shard.id(), "interrompido"), e);
            }
        }

        void close() {
            closing = true;
            // o nó encerra as assinaturas da conexão que cai
            socket.abort();
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                String frame = partial.toString();
                partial.setLength(0);
                if (frame.startsWith("{\"notification\"")) {
                    send(frame);
                } else if (frame.contains("\"result\"") || frame.contains("\"error\"")) {
                    replies.add(frame);
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
            lost();
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            lost();
        }

        private void lost() {
            if (!closing) {
                drop(this);
            }
        }
    }
}
