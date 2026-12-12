package com.axonbase.sdk;

import com.axonbase.common.Messages;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;

import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.http.HttpClientTransportOverHTTP;
import org.eclipse.jetty.io.ClientConnector;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.WebSocketAdapter;
import org.eclipse.jetty.websocket.client.WebSocketClient;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Cliente SDK de AxonBase sobre WebSocket (JSON-RPC), usando o cliente
 * WebSocket de Jetty. Ofrece {@code use}, {@code query}, {@code create},
 * {@code select}, {@code update} e {@code delete} de xeito síncrono.
 */
public final class Axon implements AutoCloseable {

    private static final String VERSION = "0.2.3";
    /** Teto de uma resposta; o padrão do WebSocket (64 KiB) derruba a conexão em consultas comuns. */
    private static final long MAX_RESPONSE_BYTES = 256L * 1024 * 1024;

    private final Map<Integer, CompletableFuture<String>> pending = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(0);
    private final WebSocketClient client;
    private volatile Session session;

    private Axon(WebSocketClient client) {
        this.client = client;
    }

    public static Axon connect(String url) {
        return connect(url, null, null);
    }

    public static Axon connect(String url, String keyStorePath, String keyStorePassword) {
        return connect(url, keyStorePath, keyStorePassword, null, null);
    }

    /** Connects with optional PKCS12 client identity and JKS server truststore. */
    public static Axon connect(String url, String keyStorePath, String keyStorePassword,
                               String trustStorePath, String trustStorePassword) {
        WebSocketClient client = null;
        try {
            if (url.startsWith("wss://")) {
                var ssl = new SslContextFactory.Client();
                if (keyStorePath != null && !keyStorePath.isBlank()) {
                    ssl.setKeyStorePath(keyStorePath);
                    ssl.setKeyStorePassword(keyStorePassword);
                    ssl.setKeyStoreType("PKCS12");
                }
                if (trustStorePath != null && !trustStorePath.isBlank()) {
                    ssl.setTrustStorePath(trustStorePath);
                    ssl.setTrustStorePassword(trustStorePassword);
                    ssl.setTrustStoreType("JKS");
                }
                var connector = new ClientConnector();
                connector.setSslContextFactory(ssl);
                var transport = new HttpClientTransportOverHTTP(connector);
                var httpClient = new HttpClient(transport);
                client = new WebSocketClient(httpClient);
            } else {
                client = new WebSocketClient();
            }
            client.setMaxTextMessageSize(MAX_RESPONSE_BYTES);
            client.start();
            Axon axon = new Axon(client);
            client.connect(new Holder(axon), URI.create(url)).get(30, TimeUnit.SECONDS);
            return axon;
        } catch (Exception e) {
            if (client != null) try { client.stop(); } catch (Exception ignored) {}
            throw new AxonSdkException(Messages.get("sdk_connect_failed", url, e.getClass().getName(), e.getMessage()), e);
        }
    }

    public String version() {
        return VERSION;
    }

    public void use(String ns, String db) {
        call("use", new Object[]{ns, db});
    }

    public AxonValue query(String sql) {
        return call("query", new Object[]{sql});
    }

    /** Runs a query binding {@code $name} parameters from the map. */
    public AxonValue query(String sql, Map<String, AxonValue> vars) {
        return call("query", new Object[]{sql, AxonValue.object(vars)});
    }

    /** Starts a local database transaction. */
    public void begin() {
        call("begin", new Object[]{});
    }

    /** Commits the current local database transaction. */
    public void commit() {
        call("commit", new Object[]{});
    }

    /** Rolls back the current local database transaction. */
    public void cancel() {
        call("cancel", new Object[]{});
    }

    /** Creates a stateful helper for a distributed SAGA. */
    public SagaTransaction saga(String name, String correlationId) {
        return new SagaTransaction(this, name, correlationId);
    }

    /** Joins an active SAGA while controlling only this client's local transaction. */
    public SagaParticipantTransaction sagaParticipant(String correlationId) {
        return new SagaParticipantTransaction(this, correlationId);
    }

