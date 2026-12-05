package com.axonbase.server;

import com.axonbase.common.Messages;
import com.axonbase.core.engine.LiveBus;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.WebSocketAdapter;
import org.eclipse.jetty.websocket.server.JettyWebSocketServlet;
import org.eclipse.jetty.websocket.server.JettyWebSocketServletFactory;

import java.time.Duration;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class WsRpcServlet extends JettyWebSocketServlet {

    private final RpcDispatcher dispatcher;
    private final AtomicLong openConnections;
    private final AtomicLong framesReceived;
    private final AtomicLong framesSent;
    private final AtomicLong responseTimeNanos;
    private final AtomicLong responseCount;
    private final AtomicLong queryErrors;
    private final AtomicLong notLeaderErrors;
    private final long queryTimeoutMs;
    private final long txnTimeoutMs;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ws-rpc");
        t.setDaemon(true);
        return t;
    });

    public WsRpcServlet(com.axonbase.core.engine.Datastore ds) {
        this(ds, null, false, new AtomicLong(), new AtomicLong(), new AtomicLong(),
            new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong(), 30000L, 300000L);
    }

    public WsRpcServlet(com.axonbase.core.engine.Datastore ds, com.axonbase.server.auth.AuthService auth,
                        boolean requireAuth) {
        this(ds, auth, requireAuth, new AtomicLong(), new AtomicLong(), new AtomicLong(),
            new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong(), 30000L, 300000L);
    }

    WsRpcServlet(com.axonbase.core.engine.Datastore ds, com.axonbase.server.auth.AuthService auth,
                 boolean requireAuth, AtomicLong openConnections,
                 AtomicLong framesReceived, AtomicLong framesSent,
                 AtomicLong responseTimeNanos, AtomicLong responseCount,
                 AtomicLong queryErrors, AtomicLong notLeaderErrors,
                 long queryTimeoutMs, long txnTimeoutMs) {
        this.dispatcher = new RpcDispatcher(ds, auth, requireAuth);
        this.openConnections = openConnections;
        this.framesReceived = framesReceived;
        this.framesSent = framesSent;
        this.responseTimeNanos = responseTimeNanos;
        this.responseCount = responseCount;
        this.queryErrors = queryErrors;
        this.notLeaderErrors = notLeaderErrors;
        this.queryTimeoutMs = queryTimeoutMs;
        this.txnTimeoutMs = txnTimeoutMs;
    }

    WsRpcServlet(com.axonbase.core.engine.Datastore ds, com.axonbase.server.auth.AuthService auth,
                 boolean requireAuth, com.axonbase.server.auth.TrustStoreRegistry trustStores,
                 AtomicLong openConnections, AtomicLong framesReceived, AtomicLong framesSent,
                 AtomicLong responseTimeNanos, AtomicLong responseCount,
                 AtomicLong queryErrors, AtomicLong notLeaderErrors,
                 long queryTimeoutMs, long txnTimeoutMs,
                 com.axonbase.server.auth.CertificateChallengeService certificateChallenges) {
        this.dispatcher = new RpcDispatcher(ds, auth, requireAuth, 0, trustStores, certificateChallenges);
        this.openConnections = openConnections;
        this.framesReceived = framesReceived;
        this.framesSent = framesSent;
        this.responseTimeNanos = responseTimeNanos;
        this.responseCount = responseCount;
        this.queryErrors = queryErrors;
        this.notLeaderErrors = notLeaderErrors;
        this.queryTimeoutMs = queryTimeoutMs;
        this.txnTimeoutMs = txnTimeoutMs;
    }

    @Override
    protected void configure(JettyWebSocketServletFactory factory) {
        factory.setIdleTimeout(Duration.ofMillis(txnTimeoutMs));
        factory.setCreator((req, resp) -> {
            Endpoint endpoint = new Endpoint(dispatcher, openConnections,
                framesReceived, framesSent, responseTimeNanos, responseCount,
                queryErrors, notLeaderErrors, queryTimeoutMs, executor);
            endpoint.activity(activity);
            // o teto de papel vem no pedido de abertura e vale para a conexão inteira (o filtro já recusou valor inválido)
            com.axonbase.core.security.Authz.Role cap =
                AxonServer.parseRoleCap(req.getHeader(AxonServer.ROLE_CAP_HEADER));
            if (cap != null) {
                endpoint.session.roleCap(cap);
            }
            return endpoint;
        });
    }

    private volatile ActivityRegistry activity;

    /** Liga o registro de atividade: as conexões passam a aparecer em Sessões e podem ser encerradas. */
    void activity(ActivityRegistry activity) {
        this.activity = activity;
    }

    RpcDispatcher dispatcher() {
        return dispatcher;
    }

    public static final class Endpoint extends WebSocketAdapter implements ActivityRegistry.WsSession {

        private final com.axonbase.core.Session session = com.axonbase.core.Session.create();
        private final RpcDispatcher dispatcher;
        private final AtomicLong openConnections;
        private final AtomicBoolean countedOpen = new AtomicBoolean();
        private final AtomicLong framesReceived;
        private final AtomicLong framesSent;
        private final AtomicLong responseTimeNanos;
        private final AtomicLong responseCount;
        private final AtomicLong queryErrors;
        private final AtomicLong notLeaderErrors;
        private final long queryTimeoutMs;
        private final ExecutorService executor;
        private final String id = java.util.UUID.randomUUID().toString();
        private final long connectedAtMs = System.currentTimeMillis();
        private volatile long lastActivityMs = connectedAtMs;
        private volatile ActivityRegistry activity;
        private volatile String remote;

        void activity(ActivityRegistry activity) {
            this.activity = activity;
        }

        @Override public String id() { return id; }
        @Override public String user() { return ActivityRegistry.userOf(session); }
        @Override public String ns() { return session.namespace(); }
        @Override public String db() { return session.database(); }
        @Override public long connectedAtMs() { return connectedAtMs; }
        @Override public long lastActivityMs() { return lastActivityMs; }
        @Override public String remote() { return remote; }
        @Override public boolean inTransaction() { return session.inTransaction(); }

        @Override
        public long txOpenedAtMs() {
            var tx = session.tx();
            return tx == null || !tx.isOpen() ? 0 : tx.openedAtMs();
        }

        @Override
        public int txWrites() {
            var tx = session.tx();
            return tx == null || !tx.isOpen() ? 0 : tx.stagedWriteCount();
        }

        @Override
        public int txDeletes() {
            var tx = session.tx();
            return tx == null || !tx.isOpen() ? 0 : tx.stagedDeleteCount();
        }

        @Override
        public void kill(String by) {
            ActivityRegistry registry = activity;
            if (registry != null) {
                registry.cancelOwner(session, by);
            }
            Session ws = getSession();
            if (ws != null && ws.isOpen()) {
                ws.close(org.eclipse.jetty.websocket.api.StatusCode.POLICY_VIOLATION, "terminated by " + by);
            }
        }

        @Override
        public void rollback() {
            if (session.inTransaction()) {
                dispatcher.datastore().cancelSession(session);
            }
        }

        public Endpoint(RpcDispatcher dispatcher, AtomicLong openConnections,
                        AtomicLong framesReceived, AtomicLong framesSent,
                        AtomicLong responseTimeNanos, AtomicLong responseCount,
                        AtomicLong queryErrors, AtomicLong notLeaderErrors,
                        long queryTimeoutMs, ExecutorService executor) {
            this.dispatcher = dispatcher;
            this.openConnections = openConnections;
            this.framesReceived = framesReceived;
            this.framesSent = framesSent;
            this.responseTimeNanos = responseTimeNanos;
            this.responseCount = responseCount;
            this.queryErrors = queryErrors;
            this.notLeaderErrors = notLeaderErrors;
            this.queryTimeoutMs = queryTimeoutMs;
            this.executor = executor;
        }

        @Override
        public void onWebSocketConnect(Session session) {
            super.onWebSocketConnect(session);
            openConnections.incrementAndGet();
            countedOpen.set(true);
            var address = session.getRemoteAddress();
            this.remote = address == null ? null : address.toString();
            ActivityRegistry registry = activity;
            if (registry != null) {
                registry.register(this, this.session);
            }
            send(dispatcher.hello());
            this.session.liveListener(this::push);
        }

        private void push(LiveBus.Notification note) {
            send("{\"notification\":" + AxonJson.write(note.toValue()) + "}");
        }

        @Override
        public void onWebSocketText(String message) {
            framesReceived.incrementAndGet();
            lastActivityMs = System.currentTimeMillis();
            long startNanos = System.nanoTime();
            String response;
            if (queryTimeoutMs > 0) {
                Deadline.Result<String> done = Deadline.run(executor, queryTimeoutMs, dispatcher.datastore(),
                    session, () -> {
                        ActivityRegistry registry = activity;
                        if (registry != null) {
                            registry.cancelOwner(session, "timeout");
                        }
                    }, () -> dispatcher.dispatch(message, session));
                response = switch (done.outcome()) {
                    case COMPLETED -> done.failure() == null ? done.value()
                        : rpcError(message, Messages.get("rpc_internal_error", done.failure().getMessage()));
                    case TIMED_OUT -> timeoutError(message, "query_timeout");
                    case PARTIAL -> timeoutError(message, "query_timeout_partial");
                    case UNKNOWN -> {
                        AxonValue id = extractId(message);
                        yield RpcDispatcher.outcomeUnknownError(id, new com.axonbase.core.cluster
                            .CommitOutcomeUnknownException("ws", done.failure()).getMessage());
                    }
                };
            } else {
                response = dispatcher.dispatch(message, session);
            }
            long elapsed = System.nanoTime() - startNanos;
            responseTimeNanos.addAndGet(elapsed);
            responseCount.incrementAndGet();
            if (response.contains("\"error\"")) {
                if (response.contains("NOT_LEADER")) {
                    notLeaderErrors.incrementAndGet();
                } else {
                    queryErrors.incrementAndGet();
                }
            }
            send(response);
        }

        private String timeoutError(String message, String key) {
            AxonValue id = extractId(message);
            return "{\"id\":" + (id == null ? "null" : AxonJson.write(id))
                + ",\"error\":{\"code\":-32028,\"message\":\"" + esc(Messages.get(key)) + "\"}}";
        }

        private String rpcError(String message, String detail) {
            AxonValue id = extractId(message);
            return "{\"id\":" + (id == null ? "null" : AxonJson.write(id))
                + ",\"error\":{\"code\":-32003,\"message\":\"" + esc(detail) + "\"}}";
        }

        private static AxonValue extractId(String message) {
            try {
                AxonValue v = AxonJson.parseDocument(message);
                if (v.isObject() && v.asObject().containsKey("id")) {
                    return v.asObject().get("id");
                }
            } catch (Exception ignored) {}
            return null;
        }

        private static String esc(String s) {
            if (s == null) return "";
            return s.replace("\\", "\\\\").replace("\"", "\\\"");
        }

        private void send(String payload) {
            if (!isConnected()) {
                return;
            }
            try {
                getRemote().sendString(payload);
                framesSent.incrementAndGet();
            } catch (Exception e) {
                session.liveListener(null);
            }
        }

        @Override
        public void onWebSocketClose(int status, String reason) {
            cleanup();
            super.onWebSocketClose(status, reason);
        }

        @Override
        public void onWebSocketError(Throwable cause) {
            cleanup();
            super.onWebSocketError(cause);
        }

        private void cleanup() {
            if (countedOpen.compareAndSet(true, false)) {
                openConnections.decrementAndGet();
            }
            ActivityRegistry registry = activity;
            if (registry != null) {
                registry.unregister(id, session);
            }
            session.liveListener(null);
            dispatcher.datastore().liveBus().killAll(session);
            if (session.inTransaction()) {
                dispatcher.datastore().cancelSession(session);
            }
        }
    }
}
