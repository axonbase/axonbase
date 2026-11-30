package com.axonbase.core.security;

import com.axonbase.common.AxonError;
import com.axonbase.common.Messages;
import com.axonbase.core.Session;
import com.axonbase.core.embedding.EmbeddingClient;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Embeddings: limites na leitura restrita e variáveis de ambiente permitidas como chave")
class EmbeddingReadLimitsTest {

    private static final int FORBIDDEN = -32002;

    private HttpServer server;
    private ExecutorService serverThreads;
    private String url;
    private final List<String> sent = new CopyOnWriteArrayList<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private final CountDownLatch holding = new CountDownLatch(1);
    private final Map<String, String> env = new HashMap<>();
    private Datastore ds;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverThreads = Executors.newCachedThreadPool();
        server.setExecutor(serverThreads);
        server.createContext("/v1/embeddings", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            List<AxonValue> input = AxonJson.parseDocument(body).asObject().get("input").asArray();
            StringBuilder out = new StringBuilder("{\"data\":[");
            for (int i = 0; i < input.size(); i++) {
                String text = input.get(i).asString();
                sent.add(text);
                if (text.startsWith("segura")) {
                    holding.countDown();
                    try {
                        release.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                out.append(i > 0 ? "," : "").append("{\"index\":").append(i).append(",\"embedding\":[1.0,0.1]}");
            }
            byte[] bytes = out.append("]}").toString().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/embeddings";
        env.put("EMB_KEY", "chave-de-teste");
        env.put("AXON_ROOT_PASSWORD", "segredo-do-servidor");
        ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.useEmbeddingClient(client(4));
    }

    @AfterEach
    void tearDown() {
        release.countDown();
        server.stop(0);
        serverThreads.shutdownNow();
    }

    private EmbeddingClient client(int concurrency) {
        return new EmbeddingClient(HttpClient.newHttpClient(), env::get, millis -> { }, 0, concurrency);
    }

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session viewer() {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str("quem"));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str("viewer"));
        s.auth(AxonValue.object(claims));
        return s;
    }

    private String define(String keyEnv) {
        return "DEFINE EMBEDDING default PROVIDER http URL \"" + url + "\" MODEL \"fake\" DIMENSION 2 KEY ENV \""
            + keyEnv + "\"";
    }

    private void articles() {
        ds.execute(define("EMB_KEY") + "; DEFINE TABLE artigo SCHEMAFULL; "
            + "DEFINE FIELD corpo ON TABLE artigo TYPE string; "
            + "DEFINE FIELD emb ON TABLE artigo TYPE vector<2> EMBEDDING default FROM corpo", local(), null);
        for (int i = 1; i <= 6; i++) {
            ds.execute("CREATE artigo:" + i + " CONTENT {corpo: 'texto " + i + "'}", local(), null);
        }
        sent.clear();
    }

    private void assertForbidden(String sql, Session session) {
        AxonError refused = assertThrows(AxonError.class, () -> ds.execute(sql, session, null), sql);
        assertEquals(FORBIDDEN, refused.code(), sql + " -> " + refused.getMessage());
    }

    // ------------------------------------------------------------- o que continua permitido

    @Test
    void textoFixoEVariavelContinuamValendo() {
        articles();

        ds.execute("RETURN vector::embed('motorista')", viewer(), null);
        ds.execute("SELECT vector::embed($q) AS v FROM artigo", viewer(), Map.of("q", AxonValue.str("grafo")));

        assertEquals(List.of("motorista", "grafo"), sent);
    }

    @Test
    void buscaSemanticaContinuaValendo() {
        articles();

        AxonValue rows = ds.execute("SELECT corpo FROM artigo WHERE emb @@ 'mapa'", viewer(), null);

        assertEquals(6, rows.asArray().size());
        assertEquals(List.of("mapa"), sent);
    }