    /** Runs work in a SAGA, committing on success and compensating on failure. */
    public <T> T inSaga(String name, String correlationId, Supplier<T> work) {
        try (SagaTransaction saga = saga(name, correlationId)) {
            saga.begin();
            T result = work.get();
            saga.commit();
            return result;
        }
    }

    /** Runs work in a SAGA, committing on success and compensating on failure. */
    public void inSaga(String name, String correlationId, Runnable work) {
        inSaga(name, correlationId, () -> {
            work.run();
            return null;
        });
    }

    public AxonValue create(String table, AxonValue content) {
        return query("CREATE " + quoteIdent(table) + " CONTENT " + AxonJson.write(content));
    }

    public AxonValue select(String sql) {
        return query(sql);
    }

    public AxonValue update(String table, String setClause, String whereClause) {
        return query("UPDATE " + quoteIdent(table) + " SET " + setClause + " WHERE " + whereClause);
    }

    public AxonValue delete(String table, String whereClause) {
        return query("DELETE " + quoteIdent(table) + " WHERE " + whereClause);
    }

    private static String quoteIdent(String name) {
        // Identifier quoting: wrap in backticks, escape embedded backticks
        return "`" + name.replace("`", "``") + "`";
    }

    public String signin(String user, String pass) {
        AxonValue token = call("signin", new Object[]{Map.of("user", user, "pass", pass)});
        String jwt = token.isString() ? token.asString() : null;
        if (jwt != null) {
            credentials = jwt;
        }
        return jwt;
    }

    /** Validates a JWT explicitly on the server. */
    public void authenticate(String token) {
        call("authenticate", new Object[]{token});
        credentials = token;
    }

    public record CertificateChallenge(String id, String challenge, String expiresAt) {
    }

    public record CertificateCompletion(String id, String challenge, String store, String user,
                                        List<String> chain, String signature) {
    }

    /** Starts a certificate proof-of-possession challenge. */
    public CertificateChallenge certificateBegin(String store) {
        AxonValue result = call("certificate.begin", new Object[]{Map.of("store", store)});
        if (!result.isObject()) {
            throw new AxonSdkException(Messages.get("sdk_certificate_begin_response_invalid"));
        }
        Map<String, AxonValue> value = result.asObject();
        return new CertificateChallenge(value.get("id").asString(), value.get("challenge").asString(),
            value.get("expires_at").asString());
    }

    /** Completes a certificate proof and returns a temporary credential. */
    public String certificateComplete(CertificateCompletion completion) {
        AxonValue result = call("certificate.complete", new Object[]{Map.of(
            "id", completion.id(), "challenge", completion.challenge(), "store", completion.store(),
            "user", completion.user(), "chain", completion.chain(), "signature", completion.signature())});
        if (!result.isString()) {
            throw new AxonSdkException(Messages.get("sdk_certificate_complete_response_invalid"));
        }
        return result.asString();
    }

    // ------------------------------------------------------------------
    // Live queries
    // ------------------------------------------------------------------

    /** Recetor das mudanças de uma live query. */
    @FunctionalInterface
    public interface LiveHandler {
        /**
         * @param id     identificador da live query
         * @param action CREATE, UPDATE ou DELETE
         * @param result registro afetado (ou as operações de patch, no modo diff)
         */
        void onChange(String id, String action, AxonValue result);
    }

    private static final int MAX_EARLY_NOTES = 1024;

    private final Map<String, LiveHandler> liveHandlers = new ConcurrentHashMap<>();
    private final Map<String, java.util.List<AxonValue>> earlyNotes = new ConcurrentHashMap<>();

    /** Observa uma tabela e devolve o id da live query. */
    public String live(String table, LiveHandler handler) {
        return live(table, false, handler);
    }

