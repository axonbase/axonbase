package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.common.Messages;
import com.axonbase.server.auth.Jwt;
import com.axonbase.server.auth.AuthService;
import com.axonbase.server.auth.UserStore;
import com.axonbase.server.auth.CertificateChallengeService;
import com.axonbase.server.auth.TrustStoreRegistry;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;

import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.eclipse.jetty.servlet.ServletContextHandler;
import org.eclipse.jetty.servlet.ServletHolder;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import org.eclipse.jetty.websocket.server.config.JettyWebSocketServletContainerInitializer;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import jakarta.servlet.DispatcherType;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.ThreadMXBean;

public final class AxonServer {

    private final Datastore ds;
    private final String secret;
    private final int port;
    private final String bind;
    private final AuthService auth;
    private final boolean requireAuth;
    private final ServerConfig config;
    private final TrustStoreRegistry trustStores;
    private final CertificateChallengeService certificateChallenges;
    private volatile com.axonbase.core.cluster.ClusterStatusProvider clusterStatus;
    private static final String READ_CONSISTENCY_HEADER = "Axon-Read-Consistency";
    private volatile com.axonbase.core.cluster.ClusterRuntime clusterRuntime;
    private volatile com.axonbase.core.shard.backup.BackupMember shardBackup;
    private volatile String shardSecret;
    private final java.util.List<RpcDispatcher> dispatchers = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.concurrent.atomic.AtomicLong inflight = new java.util.concurrent.atomic.AtomicLong();
    private final ServerMetrics metrics = new ServerMetrics();
    private final ActivityRegistry activity = new ActivityRegistry(ActivityConfig.from(System.getenv()));
    {
        metrics.slowSeconds(activity.config().slowQueryMs() / 1000.0);
    }
    private volatile boolean metricsPerDatabase;
    private volatile boolean metricsRequireAuth;
    private volatile com.axonbase.core.backup.S3SyncManager backups;
    private volatile com.axonbase.core.journal.PitrJournal pitr;
    private volatile com.axonbase.core.qos.WorkloadGovernor workload;
    private static final long DEFAULT_DRAIN_GRACE_MS = 5_000;
    private static final long DEFAULT_DRAIN_TIMEOUT_MS = 30_000;
    private volatile NodeDrain drain = newDrain(DEFAULT_DRAIN_GRACE_MS, DEFAULT_DRAIN_TIMEOUT_MS);
    private volatile boolean drainOnShutdown;
    private volatile LeaderRedirect leaderRedirect = LeaderRedirect.NONE;
    private volatile AdmissionControl admission;
    private final EventBus events = new EventBus();
    private final java.util.concurrent.ScheduledExecutorService ticker =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ax-ticker");
            t.setDaemon(true);
            return t;
        });
    private volatile long leaderWatchMs = 500;
    private volatile java.util.concurrent.ScheduledFuture<?> leaderWatch;
    private volatile String lastLeader = "";
    private final java.util.Set<String> certNotified = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile long storageKeysCached;
    private volatile long storageKeysAt;
    private final java.util.concurrent.atomic.AtomicLong wsOpen = new java.util.concurrent.atomic.AtomicLong();
    private final AtomicLong wsFramesReceived = new AtomicLong();
    private final AtomicLong wsFramesSent = new AtomicLong();
    private final AtomicLong wsResponseTimeNanos = new AtomicLong();
    private final AtomicLong wsResponseCount = new AtomicLong();
    private final AtomicLong wsQueryErrors = new AtomicLong();
    private final AtomicLong wsNotLeaderErrors = new AtomicLong();
    private volatile long startedAtNanos;
    private Server jetty;
    private volatile boolean stopping;
    private final ExecutorService queryExecutor = Executors.newVirtualThreadPerTaskExecutor();

    private AxonServer(Datastore ds, String secret, int port, String bind, AuthService auth,
                       boolean requireAuth, ServerConfig config) {
        this.ds = ds;
        this.secret = secret;
        this.port = port;
        this.bind = bind;
        this.auth = auth;
        this.requireAuth = requireAuth;
        this.config = config;
        this.certificateChallenges = new CertificateChallengeService(config.certAllowUnknownRevocation());
        this.trustStores = new TrustStoreRegistry();
        try {
            StatePaths.adoptTruststores(config.path());
        } catch (java.io.UncheckedIOException e) {
            AxonLog.log("error", "truststore_adopt_failed",
                Messages.get("server_truststore_adopt_failed", String.valueOf(e.getMessage())));
        }
        // registra o carregador de JKS e recarrega os truststores persistidos no plano de controle
        ds.jksRegistrar((name, path, password, collector, oids) -> {
            if (password == null) {
                this.trustStores.registerWithoutPassword(name, StatePaths.locateTruststore(config.path(), path));
            } else {
                this.trustStores.register(name, path, password, collector, oids);
            }
        });
        ds.eventListener((type, data) -> {
            events.publish(type, data);
            AxonLog.log("warn", type.replace('.', '_'), type, data);
        });
        // AxonPL: o prazo de cada chamada segue AXON_QUERY_TIMEOUT e o log dos programas vai para o AxonLog
        ds.programs().timeoutMs(config.queryTimeout());
        // depuração do AxonPL: ociosidade opcional (segundos) de uma sessão pausada
        String debugIdle = System.getenv("AXON_PL_DEBUG_IDLE");
        if (debugIdle != null && debugIdle.trim().matches("\\d{1,9}")) {
            ds.programs().debug().idleSeconds(Long.parseLong(debugIdle.trim()));
        }
        ds.programs().logSink((level, msg) -> AxonLog.log(level.toLowerCase(java.util.Locale.ROOT), "axonpl", msg,
            Map.of()));
        if (auth != null) {
            auth.serviceTokens().persistTo(ds);
        }
        this.clusterStatus = com.axonbase.core.cluster.ClusterStatusProvider.Status::local;
    }

    public static AxonServer start(Datastore ds, String secret, int port) throws Exception {
        ServerConfig cfg = ServerConfig.defaults();
        AxonServer srv = new AxonServer(ds, secret, port, "127.0.0.1", null, false, cfg);
        srv.listen();
        return srv;
    }

    public static AxonServer start(Datastore ds, String secret, int port, String user, String pass,
                                   boolean requireAuth) throws Exception {
        ServerConfig cfg = ServerConfig.defaults();
        UserStore store = new UserStore(ds.authCatalog());
        store.register(user == null ? "root" : user, pass == null ? "" : pass);
        AuthService service = requireAuth ? new AuthService(secret, store) : null;
        AxonServer srv = new AxonServer(ds, secret, port, "127.0.0.1", service, requireAuth, cfg);
        srv.listen();
        return srv;
    }

    public static AxonServer startRandomPort(Datastore ds, String secret) throws Exception {
        return start(ds, secret, 0);
    }

    public static AxonServer startRandomPort(Datastore ds, String secret, String user, String pass,
                                             boolean requireAuth) throws Exception {
        ServerConfig cfg = ServerConfig.defaults();
        UserStore store = new UserStore(ds.authCatalog());
        store.register(user == null ? "root" : user, pass == null ? "" : pass);
        AuthService service = requireAuth ? new AuthService(secret, store) : null;
        AxonServer srv = new AxonServer(ds, secret, 0, "127.0.0.1", service, requireAuth, cfg);
        srv.listen();
        return srv;
    }

    public static AxonServer start(Datastore ds, String secret, int port, String user, String pass,
                                   boolean requireAuth, String bind) throws Exception {
        ServerConfig cfg = ServerConfig.defaults();
        UserStore store = new UserStore(ds.authCatalog());
        store.register(user == null ? "root" : user, pass == null ? "" : pass);
        AuthService service = requireAuth ? new AuthService(secret, store) : null;
        AxonServer srv = new AxonServer(ds, secret, port,
            bind == null || bind.isBlank() ? "127.0.0.1" : bind, service, requireAuth, cfg);
        srv.listen();
        return srv;
    }

    public static AxonServer start(Datastore ds, String secret, ServerConfig cfg) throws Exception {
        Messages.setLanguage(cfg.lang());
        UserStore store = new UserStore(ds.authCatalog());
        store.register(cfg.user() == null ? "root" : cfg.user(), cfg.password() == null ? "" : cfg.password());
        AuthService service = cfg.requireAuth() ? new AuthService(secret, store) : null;
        AxonServer srv = new AxonServer(ds, secret, cfg.port(),
            cfg.bind() == null || cfg.bind().isBlank() ? "127.0.0.1" : cfg.bind(),
            service, cfg.requireAuth(), cfg);
        if (!cfg.tlsCa().isBlank() && !cfg.tlsKey().isBlank()) {
            try {
                srv.trustStores.register("icp_brasil", cfg.tlsCa(), cfg.tlsKey().toCharArray(),
                    "ICPBRASIL", java.util.List.of());
                AxonLog.log("info", "truststore_loaded", "truststore carregado",
                    Map.of("name", "icp_brasil", "path", cfg.tlsCa()));
            } catch (Exception e) {
                AxonLog.log("error", "truststore_load_failed", "falha ao carregar truststore",
                    Map.of("name", "icp_brasil", "error", String.valueOf(e.getMessage())));
            }
        }
        srv.listen();
        return srv;
    }

    /**
     * Modo do certificado do cliente ({@code AXON_TLS_CLIENT_AUTH}, ou a propriedade {@code axon.tls.clientAuth}):
     * {@code optional}, o padrão, pede e aceita a conexão sem ele; {@code require} o exige. Exigir sem TLS completo, ou
     * com a porta sem TLS aberta, não protegeria nada: a subida é recusada.
     */
    private static boolean clientCertificateRequired(ServerConfig config) {
        String raw = System.getProperty("axon.tls.clientAuth", System.getenv("AXON_TLS_CLIENT_AUTH"));
        String mode = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (mode.isEmpty() || mode.equals("optional")) {
            return false;
        }
        if (!mode.equals("require")) {
            throw new IllegalArgumentException(Messages.get("config_tls_client_auth_invalid", raw));
        }
        if (config.tlsCert().isBlank() || config.tlsKey().isBlank() || config.tlsCa().isBlank()
            || config.plainPort() > 0) {
            throw new IllegalArgumentException(Messages.get("config_tls_client_auth_incomplete"));
        }
        return true;
    }

    private void listen() throws Exception {
        boolean requireClientCertificate = clientCertificateRequired(config);
        QueuedThreadPool pool = new QueuedThreadPool(config.httpThreads(), 1, config.httpQueue());
        Server jetty = new Server(pool);

        if (!config.tlsCert().isBlank() && !config.tlsKey().isBlank()) {
            SslContextFactory.Server ssl = new SslContextFactory.Server();
            ssl.setKeyStorePath(config.tlsCert());
            ssl.setKeyStorePassword(config.tlsKey());
            ssl.setKeyStoreType("PKCS12");
            ssl.setIncludeProtocols("TLSv1.3", "TLSv1.2");
            if (!config.tlsCa().isBlank()) {
                ssl.setTrustStorePath(config.tlsCa());
                ssl.setTrustStorePassword(config.tlsKey());
                if (requireClientCertificate) {
                    ssl.setNeedClientAuth(true);
                } else {
                    ssl.setWantClientAuth(true);
                }
            }
            ServerConnector connector = new ServerConnector(jetty, ssl);
            connector.setHost(bind);
            connector.setPort(port);
            jetty.addConnector(connector);
        } else {
            ServerConnector connector = new ServerConnector(jetty);
            connector.setHost(bind);
            connector.setPort(port);
            jetty.addConnector(connector);
        }
        if (config.plainPort() > 0) {
            ServerConnector plain = new ServerConnector(jetty);
            plain.setHost(bind);
            plain.setPort(config.plainPort());
            jetty.addConnector(plain);
        }

        jetty.setHandler(handlers());
        jetty.start();
        ticker.scheduleWithFixedDelay(events::heartbeat, 15, 15, TimeUnit.SECONDS);
        ticker.scheduleWithFixedDelay(this::checkCertificates, 60, 3600, TimeUnit.SECONDS);
        this.startedAtNanos = System.nanoTime();
        this.jetty = jetty;

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                stop();
            } catch (Exception e) {
                AxonLog.log("error", "shutdown_error", "erro ao desligar", Map.of("error", String.valueOf(e.getMessage())));
            }
        }, "ax-shutdown"));
    }

    private org.eclipse.jetty.server.Handler handlers() {
        ServletContextHandler ctx = new ServletContextHandler();
        ctx.setContextPath("/");

        ctx.addServlet(new ServletHolder(new HealthServlet()), "/health");
        ctx.addServlet(new ServletHolder(new ReadyServlet()), "/ready");
        ctx.addServlet(new ServletHolder(new StatusServlet()), "/status");
        ctx.addServlet(new ServletHolder(new VersionServlet()), "/version");
        ctx.addServlet(new ServletHolder(new MetricsServlet()), "/metrics");
        ctx.addServlet(new ServletHolder(new AdminClusterServlet()), "/admin/cluster/join");
        ctx.addServlet(new ServletHolder(new AdminClusterServlet()), "/admin/cluster/leave");
        ctx.addServlet(new ServletHolder(new AdminTrustStoreServlet()), "/admin/truststores");
        ctx.addServlet(new ServletHolder(new CertificateLoginServlet()), "/certificate/login/*");
        ctx.addServlet(new ServletHolder(new ShardMoveServlet()), "/admin/shard/move");
        // rota interna do gateway de shards (docs/shards.md)
        ctx.addServlet(new ServletHolder(new ShardNodeServlet(ds, this::withNames, requireAuth, () -> clusterRuntime,
            () -> shardBackup, () -> shardSecret, this::trackShard)), "/shard/v1/*");
        ServletHolder adminV1 = new ServletHolder(new AdminV1Servlet(this));
        adminV1.setAsyncSupported(true);
        adminV1.getRegistration().setMultipartConfig(new jakarta.servlet.MultipartConfigElement(
            System.getProperty("java.io.tmpdir"), 8L << 20, 9L << 20, 1 << 20));
        ctx.addServlet(adminV1, "/admin/v1/*");
        ctx.addServlet(new ServletHolder(new SqlServlet()), "/sql/*");
        ctx.addServlet(new ServletHolder(new TableServlet()), "/table/*");
        ctx.addServlet(new ServletHolder(new SigninServlet()), "/signin");
        RpcServlet rpc = new RpcServlet(ds, auth, requireAuth, trustStores,
            new CertificateChallengeService(config.certAllowUnknownRevocation()));
        WsRpcServlet ws = new WsRpcServlet(ds, auth, requireAuth, trustStores, wsOpen,
            wsFramesReceived, wsFramesSent, wsResponseTimeNanos, wsResponseCount,
            wsQueryErrors, wsNotLeaderErrors,
            config.queryTimeout(), config.txnTimeout(),
            new CertificateChallengeService(config.certAllowUnknownRevocation()));
        rpc.dispatcher.metrics(metrics);
        ws.dispatcher().metrics(metrics);
        rpc.dispatcher.activity(activity);
        ws.dispatcher().activity(activity);
        ws.activity(activity);
        dispatchers.add(rpc.dispatcher);
        dispatchers.add(ws.dispatcher());
        ctx.addServlet(new ServletHolder(rpc), "/rpc");
        ctx.addServlet(new ServletHolder(new ExportServlet()), "/export");
        ctx.addServlet(new ServletHolder(new ImportServlet()), "/import");
        ctx.addServlet(new ServletHolder(new GraphQLServlet(ds, this::withNames, requireAuth)), "/graphql");
        ctx.addServlet(new ServletHolder(new McpServlet(ds, this::withNames, requireAuth)), "/mcp/*");
        // GraphQL e MCP também leem: num nó que não é o líder valem o limite de defasagem e o cabeçalho.
        jakarta.servlet.Filter readBarrier = (request, response, chain) -> {
            if (!refusedRead((HttpServletRequest) request, (HttpServletResponse) response)) {
                chain.doFilter(request, response);
            }
        };
        for (String path : new String[] {"/graphql", "/mcp/*"}) {
            ctx.addFilter(asyncFilter(readBarrier), path,
                java.util.EnumSet.of(jakarta.servlet.DispatcherType.REQUEST));
        }
        JettyWebSocketServletContainerInitializer.configure(ctx, (sc, wsContainer) -> {});
        ctx.addServlet(new ServletHolder(ws), "/rpc/ws/*");

        if (!config.corsOrigins().isBlank()) {
            jakarta.servlet.Filter corsFilter = new jakarta.servlet.Filter() {
                @Override
                public void doFilter(jakarta.servlet.ServletRequest request,
                                     jakarta.servlet.ServletResponse response,
                                     jakarta.servlet.FilterChain chain)
                        throws IOException, jakarta.servlet.ServletException {
                    jakarta.servlet.http.HttpServletResponse resp =
                        (jakarta.servlet.http.HttpServletResponse) response;
                    resp.setHeader("Access-Control-Allow-Origin", config.corsOrigins());
                    resp.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
                    resp.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, Axon-Ns, Axon-Db, Axon-Role-Cap, Axon-Workload, X-Request-Id, X-Correlation-Id");
                    resp.setHeader("Access-Control-Allow-Credentials", "true");
                    if ("OPTIONS".equalsIgnoreCase(((jakarta.servlet.http.HttpServletRequest) request).getMethod())) {
                        resp.setStatus(204);
                        return;
                    }
                    chain.doFilter(request, response);
                }
                @Override public void init(jakarta.servlet.FilterConfig filterConfig) {}
                @Override public void destroy() {}
            };
            ctx.addFilter(asyncFilter(corsFilter), "/*", EnumSet.of(DispatcherType.REQUEST));
        }

        jakarta.servlet.Filter metricsFilter = new jakarta.servlet.Filter() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest request,
                                 jakarta.servlet.ServletResponse response,
                                 jakarta.servlet.FilterChain chain)
                    throws IOException, jakarta.servlet.ServletException {
                HttpServletRequest rq = (HttpServletRequest) request;
                HttpServletResponse rs = (HttpServletResponse) response;
                inflight.incrementAndGet();
                try {
                    chain.doFilter(request, response);
                } finally {
                    inflight.decrementAndGet();
                    String endpoint = rq.getServletPath();
                    metrics.http(endpoint == null || endpoint.isEmpty() ? "/" : endpoint, rs.getStatus());
                }
            }
            @Override public void init(jakarta.servlet.FilterConfig filterConfig) {}
            @Override public void destroy() {}
        };
        // Recusa cedo (400) um Axon-Role-Cap desconhecido, em qualquer rota.
        jakarta.servlet.Filter roleCapFilter = new jakarta.servlet.Filter() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest request,
                                 jakarta.servlet.ServletResponse response,
                                 jakarta.servlet.FilterChain chain)
                    throws IOException, jakarta.servlet.ServletException {
                try {
                    parseRoleCap(((HttpServletRequest) request).getHeader(ROLE_CAP_HEADER));
                } catch (IllegalArgumentException e) {
                    json((HttpServletResponse) response, 400,
                        "{\"status\":\"ERR\",\"detail\":\"" + esc(e.getMessage()) + "\"}");
                    return;
                }
                chain.doFilter(request, response);
            }
            @Override public void init(jakarta.servlet.FilterConfig filterConfig) {}
            @Override public void destroy() {}
        };
        ctx.addFilter(asyncFilter(roleCapFilter), "/*", EnumSet.of(DispatcherType.REQUEST));
        ctx.addFilter(asyncFilter(metricsFilter), "/*", EnumSet.of(DispatcherType.REQUEST));
        ctx.addFilter(asyncFilter(new LoggingFilter(auth)), "/*", EnumSet.of(DispatcherType.REQUEST));
        ctx.addFilter(asyncFilter(new RateLimitFilter(config.rateLimit(),
            RateLimitFilter.trustedProxies(System.getenv("AXON_TRUSTED_PROXIES")))),
            "/*", EnumSet.of(DispatcherType.REQUEST));
        // Mantém threads livres para /health, /ready e /admin mesmo com consultas lentas em andamento.
        admission = new AdmissionControl(AdmissionControl.limitFor(config.httpThreads()));
        ctx.addFilter(asyncFilter(new AdmissionFilter(admission)),
            "/*", EnumSet.of(DispatcherType.REQUEST));

        return ctx;
    }

    public int port() {
        return ((ServerConnector) jetty.getConnectors()[0]).getLocalPort();
    }

    private static org.eclipse.jetty.servlet.FilterHolder asyncFilter(jakarta.servlet.Filter f) {
        var holder = new org.eclipse.jetty.servlet.FilterHolder(f);
        holder.setAsyncSupported(true);
        return holder;
    }

    /** Barramento de eventos de gestão (SSE e webhook). */
    public EventBus events() {
        return events;
    }

    /** Envia cada evento por POST assinado com HMAC-SHA256 (AXON_WEBHOOK_URL e AXON_WEBHOOK_SECRET). */
    public void webhook(String url, String secret) {
        WebhookSender sender = new WebhookSender(url, secret);
        events.subscribe(sender::send);
    }

    /** Intervalo da checagem de troca de líder; vale a partir do próximo {@link #clusterStatus}. */
    public void leaderWatchIntervalMs(long millis) {
        this.leaderWatchMs = Math.max(10, millis);
    }

    private void watchLeader() {
        var status = clusterStatus.status();
        String now = status.leader();
        String before = lastLeader;
        if (!now.equals(before)) {
            lastLeader = now;
            Map<String, Object> data = new java.util.LinkedHashMap<>();
            data.put("previous", before);
            data.put("leader", now);
            data.put("leaderAddress", status.leaderAddress());
            data.put("term", status.term());
            data.put("role", status.role().name());
            events.publish("leader.changed", data);
            AxonLog.log("info", "leader_changed", "líder mudou", data);
        }
    }

    /** Emite {@code certificate.expiring} (uma vez por dia por certificado) para JKS que vencem em 30 dias. */
    void checkCertificates() {
        long now = System.currentTimeMillis();
        long limit = now + 30L * 86_400_000L;
        String day = java.time.LocalDate.now().toString();
        for (var store : trustStores.list()) {
            for (var cert : store.certificates()) {
                if (cert.notAfter() <= limit && certNotified.add(store.name() + "|" + cert.subject() + "|" + day)) {
                    Map<String, Object> data = new java.util.LinkedHashMap<>();
                    data.put("truststore", store.name());
                    data.put("subject", cert.subject());
                    data.put("notAfter", AdminJson.iso(cert.notAfter()));
                    events.publish("certificate.expiring", data);
                    AxonLog.log("warn", "certificate_expiring", "certificado perto de vencer", data);
                }
            }
        }
    }

    /** Liga o gerenciador de backup à API de gestão e às métricas. */
    public void backups(com.axonbase.core.backup.S3SyncManager manager) {
        this.backups = manager;
        if (manager != null) {
            manager.listener((type, data) -> {
                events.publish(type, data);
                AxonLog.log("backup.failed".equals(type) ? "error" : "info", type.replace('.', '_'), type, data);
            });
        }
    }

    com.axonbase.core.backup.S3SyncManager backups() {
        return backups;
    }

    // ---- acesso para a API de gestão (mesmo pacote) ----

    Datastore ds() {
        return ds;
    }

    ActivityRegistry activity() {
        return activity;
    }

    AuthService auth() {
        return auth;
    }

    boolean requireAuth() {
        return requireAuth;
    }

    ServerConfig config() {
        return config;
    }

    TrustStoreRegistry trustStores() {
        return trustStores;
    }

    com.axonbase.core.cluster.ClusterStatusProvider clusterStatus() {
        return clusterStatus;
    }

    com.axonbase.core.cluster.ClusterRuntime clusterRuntime() {
        return clusterRuntime;
    }

    /**
     * Torna este nó um shard: liga a rota interna {@code /shard/v1/*}, que passa a exigir este segredo do gateway.
     * Vazio ou {@code null} mantém a rota desligada.
     */
    public void shardSecret(String secret) {
        this.shardSecret = secret == null || secret.isBlank() ? null : secret.trim();
    }

    /** Liga as rotas de backup de shard a este nó ({@code null} quando o journal de cluster está desligado). */
    public void shardBackup(com.axonbase.core.shard.backup.BackupMember node) {
        this.shardBackup = node;
    }

    /**
     * Liga a prioridade por tipo de carga (QoS) quando as variáveis {@code AXON_QOS*} pedem. As vagas analíticas são
     * dimensionadas pelo número de requisições de dados que este servidor atende ao mesmo tempo.
     */
    public void qos(java.util.function.Function<String, String> env) {
        var settings = com.axonbase.core.qos.QosSettings.from(env, Runtime.getRuntime().availableProcessors(),
            AdmissionControl.limitFor(config.httpThreads()));
        this.workload = settings.enabled() ? new com.axonbase.core.qos.WorkloadGovernor(settings) : null;
        ds.workloadGovernor(workload);
    }

    com.axonbase.core.qos.WorkloadGovernor workload() {
        return workload;
    }

    /**
     * Configura a operação do nó em cluster: {@code AXON_CLUSTER_HTTP_PEERS} (redirecionamento para o líder),
     * {@code AXON_DRAIN_GRACE_MS}, {@code AXON_DRAIN_TIMEOUT_MS} e {@code AXON_DRAIN_ON_SHUTDOWN}.
     */
    public void operations(java.util.function.Function<String, String> env) {
        this.leaderRedirect = LeaderRedirect.parse(env.apply("AXON_CLUSTER_HTTP_PEERS"));
        this.drain = newDrain(millis(env, "AXON_DRAIN_GRACE_MS", DEFAULT_DRAIN_GRACE_MS),
            millis(env, "AXON_DRAIN_TIMEOUT_MS", DEFAULT_DRAIN_TIMEOUT_MS));
        this.drainOnShutdown = "true".equalsIgnoreCase(env.apply("AXON_DRAIN_ON_SHUTDOWN"));
    }

    /** Confere as variáveis que {@link #qos} e {@link #operations} vão ler, sem mudar nada. */
    static void validateSettings(java.util.function.Function<String, String> env) {
        com.axonbase.core.qos.QosSettings.from(env, 1, 2);
        LeaderRedirect.parse(env.apply("AXON_CLUSTER_HTTP_PEERS"));
        millis(env, "AXON_DRAIN_GRACE_MS", DEFAULT_DRAIN_GRACE_MS);
        millis(env, "AXON_DRAIN_TIMEOUT_MS", DEFAULT_DRAIN_TIMEOUT_MS);
    }

    NodeDrain drain() {
        return drain;
    }

    private static long millis(java.util.function.Function<String, String> env, String name, long fallback) {
        String raw = env.apply(name);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(Messages.get("config_invalid_long", raw), e);
        }
    }

    private NodeDrain newDrain(long graceMillis, long timeoutMillis) {
        return new NodeDrain(new NodeDrain.Node() {
            @Override
            public boolean leading() {
                var cluster = clusterRuntime;
                return cluster != null && cluster.leading();
            }

            @Override
            public com.axonbase.core.cluster.TransferResult transfer(java.time.Duration timeout) {
                return clusterRuntime.transferLeadership(null, timeout);
            }

            @Override
            public void abstain(boolean value) {
                var cluster = clusterRuntime;
                if (cluster != null) {
                    cluster.abstain(value);
                }
            }

            @Override
            public long dataRequestsInFlight() {
                var control = admission;
                return control == null ? 0 : control.inFlight();
            }
        }, graceMillis, timeoutMillis);
    }

    /** Liga o journal de PITR a este servidor (API, métricas e restauração a um instante). */
    public void pitr(com.axonbase.core.journal.PitrJournal journal) {
        this.pitr = journal;
    }

    com.axonbase.core.journal.PitrJournal pitr() {
        return pitr;
    }

    long uptimeSeconds() {
        return Math.max(0, System.nanoTime() - startedAtNanos) / 1_000_000_000L;
    }

    /** Diretório onde os JKS enviados pela API ficam gravados. */
    java.nio.file.Path truststoreDir() {
        return StatePaths.truststoreDir(config.path());
    }

    /** Liga {@code axe_db_keys{ns,db}} (AXON_METRICS_PER_DATABASE), que tem custo linear por banco. */
    public void metricsPerDatabase(boolean enabled) {
        this.metricsPerDatabase = enabled;
    }

    /** Exige token em {@code /metrics} (AXON_METRICS_REQUIRE_AUTH). */
    public void metricsRequireAuth(boolean enabled) {
        this.metricsRequireAuth = enabled;
    }

    /** Total de chaves, recalculado no máximo a cada 15 s para não pesar a cada scrape. */
    private long storageKeys() {
        long now = System.currentTimeMillis();
        if (now - storageKeysAt > 15_000) {
            storageKeysCached = ds.keyCount();
            storageKeysAt = now;
        }
        return storageKeysCached;
    }

    private long auditPending() {
        long n = 0;
        for (var db : ds.allDatabases()) {
            n += db.auditCatalog().listCases().stream().filter(c -> "PENDING".equals(c.status())).count();
        }
        return n;
    }

    private long auditBlocked() {
        long n = 0;
        for (var db : ds.allDatabases()) {
            n += db.auditCatalog().listBlockedUsers().size();
        }
        return n;
    }

    public void clusterStatus(com.axonbase.core.cluster.ClusterStatusProvider provider) {
        this.clusterStatus = provider == null
            ? com.axonbase.core.cluster.ClusterStatusProvider.Status::local : provider;
        this.clusterRuntime = provider instanceof com.axonbase.core.cluster.ClusterRuntime rt ? rt : null;
        dispatchers.forEach(dispatcher -> {
            dispatcher.clusterStatus(() -> clusterStatus.status());
            dispatcher.readBarrier(consistency -> clusterStatus.awaitRead(consistency));
        });
        lastLeader = clusterStatus.status().leader();
        var previous = leaderWatch;
        if (previous != null) {
            previous.cancel(false);
        }
        leaderWatch = ticker.scheduleWithFixedDelay(this::watchLeader, leaderWatchMs, leaderWatchMs,
            TimeUnit.MILLISECONDS);
    }

    /** Registers a JKS in memory without persisting its supplied password. */
    public void registerTrustStore(String name, String path, char[] password) {
        trustStores.register(name, path, password);
    }

    private boolean redirectWrites(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        var status = clusterStatus.status();
        if (status.isLeader()) {
            return false;
        }
        String leaderUrl = leaderRedirect.base(status.leader(), status.leaderAddress());
        if (!leaderUrl.isEmpty()) {
            String query = req.getQueryString();
            resp.setHeader("Location", leaderUrl + req.getRequestURI()
                + (query == null ? "" : "?" + query));
            resp.setHeader("Axon-Leader", status.leader());
            resp.setStatus(307);
            return true;
        }
        resp.setHeader("Axon-Leader", status.leader());
        json(resp, 503, "{\"status\":\"ERR\",\"kind\":\"NOT_LEADER\",\"leader\":\""
            + esc(status.leader()) + "\",\"leader_address\":\"\",\"detail\":\""
            + esc(Messages.get("server_no_leader")) + "\"}");
        return true;
    }

    /**
     * Aplica a consistência pedida no cabeçalho {@code Axon-Read-Consistency} ou, num nó que não é o líder, o
     * limite de defasagem configurado.
     *
     * @return {@code true} quando a resposta de erro já foi escrita
     */
    private boolean refusedRead(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        com.axonbase.core.cluster.ReadConsistency wanted;
        try {
            wanted = com.axonbase.core.cluster.ReadConsistency.parse(req.getHeader(READ_CONSISTENCY_HEADER));
        } catch (IllegalArgumentException invalid) {
            json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(invalid.getMessage()) + "\"}");
            return true;
        }
        if (wanted == null && clusterStatus.leading()) {
            return false;
        }
        try {
            clusterStatus.awaitRead(wanted);
            return false;
        } catch (com.axonbase.core.cluster.StaleReadException stale) {
            var status = clusterStatus.status();
            json(resp, 503, "{\"status\":\"ERR\",\"kind\":\"STALE_READ\",\"leader\":\"" + esc(status.leader())
                + "\",\"leader_address\":\"" + esc(status.leaderAddress()) + "\",\"detail\":\""
                + esc(stale.getMessage()) + "\"}");
            return true;
        }
    }

    /**
     * A liderança mudou antes de a escrita ser proposta (uma transferência, por exemplo): nada foi gravado, e o
     * cliente é mandado ao líder novo. Um script que confirma no meio fica de fora, porque o começo dele pode ter
     * sido gravado.
     */
    private boolean lostLeadership(HttpServletRequest req, HttpServletResponse resp, Throwable failure, String sql)
            throws IOException {
        if (!(failure instanceof com.axonbase.core.cluster.NotLeaderException)
            || sql.toLowerCase(java.util.Locale.ROOT).contains("commit")) {
            return false;
        }
        return redirectWrites(req, resp);
    }

    /** A escrita pode ter acontecido: nem 2xx nem a resposta de erro comum, para o cliente não repetir às cegas. */
    private void outcomeUnknown(HttpServletResponse resp, String detail) throws IOException {
        json(resp, 504, "{\"status\":\"UNKNOWN\",\"kind\":\"OUTCOME_UNKNOWN\",\"detail\":\"" + esc(detail) + "\"}");
    }

    private boolean requireAuthenticated(Session session, HttpServletResponse resp) throws IOException {
        if (!requireAuth || session.auth() != null) {
            return false;
        }
        json(resp, 401, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_required")) + "\"}");
        return true;
    }

    /** Exige o papel admin quando a autenticação está ligada (401 sem sessão, 403 sem papel). */
    private boolean requireAdmin(Session session, HttpServletResponse resp) throws IOException {
        if (!requireAuth) {
            return false;
        }
        if (session.auth() == null) {
            json(resp, 401, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_required")) + "\"}");
            return true;
        }
        if (!com.axonbase.core.security.Authz.atLeast(session.auth(),
            com.axonbase.core.security.Authz.Role.ADMIN)) {
            json(resp, 403, "{\"code\":-32002,\"message\":\""
                + esc(Messages.get("auth_role_required", "admin")) + "\"}");
            return true;
        }
        return false;
    }

    /** Operações que valem para o nó inteiro: administrador de escopo ROOT (401 sem sessão, 403 sem papel ou escopo). */
    private boolean requireRootAdmin(Session session, HttpServletResponse resp) throws IOException {
        if (requireAdmin(session, resp)) {
            return true;
        }
        if (requireAuth && com.axonbase.core.security.Authz.scope(session.auth())
            != com.axonbase.core.security.AuthCatalog.Scope.ROOT) {
            json(resp, 403, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_forbidden")) + "\"}");
            return true;
        }
        return false;
    }

    private boolean requireRoot(Session session, HttpServletResponse resp) throws IOException {
        if (!requireAuth || session.auth() == null || !session.auth().isObject()
            || !"ROOT".equals(valueOf(session.auth().asObject().get("scope")))
            || !com.axonbase.core.security.Authz.atLeast(session.auth(),
                com.axonbase.core.security.Authz.Role.ADMIN)) {
        json(resp, 403, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_forbidden")) + "\"}");
            return true;
        }
        return false;
    }

    private volatile com.axonbase.core.partition.PartitionMaintenance maintenance;

    /** A manutenção de partições e TTL, para o desligamento pará-la. */
    public void maintenance(com.axonbase.core.partition.PartitionMaintenance background) {
        this.maintenance = background;
    }

    private volatile com.axonbase.core.engine.HistoryMaintenance historyMaintenance;

    /** A coleta do histórico de versões, para o desligamento pará-la e as métricas lerem os contadores. */
    public void historyMaintenance(com.axonbase.core.engine.HistoryMaintenance background) {
        this.historyMaintenance = background;
    }

    public void stop() throws Exception {
        if (jetty == null) {
            return;
        }
        stopping = true;
        if (drainOnShutdown) {
            drain.drainAndWait();
        }
        long deadline = System.currentTimeMillis() + config.shutdownTimeout();
        while (System.currentTimeMillis() < deadline && inflight.get() > 0) {
            Thread.sleep(100);
        }
        ticker.shutdownNow();
        jetty.stop();
        jetty = null;
        var history = historyMaintenance;
        if (history != null) {
            history.close();
        }
        var background = maintenance;
        if (background != null) {
            background.close(); // antes de o armazenamento fechar
        }
        ds.coldTier().close();
        var journal = pitr;
        if (journal != null) {
            journal.close(); // depois das requisições: tudo o que foi confirmado fica num segmento fechado
        }
        // marca o desligamento limpo: sem ela a próxima subida abre outra linha do tempo e o PITR pede backup novo
        ds.rocksBackend().ifPresent(com.axonbase.core.storage.RocksDbBackend::markClean);
    }

    // ------------------------------------------------------------------
    // servlets
    // ------------------------------------------------------------------

    private static final class HealthServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            json(resp, 200, "{\"status\":\"ok\"}");
        }
    }

    private final class ReadyServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            var s = clusterStatus.status();
            boolean ready = s.ready() && !drain.draining();
            json(resp, ready ? 200 : 503, "{\"ready\":" + ready
                + ",\"role\":\"" + s.role() + "\""
                + ",\"leader\":\"" + esc(s.leader()) + "\""
                + ",\"active\":" + s.active() + ",\"quorum\":" + s.quorum() + "}");
        }
    }

    private final class StatusServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            var s = clusterStatus.status();
            json(resp, 200, "{\"node_id\":\"" + esc(s.nodeId()) + "\""
                + ",\"cluster_id\":\"" + esc(s.clusterId()) + "\""
                + ",\"role\":\"" + s.role() + "\""
                + ",\"leader\":\"" + esc(s.leader()) + "\""
                + ",\"leader_address\":\"" + esc(s.leaderAddress()) + "\""
                + ",\"term\":" + s.term()
                + ",\"commit_index\":" + s.commitIndex()
                + ",\"active\":" + s.active()
                + ",\"members\":" + s.members()
                + ",\"quorum\":" + s.quorum()
                + ",\"ready\":" + s.ready() + "}");
        }
    }

    private static final class VersionServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            json(resp, 200, "\"" + esc(BuildInfo.version()) + "\"");
        }
    }

    private final class MetricsServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            if (metricsRequireAuth && requireAuthenticated(withNames(req), resp)) {
                return;
            }
            var status = clusterStatus.status();
            double uptime = Math.max(0, System.nanoTime() - startedAtNanos) / 1_000_000_000.0;
            resp.setStatus(200);
            resp.setContentType("text/plain; version=0.0.4");
            resp.setCharacterEncoding("UTF-8");

            // JVM memory
            MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
            OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();

            var sb = new StringBuilder();
            metrics.render(sb);
            sb.append("# TYPE axe_ws_open gauge\n")
              .append("axe_ws_open ").append(wsOpen.get()).append("\n")
              .append("# TYPE axe_ws_frames_received_total counter\n")
              .append("axe_ws_frames_received_total ").append(wsFramesReceived.get()).append("\n")
              .append("# TYPE axe_ws_frames_sent_total counter\n")
              .append("axe_ws_frames_sent_total ").append(wsFramesSent.get()).append("\n")
              .append("# TYPE axe_ws_response_time_ns_total counter\n")
              .append("axe_ws_response_time_ns_total ").append(wsResponseTimeNanos.get()).append("\n")
              .append("# TYPE axe_ws_response_count_total counter\n")
              .append("axe_ws_response_count_total ").append(wsResponseCount.get()).append("\n")
              .append("# TYPE axe_ws_query_errors_total counter\n")
              .append("axe_ws_query_errors_total ").append(wsQueryErrors.get()).append("\n")
              .append("# TYPE axe_ws_not_leader_errors_total counter\n")
              .append("axe_ws_not_leader_errors_total ").append(wsNotLeaderErrors.get()).append("\n")
              .append("# TYPE axe_storage_keys_total gauge\n")
              .append("axe_storage_keys_total ").append(storageKeys()).append("\n")
              .append("# TYPE axe_audit_pending_cases gauge\n")
              .append("axe_audit_pending_cases ").append(auditPending()).append("\n")
              .append("# TYPE axe_audit_blocked_users gauge\n")
              .append("axe_audit_blocked_users ").append(auditBlocked()).append("\n")
              .append("# TYPE axe_queries_running gauge\n")
              .append("axe_queries_running ").append(activity.runningCount()).append("\n")
              .append("# TYPE axe_queries_cancelled_total counter\n")
              .append("axe_queries_cancelled_total ").append(activity.cancelledTotal()).append("\n")
              .append("# TYPE axe_sessions_open gauge\n")
              .append("axe_sessions_open{type=\"ws\"} ").append(activity.wsCount()).append("\n")
              .append("axe_sessions_open{type=\"token\"} ").append(auth == null ? 0 : auth.sessionCount()).append("\n")
              .append("# TYPE axe_embedding_requests_total counter\n")
              .append("axe_embedding_requests_total ").append(ds.embeddings().stats().requests()).append("\n")
              .append("# TYPE axe_embedding_errors_total counter\n")
              .append("axe_embedding_errors_total ").append(ds.embeddings().stats().errors()).append("\n")
              .append("# TYPE axe_embedding_retries_total counter\n")
              .append("axe_embedding_retries_total ").append(ds.embeddings().stats().retries()).append("\n")
              .append("# TYPE axe_embedding_cache_hits_total counter\n")
              .append("axe_embedding_cache_hits_total ").append(ds.embeddings().stats().cacheHits()).append("\n")
              .append("# TYPE axe_embedding_texts_total counter\n")
              .append("axe_embedding_texts_total ").append(ds.embeddings().stats().texts()).append("\n")
              .append("# TYPE axe_embedding_characters_total counter\n")
              .append("axe_embedding_characters_total ").append(ds.embeddings().stats().characters()).append("\n")
              .append("# TYPE axe_embedding_seconds_total counter\n")
              .append("axe_embedding_seconds_total ").append(ds.embeddings().stats().nanos() / 1e9).append("\n")
              .append("# TYPE axe_pl_calls_total counter\n")
              .append("axe_pl_calls_total ").append(ds.programs().stats().calls()).append("\n")
              .append("# TYPE axe_pl_errors_total counter\n")
              .append("axe_pl_errors_total ").append(ds.programs().stats().errors()).append("\n")
              .append("# TYPE axe_pl_seconds_total counter\n")
              .append("axe_pl_seconds_total ").append(ds.programs().stats().seconds()).append("\n")
              .append("# TYPE axe_pl_steps_total counter\n")
              .append("axe_pl_steps_total ").append(ds.programs().stats().steps()).append("\n")
              .append("# TYPE axe_pl_limit_errors_total counter\n")
              .append("axe_pl_limit_errors_total ").append(ds.programs().stats().limitErrors()).append("\n")
              .append("# TYPE axe_pl_debug_sessions gauge\n")
              .append("axe_pl_debug_sessions ").append(ds.programs().debug().active()).append("\n")
              .append("# TYPE axe_pl_debug_timeouts_total counter\n")
              .append("axe_pl_debug_timeouts_total ").append(ds.programs().debug().timeouts()).append("\n")
              .append("# TYPE axe_txn_open gauge\n")
              .append("axe_txn_open ").append(activity.openTransactions()).append("\n")
              .append("# TYPE axe_txn_conflicts_total counter\n")
              .append("axe_txn_conflicts_total ").append(com.axonbase.core.storage.ConflictStats.total()).append("\n")
              .append("# TYPE axe_slow_query_threshold_seconds gauge\n")
              .append("axe_slow_query_threshold_seconds ").append(activity.config().slowQueryMs() / 1000.0).append("\n")
              // JVM metrics
              .append("# TYPE axe_jvm_heap_bytes gauge\n")
              .append("axe_jvm_heap_bytes ").append(memory.getHeapMemoryUsage().getUsed()).append("\n")
              .append("# TYPE axe_jvm_heap_max_bytes gauge\n")
              .append("axe_jvm_heap_max_bytes ").append(memory.getHeapMemoryUsage().getMax()).append("\n")
              .append("# TYPE axe_jvm_nonheap_bytes gauge\n")
              .append("axe_jvm_nonheap_bytes ").append(memory.getNonHeapMemoryUsage().getUsed()).append("\n")
              .append("# TYPE axe_uptime_seconds gauge\n")
              .append("axe_uptime_seconds ").append(uptime).append("\n")
              .append("# TYPE axe_cluster_role gauge\n")
              .append("axe_cluster_role{role=\"").append(status.role()).append("\"} 1\n")
              .append("# TYPE axe_cluster_term gauge\n")
              .append("axe_cluster_term ").append(status.term()).append("\n")
              .append("# TYPE axe_cluster_commit_index gauge\n")
              .append("axe_cluster_commit_index ").append(status.commitIndex()).append("\n")
              .append("# TYPE axe_cluster_active gauge\n")
              .append("axe_cluster_active ").append(status.active()).append("\n")
              .append("# TYPE axe_cluster_members gauge\n")
              .append("axe_cluster_members ").append(status.members()).append("\n")
              .append("# TYPE axe_cluster_quorum gauge\n")
              .append("axe_cluster_quorum ").append(status.quorum()).append("\n");
            var rt = clusterRuntime;
            if (rt != null) {
                long lag = rt.peerLag().values().stream().mapToLong(Long::longValue).sum();
                sb.append("# TYPE axe_raft_lag gauge\n")
                  .append("axe_raft_lag ").append(lag).append("\n")
                  .append("# TYPE axe_raft_election_started_total counter\n")
                  .append("axe_raft_election_started_total ").append(rt.electionsStarted()).append("\n")
                  .append("# TYPE axe_raft_quorum_unavailable_total counter\n")
                  .append("axe_raft_quorum_unavailable_total ").append(rt.quorumUnavailable()).append("\n")
                  .append("# TYPE axe_raft_snapshot_bytes_total counter\n")
                  .append("axe_raft_snapshot_bytes_total ").append(rt.snapshotBytes()).append("\n");
                sb.append("# TYPE axe_raft_peer_lag gauge\n");
                var peers = rt.peerInfos();
                for (var peer : peers) {
                    sb.append("axe_raft_peer_lag{peer=\"").append(ServerMetrics.label(peer.address()))
                      .append("\"} ").append(peer.lagEntries()).append("\n");
                }
                sb.append("# TYPE axe_raft_peer_last_contact_seconds gauge\n");
                for (var peer : peers) {
                    sb.append("axe_raft_peer_last_contact_seconds{peer=\"").append(ServerMetrics.label(peer.address()))
                      .append("\"} ").append(peer.lastContactMs() < 0 ? -1 : peer.lastContactMs() / 1000.0)
                      .append("\n");
                }
            }
            var bk = backups;
            var bst = bk == null ? null : bk.status();
            sb.append("# TYPE axe_backup_last_success_timestamp_seconds gauge\n")
              .append("axe_backup_last_success_timestamp_seconds ")
              .append(bst == null || bst.lastSuccessAtMillis() == null ? 0 : bst.lastSuccessAtMillis() / 1000).append("\n")
              .append("# TYPE axe_backup_last_duration_seconds gauge\n")
              .append("axe_backup_last_duration_seconds ").append(bst == null ? 0 : bst.lastDurationMs() / 1000.0).append("\n")
              .append("# TYPE axe_backup_last_size_bytes gauge\n")
              .append("axe_backup_last_size_bytes ").append(bst == null ? 0 : bst.lastSizeBytes()).append("\n")
              .append("# TYPE axe_backup_runs_total counter\n")
              .append("axe_backup_runs_total{result=\"success\"} ").append(bk == null ? 0 : bk.runsOk()).append("\n")
              .append("axe_backup_runs_total{result=\"failure\"} ").append(bk == null ? 0 : bk.runsFailed()).append("\n");
            PitrMetrics.append(sb, pitr, ds);
            HistoryMetrics.append(sb, ds, historyMaintenance);
            QosMetrics.append(sb, workload);
            if (metricsPerDatabase) {
                sb.append("# TYPE axe_db_keys gauge\n");
                for (var db : ds.allDatabases()) {
                    sb.append("axe_db_keys{ns=\"").append(ServerMetrics.label(db.ns())).append("\",db=\"")
                      .append(ServerMetrics.label(db.db())).append("\"} ")
                      .append(ds.keyCount(db.ns(), db.db())).append("\n");
                }
            }
            resp.getWriter().write(sb.toString());
        }
    }

    private final class AdminClusterServlet extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            Session s = withNames(req);
            if (requireRootAdmin(s, resp)) {
                return;
            }
            var rt = clusterRuntime;
            if (rt == null) {
                json(resp, 503, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("http_cluster_unconfigured")) + "\"}");
                return;
            }
            var status = rt.status();
            if (!status.isLeader()) {
                if (!status.leaderAddress().isEmpty()) {
                    resp.setHeader("Location", "http://" + status.leaderAddress() + req.getRequestURI());
                    resp.setStatus(307);
                } else {
                    json(resp, 503, "{\"status\":\"ERR\",\"kind\":\"NOT_LEADER\",\"detail\":\"" + esc(Messages.get("http_cluster_leader_required")) + "\"}");
                }
                return;
            }
            AxonValue body = AxonJson.parseDocument(readBody(req));
            if (!body.isObject() || !body.asObject().containsKey("address")) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("http_body_address_required")) + "\"}");
                return;
            }
            String node = body.asObject().get("node") == null ? ""
                : body.asObject().get("node").asString();
            String address = body.asObject().get("address").asString();
            boolean join = req.getRequestURI().endsWith("/join");
            boolean changed;
            try {
                if (join) {
                    changed = rt.addPeer(node, parseAddress(address));
                } else {
                    changed = rt.removePeer(address);
                }
            } catch (IllegalArgumentException e) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(e.getMessage()) + "\"}");
                return;
            }
            var after = rt.status();
            json(resp, 200, "{\"status\":\"" + (changed ? "OK" : "NOOP")
                + "\",\"added\":" + join + ",\"members\":" + after.members()
                + ",\"quorum\":" + after.quorum() + ",\"peer\":\"" + esc(address) + "\"}");
        }
    }

    private final class AdminTrustStoreServlet extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            if (requireRoot(withNames(req), resp)) {
                return;
            }
            AxonValue body;
            try {
                body = AxonJson.parseDocument(readBody(req));
            } catch (RuntimeException e) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("http_json_invalid")) + "\"}");
                return;
            }
            if (!body.isObject()) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("http_body_object_required")) + "\"}");
                return;
            }
            Map<String, AxonValue> values = body.asObject();
            String name = valueOf(values.get("name"));
            String path = valueOf(values.get("path"));
            String password = valueOf(values.get("password"));
            if (name.isBlank() || path.isBlank() || password.isBlank()) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("http_truststore_fields_required")) + "\"}");
                return;
            }
            char[] secret = password.toCharArray();
            try {
                registerTrustStore(name, path, secret);
                json(resp, 200, "{\"status\":\"OK\",\"name\":\"" + esc(name) + "\"}");
            } catch (IllegalArgumentException e) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(e.getMessage()) + "\"}");
            }
        }
    }

    private static InetSocketAddress parseAddress(String raw) {
        int i = raw.lastIndexOf(':');
        if (i < 1) {
            throw new IllegalArgumentException(Messages.get("server_invalid_address", raw));
        }
        return new InetSocketAddress(raw.substring(0, i), Integer.parseInt(raw.substring(i + 1)));
    }

    private final class CertificateLoginServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            String path = req.getPathInfo();
            if (path == null || path.startsWith("/")) {
                path = path == null ? "" : path.substring(1);
            }
            String store = path;
            if (store.isBlank()) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("cert_store_required")) + "\"}");
                return;
            }
            String ns = req.getParameter("ns");
            String db = req.getParameter("db");
            if (ns == null || db == null) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("cert_scope_required")) + "\"}");
                return;
            }

            java.security.cert.X509Certificate[] certChain = (java.security.cert.X509Certificate[])
                req.getAttribute("jakarta.servlet.request.X509Certificate");

            String lang = Messages.language();
            String htmlLang = lang.equals("en") ? "en" : "pt-BR";

            StringBuilder html = new StringBuilder();
            html.append("<!DOCTYPE html><html lang=\"").append(htmlLang).append("\"><head><meta charset=\"UTF-8\">");
            html.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
            html.append("<title>").append(Messages.get("cert_login_title")).append("</title>");
            html.append("<style>");
            html.append(":root{color-scheme:dark;--ink:#edf2ff;--muted:#9aa9c7;--line:#273558;--panel:#111a2e;--panel-2:#17233d;--accent:#72e1bd;--accent-ink:#07271e;--danger:#ff9a8d}");
            html.append("*{box-sizing:border-box}body{margin:0;min-height:100vh;background:#09101f;color:var(--ink);font-family:Inter,-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;line-height:1.5}");
            html.append("body:before{content:'';position:fixed;inset:0;pointer-events:none;background:radial-gradient(circle at 10% 5%,#193866 0,transparent 31%),radial-gradient(circle at 95% 88%,#16453b 0,transparent 32%)}");
            html.append(".shell{position:relative;width:min(900px,calc(100% - 40px));margin:0 auto;padding:64px 0 80px}.masthead{display:flex;justify-content:space-between;align-items:flex-start;gap:24px;margin-bottom:34px}");
            html.append(".eyebrow{display:block;color:var(--accent);font:700 11px/1.2 ui-monospace,SFMono-Regular,Menlo,monospace;letter-spacing:.16em;text-transform:uppercase;margin-bottom:12px}");
            html.append("h1{font-size:clamp(34px,5vw,58px);letter-spacing:-.055em;line-height:.98;margin:0;color:#fff;max-width:600px}.subtitle{max-width:620px;margin:18px 0 0;color:var(--muted);font-size:17px}");
            html.append(".secure-mark{border:1px solid var(--line);border-radius:999px;padding:8px 12px;color:var(--muted);font:600 11px/1 ui-monospace,SFMono-Regular,Menlo,monospace;white-space:nowrap}");
            html.append(".credential{background:linear-gradient(145deg,#162342,#0f172a);border:1px solid #38527d;border-radius:18px;padding:25px;box-shadow:0 26px 55px rgba(0,0,0,.25)}");
            html.append(".credential-head{display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid var(--line);padding-bottom:18px;margin-bottom:4px}.credential-title{font-size:16px;font-weight:700}.status{color:var(--accent);font:700 11px/1 ui-monospace,SFMono-Regular,Menlo,monospace;letter-spacing:.12em;text-transform:uppercase}");
            html.append(".credential-row{display:grid;grid-template-columns:minmax(140px,180px) minmax(0,1fr) auto;align-items:center;gap:18px;padding:20px 0;border-bottom:1px solid rgba(72,94,137,.45)}.credential-row:last-of-type{border-bottom:0}.label{color:var(--muted);font-size:13px;font-weight:700}.secret{overflow-wrap:anywhere;color:#fff;font:600 19px/1.35 ui-monospace,SFMono-Regular,Menlo,monospace;letter-spacing:.02em}");
            html.append(".cpy-btn{appearance:none;background:var(--accent);color:var(--accent-ink);border:0;border-radius:8px;padding:10px 13px;cursor:pointer;font:700 12px/1.15 Inter,-apple-system,BlinkMacSystemFont,sans-serif;transition:transform .15s,background .15s;white-space:nowrap}.cpy-btn:hover{transform:translateY(-1px);background:#9af0d1}.cpy-btn.copied{background:#bcd3ff;color:#10234c}");
            html.append(".expires{display:block;margin-top:20px;color:var(--danger);font:700 12px/1.3 ui-monospace,SFMono-Regular,Menlo,monospace;letter-spacing:.04em}.info{margin-top:20px;background:rgba(17,26,46,.78);border:1px solid var(--line);border-radius:14px;padding:22px;color:var(--muted)}.info strong{display:block;color:#fff;font-size:14px;margin-bottom:14px}.connection-line{display:flex;gap:14px;align-items:flex-start;padding:8px 0;border-top:1px solid rgba(72,94,137,.35)}.connection-line:first-of-type{border-top:0}.connection-line span{min-width:100px;color:var(--muted);font-weight:700;font-size:13px}.connection-line code{color:#d9e5ff;overflow-wrap:anywhere;font:500 13px/1.45 ui-monospace,SFMono-Regular,Menlo,monospace}");
            html.append("input{width:100%;padding:12px;border-radius:8px;border:1px solid var(--line);background:#09101f;color:#fff;font-size:16px}button[type=submit]{margin-top:16px;border:0;border-radius:8px;background:var(--accent);padding:11px 16px;color:var(--accent-ink);font-weight:700;cursor:pointer}@media(max-width:620px){.shell{width:min(100% - 28px,900px);padding-top:38px}.masthead{display:block}.secure-mark{display:inline-block;margin-top:22px}.credential{padding:18px}.credential-row{grid-template-columns:1fr;gap:8px}.cpy-btn{justify-self:start}.connection-line{display:block}.connection-line span{display:block;margin-bottom:4px}}</style></head><body>");
            html.append("<main class=\"shell\"><header class=\"masthead\"><div><span class=\"eyebrow\">").append(Messages.get("cert_login_eyebrow")).append("</span><h1>").append(Messages.get("cert_login_heading")).append("</h1><p class=\"subtitle\">").append(Messages.get("cert_login_subtitle")).append("</p></div><span class=\"secure-mark\">TLS / CERTIFICATE</span></header>");

            if (certChain != null && certChain.length > 0) {
                try {
                    java.security.KeyStore trustStore = trustStores.get(store);
                    if (trustStore == null) {
                        html.append("<div class=\"info\">").append(Messages.get("cert_store_not_found", escHtml(store))).append("</div>");
                        html.append("</body></html>");
                        html(resp, 200, html.toString());
                        return;
                    }
                    var fingerprint = certificateChallenges.verifyChain(
                        java.util.List.of(certChain), trustStore);

                    // quem o certificado identifica manda; o parâmetro só vale quando ele não identifica ninguém
                    String requested = req.getParameter("user");
                    String declared = certificateIdentity(trustStores, store, certChain[0]);
                    if (declared != null && requested != null && !requested.isBlank() && !declared.equals(requested)) {
                        html.append("<div class=\"info\">").append(Messages.get("cert_user_mismatch")).append("</div>");
                        html.append("</body></html>");
                        html(resp, 200, html.toString());
                        return;
                    }
                    String user = declared != null ? declared : requested;
                    System.err.println("{\"event\":\"certificate_login\",\"subject\":\""
                        + esc(certChain[0].getSubjectX500Principal().getName())
                        + "\",\"issuer\":\"" + esc(certChain[0].getIssuerX500Principal().getName())
                        + "\",\"extracted_user\":\"" + esc(user == null ? "" : user) + "\"}");

                    if (user == null || user.isBlank()) {
                        html.append("<div class=\"info\">").append(Messages.get("cert_no_user")).append("</div>");
                        html.append("<form method=\"get\">");
                        html.append("<input type=\"hidden\" name=\"ns\" value=\"").append(escHtml(ns)).append("\">");
                        html.append("<input type=\"hidden\" name=\"db\" value=\"").append(escHtml(db)).append("\">");
                        html.append("<label>").append(Messages.get("cert_type_cpf")).append("<br>");
                        html.append("<input type=\"text\" name=\"user\" pattern=\"[0-9]{11}|[0-9]{14}\" required style=\"font-size:18px;padding:8px;width:100%\">");
                        html.append("</label><br><br><button type=\"submit\" style=\"padding:10px 20px;font-size:16px\">").append(Messages.get("cert_confirm")).append("</button>");
                        html.append("</form>");
                        html.append("</body></html>");
                        html(resp, 200, html.toString());
                        return;
                    }

                    if (!user.matches("[0-9]{11}|[0-9]{14}")) {
                        html.append("<div class=\"info\">").append(Messages.get("cert_invalid_cpf", escHtml(user))).append("</div>");
                        html.append("</body></html>");
                        html(resp, 200, html.toString());
                        return;
                    }

                    long remainingSec = auth.remainingCooldown(user, store);
                    if (remainingSec > 0) {
                        html.append("<div class=\"info\" style=\"border-color:var(--danger)\"><strong>").append(Messages.get("cert_credential_unavailable")).append("</strong>");
                        html.append("<p>").append(Messages.get("cert_rate_limited", remainingSec)).append("</p></div>");
                        html.append("</body></html>");
                        html(resp, 200, html.toString());
                        return;
                    }

                    String credential = declared != null
                        ? auth.issueCredentialForCertificate(user, store, fingerprint.fingerprint())
                        : auth.issueTemporaryCredential(user, store, fingerprint.fingerprint());

                    String copyUserLabel = Messages.get("cert_copy_user");
                    String copyPassLabel = Messages.get("cert_copy_password");
                    String copiedLabel = Messages.get("cert_copied");

                    html.append("<section class=\"credential\"><div class=\"credential-head\"><span class=\"credential-title\">").append(Messages.get("cert_credential_ready")).append("</span><span class=\"status\">").append(Messages.get("cert_verified")).append("</span></div>");
                    html.append("<div class=\"credential-row\"><span class=\"label\">").append(Messages.get("cert_user_label")).append("</span>");
                    html.append("<code id=\"cred-user\" class=\"secret\">").append(escHtml(user)).append("</code>");
                    html.append("<button class=\"cpy-btn\" data-copy=\"cred-user\" onclick=\"copyToClipboard('cred-user','")
                        .append(escHtml(copyUserLabel)).append("','").append(escHtml(copiedLabel)).append("')\">")
                        .append(copyUserLabel).append("</button>");
                    html.append("</div>");
                    html.append("<div class=\"credential-row\"><span class=\"label\">").append(Messages.get("cert_password_label")).append("</span>");
                    html.append("<code id=\"cred-pass\" class=\"secret\">").append(escHtml(credential)).append("</code>");
                    html.append("<button class=\"cpy-btn\" data-copy=\"cred-pass\" onclick=\"copyToClipboard('cred-pass','")
                        .append(escHtml(copyPassLabel)).append("','").append(escHtml(copiedLabel)).append("')\">")
                        .append(copyPassLabel).append("</button>");
                    html.append("</div><span id=\"expires\" class=\"expires\"></span></section>");
                    html.append("<script>function copyToClipboard(e,b,c){var t=document.getElementById(e);")
                        .append("navigator.clipboard.writeText(t.textContent).then(function(){")
                        .append("var btn=document.querySelector('[data-copy=\"'+e+'\"]');btn.textContent=c;btn.className='cpy-btn copied';")
                        .append("setTimeout(function(){btn.textContent=b;btn.className='cpy-btn'},2000)})}var n=60,e=document.getElementById('expires');")
                        .append("function tick(){e.textContent='").append(escHtml(Messages.get("cert_expires_template"))).append("'.replace('__SECONDS__',n);if(n>0){n--;setTimeout(tick,1000)}}tick()</script>");
                    html.append("<div class=\"info\">");
                    html.append("<strong>").append(Messages.get("cert_connection")).append("</strong>");
                    html.append("<div class=\"connection-line\"><span>").append(Messages.get("cert_url_label")).append("</span><code>jdbc:axonbase:ws://").append(escHtml(req.getServerName()));
                    html.append(":8080/rpc/ws?ns=").append(escHtml(ns)).append("&amp;db=").append(escHtml(db)).append("</code></div>");
                    html.append("<div class=\"connection-line\"><span>").append(Messages.get("cert_user_field")).append("</span><code>").append(escHtml(user)).append("</code></div>");
                    html.append("<div class=\"connection-line\"><span>").append(Messages.get("cert_password_field")).append("</span><code>").append(escHtml(credential)).append("</code></div>");
                    html.append("<p>").append(Messages.get("cert_ns_db")).append("</p>");
                    html.append("</div>");
                } catch (Exception e) {
                    html.append("<div class=\"info\">").append(Messages.get("cert_error", escHtml(e.getMessage()))).append("</div>");
                }
            } else {
                html.append("<div class=\"info\">").append(Messages.get("cert_no_chain")).append("</div>");
            }
            html.append("</main></body></html>");
            html(resp, 200, html.toString());
        }

        private String escHtml(String s) {
            if (s == null) return "";
            return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
        }
    }

    private final class ShardMoveServlet extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            Session s = withNames(req);
            if (requireAdmin(s, resp)) {
                return;
            }
            json(resp, 501, "{\"error\":{\"code\":\"NOT_IMPLEMENTED\",\"message\":\""
                + esc(Messages.get("http_shard_not_implemented")) + "\"}}");
        }
    }

    private static boolean opensLiveQuery(String body) {
        if (!body.toLowerCase(java.util.Locale.ROOT).contains("live")) {
            return false;
        }
        try {
            return com.axonbase.parser.AxonQl.parse(body).statements().stream()
                .anyMatch(com.axonbase.parser.ast.Statement.Live.class::isInstance);
        } catch (RuntimeException invalid) {
            return false; // o erro de sintaxe sai pelo caminho normal
        }
    }

    private final class SqlServlet extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            String body = readBody(req);
            // Só um nó que não é o líder (para redirecionar) ou um pedido de consistência precisam saber se a
            // instrução escreve; fora disso custaria um parse a mais em toda requisição.
            boolean follower = !clusterStatus.leading();
            boolean classify = follower || req.getHeader(READ_CONSISTENCY_HEADER) != null;
            boolean mutation = classify && com.axonbase.core.engine.Datastore.isMutation(body);
            if (follower && mutation && redirectWrites(req, resp)) {
                return;
            }
            Session s = withNames(req);
            if (requireAuthenticated(s, resp)) {
                return;
            }
            if (classify && !mutation && refusedRead(req, resp)) {
                return;
            }
            if (opensLiveQuery(body)) {
                // o HTTP responde e fecha: não há por onde entregar os avisos
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("live_needs_channel")) + "\"}");
                return;
            }
            AxonValue result = null;
            String error = null;
            boolean outcomeUnknown = false;
            Throwable failure = null;
            long startedNanos = System.nanoTime();
            ActivityRegistry.Running run = activity.begin(ActivityRegistry.userOf(s), s.namespace(), s.database(), body,
                "http", req.getRemoteAddr(), null, s);
            run.handle().requestWorkload(req.getHeader("Axon-Workload"));
            if (config.queryTimeout() > 0) {
                Deadline.Result<AxonValue> done = Deadline.run(queryExecutor, config.queryTimeout(), ds, s,
                    () -> run.handle().cancel("timeout"), () -> executeTracked(run, body, s));
                switch (done.outcome()) {
                    case COMPLETED -> {
                        result = done.value();
                        failure = done.failure();
                        if (failure != null) {
                            error = describe(failure);
                            outcomeUnknown = failure instanceof com.axonbase.core.cluster.CommitOutcomeUnknownException;
                        }
                    }
                    case TIMED_OUT -> error = Messages.get("query_timeout");
                    case PARTIAL -> error = Messages.get("query_timeout_partial");
                    case UNKNOWN -> {
                        error = new com.axonbase.core.cluster.CommitOutcomeUnknownException(outcomeGroup(),
                            done.failure()).getMessage();
                        outcomeUnknown = true;
                    }
                }
            } else {
                try {
                    result = executeTracked(run, body, s);
                } catch (RuntimeException e) {
                    failure = e;
                    error = describe(e);
                    outcomeUnknown = e instanceof com.axonbase.core.cluster.CommitOutcomeUnknownException;
                }
            }
            activity.end(run, error != null, run.handle().cancelled());
            metrics.query(System.nanoTime() - startedNanos, error != null);
            if (outcomeUnknown) {
                outcomeUnknown(resp, error);
            } else if (RetryableRefusals.overloaded(resp, failure)) {
                return;
            } else if (lostLeadership(req, resp, failure, body)) {
                return;
            } else if (error != null) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(error) + "\"}");
            } else {
                json(resp, 200, AxonJson.write(result));
            }
        }
    }

    /** Uma falha sem mensagem continua sendo falha: responde o tipo dela. */
    private static String describe(Throwable failure) {
        return failure.getMessage() != null ? failure.getMessage() : failure.getClass().getSimpleName();
    }

    /**
     * O que a rota dos shards tem em comum com o {@code /sql}: a consulta aparece na atividade, pode ser cancelada,
     * conta nas métricas e respeita o prazo de consulta. A manutenção dos shards (só root) não tem prazo, porque a
     * cópia de uma movimentação de slots lê tabelas inteiras.
     */
    private com.axonbase.core.shard.ShardReply trackShard(HttpServletRequest req, Session s,
            com.axonbase.core.shard.ShardRequest request,
            java.util.function.Supplier<com.axonbase.core.shard.ShardReply> work) {
        ActivityRegistry.Running run = activity.begin(ActivityRegistry.userOf(s), request.namespace(),
            request.database(), request.sql(), "shard", req.getRemoteAddr(), null, s);
        run.handle().requestWorkload(req.getHeader("Axon-Workload"));
        long startedNanos = System.nanoTime();
        long timeout = request.system() ? 0 : config.queryTimeout();
        boolean failed = true;
        try {
            com.axonbase.core.shard.ShardReply reply = timeout > 0
                ? within(timeout, run, writes(request), work) : attached(run, work);
            failed = false;
            return reply;
        } finally {
            activity.end(run, failed, run.handle().cancelled());
            metrics.query(System.nanoTime() - startedNanos, failed);
        }
    }

    /** O pedido do gateway pode gravar: um bloco atômico, ou um comando não parcial que não é só leitura. */
    private static boolean writes(com.axonbase.core.shard.ShardRequest request) {
        return request.atomic() || !request.partial() && !request.sql().startsWith("__axon_")
            && Datastore.isMutation(request.sql());
    }

    /**
     * Executa em outra thread e desiste no prazo, cancelando a consulta de verdade.
     *
     * @param write o trabalho pode gravar: a interrupção não garante que o commit pare, então desistir dele tem
     *              desfecho desconhecido
     */
    private <T> T within(long timeoutMillis, ActivityRegistry.Running run, boolean write,
                         java.util.function.Supplier<T> work) {
        Future<T> future = queryExecutor.submit(() -> attached(run, work));
        try {
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            run.handle().cancel("timeout");
            future.cancel(true);
            if (write) {
                throw new com.axonbase.core.cluster.CommitOutcomeUnknownException(outcomeGroup(), e);
            }
            throw new com.axonbase.common.AxonError(-32028, Messages.get("query_timeout"));
        } catch (InterruptedException e) {
            run.handle().cancel("shutdown");
            future.cancel(true);
            Thread.currentThread().interrupt();
            if (write) {
                throw new com.axonbase.core.cluster.CommitOutcomeUnknownException(outcomeGroup(), e);
            }
            throw new com.axonbase.common.AxonError(-32000, Messages.get("query_cancelled"));
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException failure) {
                throw failure;
            }
            if (e.getCause() instanceof Error fatal) {
                throw fatal;
            }
            throw new IllegalStateException(e.getCause());
        }
    }

    /** O nome que a mensagem de desfecho desconhecido leva: o grupo do cluster, quando há um. */
    private String outcomeGroup() {
        return config.clusterId().isBlank() ? "shard" : config.clusterId();
    }

    private static <T> T attached(ActivityRegistry.Running run, java.util.function.Supplier<T> work) {
        com.axonbase.core.engine.QueryContext.Handle previous =
            com.axonbase.core.engine.QueryContext.attach(run.handle());
        try {
            return work.get();
        } finally {
            com.axonbase.core.engine.QueryContext.detach(previous);
        }
    }

    /** Executa ligando a consulta à thread, para o motor poder checar o cancelamento. */
    private AxonValue executeTracked(ActivityRegistry.Running run, String sql, Session s) {
        return attached(run, () -> ds.execute(sql, s, null));
    }

    /**
     * Falta de permissão numa rota de tabela volta no formato do {@code /sql}, e não na página de erro do servidor.
     * Os demais erros seguem como antes.
     */
    private void tableRefused(HttpServletResponse resp, com.axonbase.common.AxonError refused) throws IOException {
        if (refused.code() != -32002) {
            throw refused;
        }
        json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(refused.getMessage()) + "\"}");
    }

    private final class TableServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            String table = tablePath(req);
            Session s = withNames(req);
            if (requireAuthenticated(s, resp) || refusedRead(req, resp)) {
                return;
            }
            String sql = "SELECT * FROM " + table;
            if (refusedTableSql(resp, table, sql, com.axonbase.parser.ast.Statement.Select.class)) {
                return;
            }
            AxonValue rows;
            try {
                rows = ds.execute(sql, s, null);
            } catch (com.axonbase.common.AxonError refused) {
                if (!RetryableRefusals.overloaded(resp, refused)) {
                    tableRefused(resp, refused);
                }
                return;
            }
            json(resp, 200, AxonJson.write(rows));
        }

        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            if (redirectWrites(req, resp)) {
                return;
            }
            String table = tablePath(req);
            Session s = withNames(req);
            if (requireAuthenticated(s, resp)) {
                return;
            }
            AxonValue data = AxonJson.parseDocument(readBody(req));
            String sql = "CREATE " + table + " CONTENT " + AxonJson.write(data);
            if (refusedTableSql(resp, table, sql, com.axonbase.parser.ast.Statement.Create.class)) {
                return;
            }
            try {
                json(resp, 200, AxonJson.write(ds.execute(sql, s, null)));
            } catch (com.axonbase.core.cluster.CommitOutcomeUnknownException unknown) {
                outcomeUnknown(resp, unknown.getMessage());
            } catch (com.axonbase.core.cluster.NotLeaderException moved) {
                if (!redirectWrites(req, resp)) {
                    throw moved;
                }
            } catch (com.axonbase.common.AxonError refused) {
                tableRefused(resp, refused);
            }
        }
    }

    /** Há clientes que escrevem os campos vazios como {@code null}: vale o mesmo que não mandar. */
    private static AxonValue orAbsent(AxonValue value) {
        return value == null || value.isNull() ? null : value;
    }

    private final class SigninServlet extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            String body = readBody(req);
            AxonValue v = AxonJson.parseDocument(body);
            if (!v.isObject() || !v.asObject().containsKey("user") || !v.asObject().containsKey("pass")) {
                json(resp, 400, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_invalid")) + "\"}");
                return;
            }
            String user = v.asObject().get("user").asString();
            String pass = v.asObject().get("pass").asString();
            // usuário de namespace ou de banco de dados diz onde foi definido; sem isso só o de escopo root entra
            AxonValue ns = orAbsent(v.asObject().get("ns"));
            AxonValue db = orAbsent(v.asObject().get("db"));
            if (ns != null && !ns.isString() || db != null && !db.isString()) {
                json(resp, 400, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_invalid")) + "\"}");
                return;
            }
            String token;
            if (auth != null) {
                token = auth.signin(user, pass, ns == null ? null : ns.asString(), db == null ? null : db.asString(),
                    null);
            } else {
                token = Jwt.sign(secret, Map.of("id", user), 3600_000L).value();
            }
            metrics.signin(token != null);
            if (token == null) {
                json(resp, 401, "{\"code\":-32002,\"message\":\"" + esc(Messages.get("auth_invalid")) + "\"}");
                return;
            }
            json(resp, 200, "{\"code\":200,\"details\":\"" + esc(Messages.get("http_auth_success")) + "\",\"token\":\"" + token + "\"}");
        }
    }

    private static String rpcFailure(int code, String message) {
        return "{\"id\":null,\"error\":{\"code\":" + code + ",\"message\":\"" + esc(message) + "\"}}";
    }

    private final class RpcServlet extends HttpServlet {
        final RpcDispatcher dispatcher;

        RpcServlet(Datastore ds) {
            this.dispatcher = new RpcDispatcher(ds);
        }

        RpcServlet(Datastore ds, com.axonbase.server.auth.AuthService auth, boolean requireAuth,
                   TrustStoreRegistry trustStores, CertificateChallengeService challenges) {
            this.dispatcher = new RpcDispatcher(ds, auth, requireAuth, 0, trustStores, challenges);
        }

        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            Session s = withNames(req);
            String body = readBody(req);
            String respBody;
            if (config.queryTimeout() > 0) {
                Deadline.Result<String> done = Deadline.run(queryExecutor, config.queryTimeout(), ds, s,
                    () -> activity.cancelOwner(s, "timeout"), () -> dispatcher.dispatch(body, s));
                respBody = switch (done.outcome()) {
                    case COMPLETED -> done.failure() == null ? done.value()
                        : "{\"id\":null,\"error\":{\"code\":-32003,\"message\":\""
                            + esc(Messages.get("rpc_internal_error", done.failure().getMessage())) + "\"}}";
                    case TIMED_OUT -> rpcFailure(-32028, Messages.get("query_timeout"));
                    case PARTIAL -> rpcFailure(-32028, Messages.get("query_timeout_partial"));
                    case UNKNOWN -> RpcDispatcher.outcomeUnknownError(null,
                        new com.axonbase.core.cluster.CommitOutcomeUnknownException(outcomeGroup(), done.failure())
                            .getMessage());
                };
            } else {
                respBody = dispatcher.dispatch(body, s);
            }
            resp.setStatus(200);
            resp.setContentType("application/json");
            resp.setCharacterEncoding("UTF-8");
            resp.getWriter().write(respBody);
        }
    }

    private final class ExportServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            Session s = withNames(req);
            // a cópia leva todos os registros, sem aplicar PERMISSIONS: como o /import, é do administrador do banco
            if (requireAdmin(s, resp)) {
                return;
            }
            if (redirectWrites(req, resp)) {
                return;
            }
            String ns = s.namespace() != null ? s.namespace() : "";
            String db = s.database() != null ? s.database() : "";
            if (com.axonbase.core.security.Authz.hasDataRules(s.auth())) {
                // a exportação não aplica o filtro nem a máscara da regra
                json(resp, 403, "{\"code\":-32002,\"message\":\""
                    + esc(Messages.get("data_rule_export_refused")) + "\"}");
                return;
            }
            String dump = ds.exportDatabase(ns, db);
            resp.setStatus(200);
            resp.setContentType("text/plain");
            resp.setCharacterEncoding("UTF-8");
            resp.getWriter().write(dump);
        }
    }

    private final class ImportServlet extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            Session s = withNames(req);
            if (requireAdmin(s, resp)) {
                return;
            }
            if (s.readOnly()) {
                json(resp, 403, "{\"status\":\"ERR\",\"detail\":\"" + esc(Messages.get("session_read_only")) + "\"}");
                return;
            }
            if (redirectWrites(req, resp)) {
                return;
            }
            if (s.namespace() == null) {
                s.namespace("");
            }
            if (s.database() == null) {
                s.database("");
            }
            String dump = readBody(req);
            try {
                // a sessão da requisição leva identidade e teto de papel: cada comando do dump é autorizado
                ds.importDatabase(s, dump);
                json(resp, 200, "{\"status\":\"ok\"}");
            } catch (RuntimeException e) {
                json(resp, 400, "{\"status\":\"ERR\",\"detail\":\"" + esc(e.getMessage()) + "\"}");
            }
        }
    }

    private String readBody(HttpServletRequest req) throws IOException {
        return new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private Session withNames(HttpServletRequest req) {
        Session s = Session.create();
        String ns = req.getHeader("Axon-Ns");
        String db = req.getHeader("Axon-Db");
        if (ns != null) {
            s.namespace(ns);
        }
        if (db != null) {
            s.database(db);
        }
        String correlationId = req.getHeader("X-Correlation-Id");
        if (correlationId != null && !correlationId.isBlank()) {
            s.vars().set("saga_corr", AxonValue.str(correlationId));
        }
        // Teto de papel: só rebaixa. Valores inválidos já foram recusados (400) pelo filtro.
        com.axonbase.core.security.Authz.Role cap = parseRoleCap(req.getHeader(ROLE_CAP_HEADER));
        if (cap != null) {
            s.roleCap(cap);
        }
        String authorization = req.getHeader("Authorization");
        if (auth != null && authorization != null && authorization.startsWith("Bearer ")) {
            Map<String, Object> claims = auth.claims(authorization.substring("Bearer ".length()));
            if (claims != null && auth.allows(claims, s.namespace(), s.database())) {
                s.auth(claimsValue(claims));
            }
        }
        return s;
    }

    static final String ROLE_CAP_HEADER = "Axon-Role-Cap";

    /** Interpreta o cabeçalho Axon-Role-Cap: viewer ou operator; ausente dá null; outro valor dá IllegalArgumentException. */
    static com.axonbase.core.security.Authz.Role parseRoleCap(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "viewer" -> com.axonbase.core.security.Authz.Role.VIEWER;
            case "operator" -> com.axonbase.core.security.Authz.Role.OPERATOR;
            default -> throw new IllegalArgumentException(Messages.get("http_role_cap_invalid", raw));
        };
    }

    static AxonValue claimsValue(Map<String, Object> claims) {
        Map<String, AxonValue> out = new java.util.LinkedHashMap<>();
        claims.forEach((key, value) -> out.put(key, value instanceof Number n
            ? AxonValue.num(n.longValue()) : value instanceof Boolean b
                ? AxonValue.bool(b) : value == null ? AxonValue.nul() : AxonValue.str(String.valueOf(value))));
        return AxonValue.object(out);
    }

    /** A rota de tabela só executa uma sentença do tipo dela; o nome vem da URL. Responde 400 quando recusa. */
    private boolean refusedTableSql(HttpServletResponse resp, String table, String sql,
                                    Class<? extends com.axonbase.parser.ast.Statement> expected) throws IOException {
        try {
            // "--" abre comentário e cortaria o resto do comando
            if (table.contains("--")) {
                throw new IllegalArgumentException(Messages.get("rpc_identifier_invalid", table));
            }
            com.axonbase.parser.AxonQl.requireSingle(sql, expected);
            return false;
        } catch (IllegalArgumentException | com.axonbase.common.AxonError invalid) {
            json(resp, 400, "{\"code\":-32700,\"message\":\"" + esc(invalid.getMessage()) + "\"}");
            return true;
        }
    }

    private String tablePath(HttpServletRequest req) {
        String rest = req.getPathInfo() == null ? "" : req.getPathInfo();
        return rest.startsWith("/") ? rest.substring(1) : rest;
    }

    private static String orEmpty(String v) {
        return v == null ? "" : v;
    }

    private static String valueOf(AxonValue value) {
        return value != null && value.isString() ? value.asString() : "";
    }

    private static Map<String, AxonValue> mapOf(AxonValue v) {
        return v.isObject() ? v.asObject() : Map.of();
    }

    private static void json(HttpServletResponse resp, int status, String body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.getWriter().write(body);
    }

    private static void html(HttpServletResponse resp, int status, String body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("text/html; charset=UTF-8");
        resp.setCharacterEncoding("UTF-8");
        resp.getWriter().write(body);
    }

    private static String rpcError(AxonValue id, int code, String msg) {
        return "{\"id\":" + idJson(id) + ",\"error\":{\"code\":" + code + ",\"message\":\"" + esc(msg) + "\"}}";
    }

    private static String idJson(AxonValue id) {
        return id == null ? "null" : AxonJson.write(id);
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    /** Usuário que o próprio certificado declara, pela regra do truststore; {@code null} quando não declara. */
    static String certificateIdentity(TrustStoreRegistry stores, String store,
                                      java.security.cert.X509Certificate certificate) {
        return stores.usesIcpBrasilCollector(store)
            ? extractIcpBrasilUserId(certificate)
            : stores.collectUser(store, certificate);
    }

    /**
     * Extrai CPF ou CNPJ de um certificado ICP-Brasil.
     *
     * <p>Ordem de busca:
     * 1) OIDs do Subject DN (2.16.76.1.3.1 / 2.16.76.1.3.7);
     * 2) CN do formato ICP-Brasil "NOME:CPF" ou "NOME:CNPJ";
     * 3) Extensões do certificado 2.16.76.1.3.1 (pessoa física) e
     *    2.16.76.1.3.7 (pessoa jurídica), onde o CPF/CNPJ fica numa
     *    UTF8String/PrintableString dentro do DER da extensão.</p>
     */
    private static String extractIcpBrasilUserId(java.security.cert.X509Certificate certificate) {
        try {
            LdapName ldapName = new LdapName(certificate.getSubjectX500Principal().getName());
            for (Rdn rdn : ldapName.getRdns()) {
                String type = rdn.getType();
                if ("2.16.76.1.3.1".equals(type) || "2.16.76.1.3.7".equals(type)
                    || "CN".equalsIgnoreCase(type)) {
                    String value = String.valueOf(rdn.getValue());
                    String digits = findIcpDigits(value);
                    if (digits != null) {
                        return digits;
                    }
                }
            }
        } catch (Exception ignored) {
            // segue para a extensão
        }
        String fromExtension = extractIcpOidExtension(certificate, "2.16.76.1.3.1");
        if (fromExtension != null) {
            return fromExtension;
        }
        return extractIcpOidExtension(certificate, "2.16.76.1.3.7");
    }

    /** Extrai CPF/CNPJ do subject DN (CN=ALVARO:CPF ou OID 2.16.76.1.3.x). */
    private static String findIcpDigits(String value) {
        if (value == null) {
            return null;
        }
        // Formato "NOME:CPF"
        int colon = value.lastIndexOf(':');
        if (colon > 0 && colon < value.length() - 1) {
            String digits = value.substring(colon + 1).replaceAll("[^0-9]", "");
            if (digits.length() == 11 || digits.length() == 14) {
                return digits;
            }
        }
        // Número direto
        for (String chunk : value.replaceAll("[^0-9]", " ").trim().split("\\s+")) {
            String digits = chunk;
            if (digits.length() == 11 || digits.length() == 14) {
                return digits;
            }
        }
        return null;
    }

    /**
     * Lê a extensão 2.16.76.1.3.1 (pessoa física) ou 2.16.76.1.3.7 (pessoa
     * jurídica) da ICP-Brasil. O valor é um OCTET STRING que envolve uma
     * estrutura DER; o CPF/CNPJ está numa UTF8String/PrintableString nos bytes.
     * Percorre o DER em busca de strings com 11 ou 14 dígitos.
     */
    private static String extractIcpOidExtension(java.security.cert.X509Certificate certificate, String oid) {
        try {
            byte[] octetString = certificate.getExtensionValue(oid);
            if (octetString == null || octetString.length < 4) {
                return null;
            }
            // Descartar o OCTET STRING externo (tag 0x04 + comprimento)
            byte[] content = unwrapOctetString(octetString);
            if (content == null) {
                return null;
            }
            String firstName = null;
            int i = 0;
            while (i < content.length) {
                int tag = content[i] & 0xFF;
                int clazz = tag >> 6;
                int constructed = tag & 0x20;
                int tagNumber = tag & 0x1F;
                i++;
                int[] len = {0};
                i = skipLength(content, i, len);
                if (i + len[0] > content.length) {
                    break;
                }
                boolean isString = tagNumber == 12 || tagNumber == 19 || tagNumber == 20
                    || tagNumber == 22 || tagNumber == 30; // UTF8, Printable, IA5, etc.
                if (isString && clazz == 0 && constructed == 0) {
                    String text = new String(content, i, len[0], java.nio.charset.StandardCharsets.UTF_8);
                    String digits = findIcpDigits(text);
                    if (digits != null) {
                        return digits;
                    }
                }
                if (firstName == null && (tagNumber == 12 || tagNumber == 19)) {
                    firstName = new String(content, i, len[0], java.nio.charset.StandardCharsets.UTF_8);
                }
                i += len[0];
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] unwrapOctetString(byte[] octetString) {
        // tag 0x04, depois comprimento
        if (octetString.length < 2 || (octetString[0] & 0xFF) != 0x04) {
            return null;
        }
        int i = 1;
        if ((octetString[i] & 0x80) != 0) {
            int n = octetString[i] & 0x7F;
            int len = 0;
            for (int j = 0; j < n; j++) {
                len = (len << 8) | (octetString[++i] & 0xFF);
            }
            i++;
            byte[] out = new byte[len];
            System.arraycopy(octetString, i, out, 0, len);
            return out;
        }
        int len = octetString[i] & 0xFF;
        byte[] out = new byte[len];
        System.arraycopy(octetString, i + 1, out, 0, len);
        return out;
    }

    private static int skipLength(byte[] data, int i, int[] len) {
        if (i >= data.length) {
            return data.length;
        }
        int first = data[i] & 0xFF;
        i++;
        if ((first & 0x80) == 0) {
            len[0] = first;
            return i;
        }
        int n = first & 0x7F;
        int length = 0;
        for (int j = 0; j < n && i < data.length; j++) {
            length = (length << 8) | (data[i++] & 0xFF);
        }
        len[0] = length;
        return i;
    }
}