    // ------------------------------------------------------------- recusas

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT vector::embed(corpo) AS v FROM artigo",
        "SELECT vector::fromstr(corpo) AS v FROM artigo",
        "SELECT vector::embed(string::concat('a: ', corpo)) AS v FROM artigo",
        "RETURN vector::embed((SELECT VALUE corpo FROM artigo)[0])",
        "SELECT corpo FROM artigo WHERE emb @@ (SELECT VALUE corpo FROM artigo)[0]"})
    void campoDaLinhaNaoSaiDoServidor(String sql) {
        articles();

        assertForbidden(sql, viewer());

        assertEquals(List.of(), sent);
    }

    @Test
    void poucosTextosDiferentesPorPedido() {
        articles();

        assertForbidden("RETURN [vector::embed('a'), vector::embed('b'), vector::embed('c'), "
            + "vector::embed('d'), vector::embed('e')]", viewer());

        assertTrue(sent.size() <= 4, sent.toString());
    }

    @Test
    void oLimiteValeParaVariasInstrucoesESubconsultas() {
        articles();

        assertForbidden("RETURN vector::embed('a'); RETURN vector::embed('b'); "
            + "RETURN (SELECT VALUE vector::embed('c') FROM artigo); "
            + "RETURN vector::embed('d'); RETURN vector::embed('e')", viewer());

        assertTrue(sent.size() <= 4, sent.toString());
    }

    @Test
    void oLimiteRecomecaACadaPedido() {
        articles();
        Session s = viewer();

        ds.execute("RETURN [vector::embed('a'), vector::embed('b'), vector::embed('c'), vector::embed('d')]", s, null);

        assertDoesNotThrow(() -> ds.execute("RETURN vector::embed('e')", s, null));
    }

    @Test
    void textoRepetidoContaUmaVez() {
        articles();

        ds.execute("RETURN [vector::embed('a'), vector::embed('a'), vector::embed('a'), vector::embed('a'), "
            + "vector::embed('a'), vector::embed('b')]", viewer(), null);

        assertEquals(List.of("a", "b"), sent);
    }

    @Test
    void textoGrandeDemaisERecusado() {
        env.put("AXON_EMBEDDING_READ_MAX_CHARS", "10");
        ds.useEmbeddingClient(client(4));
        articles();

        ds.execute("RETURN vector::embed('1234567890')", viewer(), null);
        assertForbidden("RETURN vector::embed('12345678901')", viewer());

        assertEquals(List.of("1234567890"), sent);
    }

    @Test
    void leituraRestritaNaoDisputaVagaComQuemGrava() throws Exception {
        ds.useEmbeddingClient(client(1));
        articles();
        CompletableFuture<Void> write = CompletableFuture.runAsync(
            () -> ds.execute("CREATE artigo:99 CONTENT {corpo: 'segura a vaga'}", local(), null), serverThreads);
        assertTrue(holding.await(5, TimeUnit.SECONDS));

        CompletableFuture<AxonValue> read = CompletableFuture.supplyAsync(
            () -> ds.execute("RETURN vector::embed('livre')", viewer(), null), serverThreads);

        assertDoesNotThrow(() -> read.get(3, TimeUnit.SECONDS));
        release.countDown();
        write.get(5, TimeUnit.SECONDS);
    }

    @Test
    void leituraRestritaNaoEsperaVagaIndefinidamente() throws Exception {
        env.put("AXON_EMBEDDING_READ_CONCURRENCY", "1");
        ds.useEmbeddingClient(client(4));
        ds.execute(define("EMB_KEY") + " TIMEOUT 1", local(), null);
        CompletableFuture<AxonValue> first = CompletableFuture.supplyAsync(
            () -> ds.execute("RETURN vector::embed('segura a vaga de leitura')", viewer(), null), serverThreads);
        assertTrue(holding.await(5, TimeUnit.SECONDS));

        CompletableFuture<AxonValue> second = CompletableFuture.supplyAsync(
            () -> ds.execute("RETURN vector::embed('outra')", viewer(), null), serverThreads);

        ExecutionException refused = assertThrows(ExecutionException.class, () -> second.get(3, TimeUnit.SECONDS));
        assertTrue(refused.getCause().getMessage().contains(Messages.get("embedding_read_busy")),
            refused.getCause().getMessage());
        release.countDown();
        first.handle((value, failure) -> value).get(15, TimeUnit.SECONDS);
    }

    @Test
    void quemEscreveNaoTemEssesLimites() {
        articles();

        ds.execute("SELECT vector::embed(corpo) AS v FROM artigo", local(), null);

        assertEquals(6, sent.size());
    }

    @Test
    void expressaoDeEsquemaDoAdministradorContinuaValendo() {
        articles();
        ds.execute("DEFINE TABLE nota SCHEMALESS PERMISSIONS FOR select WHERE array::len(vector::embed(v)) = 2; "
            + "CREATE nota:1 SET v = 'campo'", local(), null);

        AxonValue rows = ds.execute("SELECT * FROM nota", viewer(), null);

        assertEquals(1, rows.asArray().size());
    }

    // ------------------------------------------------------------- KEY ENV

    @ParameterizedTest
    @ValueSource(strings = {"AXON_ROOT_PASSWORD", "axon_root_password", "AXON_QUALQUER"})
    void variavelDoServidorNaoViraChave(String name) {
        AxonError refused = assertThrows(AxonError.class, () -> ds.execute(define(name), local(), null));

        assertTrue(refused.getMessage().contains(name), refused.getMessage());
    }

    @Test
    void listaDeVariaveisPermitidas() {
        env.put("AXON_EMBEDDING_ALLOWED_ENV", "OUTRA_CHAVE, AXON_ROOT_PASSWORD");

        assertThrows(AxonError.class, () -> ds.execute(define("EMB_KEY"), local(), null));
        assertThrows(AxonError.class, () -> ds.execute(define("AXON_ROOT_PASSWORD"), local(), null));
        env.put("OUTRA_CHAVE", "k");
        assertDoesNotThrow(() -> ds.execute(define("OUTRA_CHAVE"), local(), null));
    }

    @Test
    void definicaoAntigaNaoEnviaAVariavelEOServidorAindaSobe() {
        MemoryBackend backend = new MemoryBackend();
        Datastore first = new Datastore(backend);
        first.useEmbeddingClient(client(4));
        first.createDatabase("app", "main");
        Session restore = local();
        restore.restoring(true);
        first.execute(define("AXON_ROOT_PASSWORD"), restore, null);

        Datastore reopened = new Datastore(backend);
        reopened.useEmbeddingClient(client(4));

        assertThrows(AxonError.class, () -> reopened.execute("RETURN vector::embed('a')", local(), null));
        assertEquals(List.of(), sent);
    }
}