    /**
     * Observa uma tabela. Com {@code diff = true}, o resultado de cada mudança
     * é a lista de operações de patch em vez do registro completo.
     */
    public String live(String table, boolean diff, LiveHandler handler) {
        AxonValue id = call("live", new Object[]{table, diff});
        String key = id.isString() ? id.asString() : String.valueOf(id);
        // Handler registration and early-note draining: drain first, then register,
        // so any notification that checks the handler map finds it
        java.util.List<AxonValue> early;
        synchronized (this) {
            early = earlyNotes.remove(key);
            liveHandlers.put(key, handler);
        }
        if (early != null) {
            early.forEach(n -> dispatchNotification(key, n));
        }
        return key;
    }

    /** Cancela uma live query. */
    public boolean kill(String id) {
        AxonValue r = call("kill", new Object[]{id});
        boolean ok = r.isBool() && r.asBool();
        if (ok) {
            liveHandlers.remove(id);
            earlyNotes.remove(id);
        }
        return ok;
    }

    private void onNotification(AxonValue note) {
        if (!note.isObject()) {
            return;
        }
        AxonValue idv = note.asObject().get("id");
        String id = idv != null && idv.isString() ? idv.asString() : "";
        if (id.isEmpty()) return;
        if (liveHandlers.containsKey(id)) {
            dispatchNotification(id, note);
        } else {
            synchronized (this) {
                // Double-check after acquiring lock
                if (liveHandlers.containsKey(id)) {
                    dispatchNotification(id, note);
                    return;
                }
                java.util.List<AxonValue> buf = earlyNotes.get(id);
                if (buf == null) {
                    buf = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
                    earlyNotes.put(id, buf);
                }
                if (buf.size() < MAX_EARLY_NOTES) {
                    buf.add(note);
                }
            }
        }
    }

    private void dispatchNotification(String id, AxonValue note) {
        LiveHandler handler = liveHandlers.get(id);
        if (handler == null) {
            return;
        }
        AxonValue action = note.asObject().get("action");
        AxonValue result = note.asObject().get("result");
        handler.onChange(id, action != null && action.isString() ? action.asString() : "",
            result == null ? AxonValue.nul() : result);
    }

    private String credentials;

    @Override
    public void close() {
        try {
            client.stop();
        } catch (Exception ignored) {
        }
    }

    public boolean isConnected() {
        Session s = session;
        return s != null && s.isOpen();
    }

    // ------------------------------------------------------------------
    // rexistro da sesión (endpoint pon o handler)
    // ------------------------------------------------------------------

    void install(Session s) {
        this.session = s;
    }

    AxonValue handleText(String text) {
        // frames de live query não têm id de request: {"notification": {...}}
        if (text.startsWith("{\"notification\"")) {
            AxonValue frame = AxonJson.parseDocument(text);
            if (frame.isObject()) {
                onNotification(frame.asObject().getOrDefault("notification", AxonValue.nul()));
            }
            return AxonValue.nul();
        }
        Integer id = idOf(text);
        return pendingResult(id, text);
    }

    // ------------------------------------------------------------------
    // request/response
    // ------------------------------------------------------------------

    private AxonValue call(String method, Object[] params) {
        int id = nextId.getAndIncrement();
        String req = jsonRequest(id, method, params);
        CompletableFuture<String> fut = new CompletableFuture<>();
        pending.put(id, fut);
        Session s = session;
        if (s == null || !s.isOpen()) {
            pending.remove(id);
            throw new AxonSdkException(Messages.get("sdk_websocket_closed"));
        }
        try {
            s.getRemote().sendString(req);
        } catch (Exception e) {
            pending.remove(id);
            throw new AxonSdkException(Messages.get("sdk_send_failed", method), e);
        }
        try {
            String resp = fut.get(30, TimeUnit.SECONDS);
            return parseResponse(resp);
        } catch (TimeoutException e) {
            throw new AxonSdkException(Messages.get("sdk_call_timeout", method), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AxonSdkException(Messages.get("sdk_call_interrupted"), e);
        } catch (ExecutionException e) {
            throw new AxonSdkException(Messages.get("sdk_call_execution_failed", method), e);
        } finally {
            pending.remove(id);
        }
    }

    private AxonValue pendingResult(Integer id, String text) {
        if (id == null) {
            return AxonValue.nul();
        }
        CompletableFuture<String> fut = pending.get(id);
        if (fut != null) {
            fut.complete(text);
        }
        return AxonValue.nul();
    }

    private static String jsonRequest(int id, String method, Object[] params) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"id\":").append(id)
            .append(",\"method\":\"").append(method)
            .append("\",\"params\":[");
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            appendValue(sb, params[i]);
        }
        return sb.append("]}").toString();
    }

    private static void appendValue(StringBuilder sb, Object v) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '\\' -> sb.append("\\\\");
                    case '"' -> sb.append("\\\"");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    case '\b' -> sb.append("\\b");
                    case '\f' -> sb.append("\\f");
                    default -> {
                        if (c < 0x10) sb.append("\\u000").append(Integer.toHexString(c));
                        else if (c < 0x20) sb.append("\\u00").append(Integer.toHexString(c));
                        else sb.append(c);
                    }
                }
            }
            sb.append('"');
        } else if (v instanceof Number || v instanceof Boolean) {
            sb.append(v);
        } else if (v instanceof AxonValue av) {
            sb.append(AxonJson.write(av));
        } else if (v instanceof Map<?, ?> map) {
            sb.append('{');
            boolean first = true;
            for (var e : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append('"').append(String.valueOf(e.getKey())).append("\":");
                appendValue(sb, e.getValue());
            }
            sb.append('}');
        } else if (v instanceof Iterable<?> values) {
            sb.append('[');
            boolean first = true;
            for (Object item : values) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                appendValue(sb, item);
            }
            sb.append(']');
        } else {
            sb.append('"').append(v).append('"');
        }
    }

    private static AxonValue parseResponse(String resp) {
        AxonValue v = AxonJson.parseDocument(resp);
        if (!v.isObject()) {
            throw new AxonSdkException(Messages.get("sdk_rpc_response_invalid"));
        }
        Map<String, AxonValue> obj = v.asObject();
        if (obj.containsKey("error")) {
            AxonValue err = obj.get("error");
            String msg = err.isObject() && err.asObject().containsKey("message")
                ? err.asObject().get("message").asString()
                : err.toString();
            AxonValue code = err.isObject() ? err.asObject().get("code") : null;
            throw new AxonSdkException(Messages.get("sdk_server_error", msg),
                code != null && code.isNumber() ? (int) code.asLong() : 0);
        }
        return obj.getOrDefault("result", AxonValue.nul());
    }

    private static Integer idOf(String text) {
        int m = text.indexOf("\"id\":");
        if (m < 0) {
            return null;
        }
        int s = m + 5;
        int e = text.indexOf(',', s);
        if (e < 0) {
            e = text.indexOf('}', s);
        }
        try {
            return Integer.parseInt(text.substring(s, e).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** Endpoint del cliente: reenvía ao Axon propietario. */
    private static final class Holder extends WebSocketAdapter {
        private final Axon owner;

        Holder(Axon owner) {
            this.owner = owner;
        }

        @Override
        public void onWebSocketConnect(Session session) {
            super.onWebSocketConnect(session);
            owner.install(session);
        }

        @Override
        public void onWebSocketText(String message) {
            owner.handleText(message);
        }

        @Override
        public void onWebSocketClose(int statusCode, String reason) {
            owner.session = null;
            var snapshot = Map.copyOf(owner.pending);
            owner.pending.clear();
            snapshot.values().forEach(f -> f.completeExceptionally(
                new AxonSdkException(Messages.get("sdk_websocket_closed"))));
        }

        @Override
        public void onWebSocketError(Throwable cause) {
            owner.session = null;
            var snapshot = Map.copyOf(owner.pending);
            owner.pending.clear();
            snapshot.values().forEach(f -> f.completeExceptionally(
                new AxonSdkException(Messages.get("sdk_websocket_closed"), cause)));
        }
    }
}
