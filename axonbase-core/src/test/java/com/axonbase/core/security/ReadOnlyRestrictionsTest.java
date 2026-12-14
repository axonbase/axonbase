package com.axonbase.core.security;

import com.axonbase.common.AxonError;
import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Sessão somente leitura: não cria, não sai do servidor, não vê o que o token não alcança")
class ReadOnlyRestrictionsTest {

    private static final int FORBIDDEN = -32002;

    private static Session local(String db) {
        Session s = Session.create();
        s.namespace("app");
        s.database(db);
        return s;
    }

    private static Session token(String scope, String roles) {
        Session s = local("main");
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str("quem"));
        claims.put("scope", AxonValue.str(scope));
        if (!"ROOT".equals(scope)) {
            claims.put("ns", AxonValue.str("app"));
        }
        if ("DATABASE".equals(scope)) {
            claims.put("db", AxonValue.str("main"));
        }
        claims.put("roles", AxonValue.str(roles));
        s.auth(AxonValue.object(claims));
        return s;
    }

    /** Raiz com o teto Axon-Role-Cap: viewer, como o painel usa. */
    private static Session cappedRoot(String ns, String db) {
        Session s = Session.create();
        s.namespace(ns);
        s.database(db);
        s.roleCap(Authz.Role.VIEWER);
        s.auth(AxonValue.object(Map.of("id", AxonValue.str("root"), "scope", AxonValue.str("ROOT"),
            "roles", AxonValue.str("admin"))));
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.createDatabase("app", "outro");
        ds.execute("CREATE semente:1 CONTENT {v: 'x'}", local("main"), null);
        return ds;
    }

    private static Datastore withLink() {
        Datastore ds = ds();
        ds.execute("DEFINE DATABASE LINK \"remoto\" CONNECT BY \"ws://127.0.0.1:1/rpc/ws\" "
            + "WITH ns = \"app\" db = \"main\" user = \"u\" password = \"p\"", local("main"), null);
        return ds;
    }

    private static List<String> tables(Datastore ds) {
        return ds.execute("INFO FOR DATABASE", local("main"), null).asObject().get("tables").asArray().stream()
            .map(AxonValue::asString).toList();
    }

    private static void assertForbidden(Datastore ds, String sql, Session session) {
        AxonError refused = assertThrows(AxonError.class, () -> ds.execute(sql, session, null), sql);
        assertEquals(FORBIDDEN, refused.code(), sql + " -> " + refused.getMessage());
    }

    // ------------------------------------------------------------- criação implícita

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM fantasma",
        "SELECT * FROM fantasma:1",
        "EXPLAIN SELECT * FROM fantasma",
        "SELECT count() FROM fantasma GROUP ALL",
        "RETURN (SELECT * FROM fantasma)",
        "SELECT * FROM main.fantasma"})
    void lerNomeInexistenteNaoCriaTabela(String sql) {
        Datastore ds = ds();

        for (Session s : List.of(token("DATABASE", "viewer"), cappedRoot("app", "main"))) {
            assertDoesNotThrow(() -> ds.execute(sql, s, null), sql);
        }

        assertFalse(tables(ds).contains("fantasma"), tables(ds).toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM t",
        "EXPLAIN SELECT * FROM t",
        "INFO FOR DATABASE"})
    void lerBancoInexistenteNaoCriaBancoNemNamespace(String sql) {
        Datastore ds = ds();

        assertDoesNotThrow(() -> ds.execute(sql, cappedRoot("app", "nunca"), null), sql);
        assertDoesNotThrow(() -> ds.execute(sql, cappedRoot("semnome", "nunca"), null), sql);

        assertNull(ds.findDatabase("app", "nunca"));
        assertFalse(ds.namespaces().contains("semnome"), ds.namespaces().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM fantasmadb.t",
        "SELECT * FROM fantasmadb.t:1",
        "EXPLAIN SELECT * FROM fantasmadb.t"})
    void citarBancoInexistenteNaoCriaBanco(String sql) {
        Datastore ds = ds();

        // o nome também pode ser o de um DATABASE LINK que não existe: a leitura falha em vez de vir vazia
        RuntimeException refused = assertThrows(RuntimeException.class,
            () -> ds.execute(sql, cappedRoot("app", "main"), null), sql);
        assertTrue(refused.getMessage().contains("database link não encontrado: fantasmadb"), refused.getMessage());

        assertNull(ds.findDatabase("app", "fantasmadb"));
    }

    @Test
    void registroDeOutroBancoPorIdEDevolvido() {
        Datastore ds = ds();
        ds.execute("CREATE segredo:1 CONTENT {v: 'a'}", local("outro"), null);

        for (Session s : List.of(local("main"), cappedRoot("app", "main"))) {
            // um alvo de um só registro devolve o objeto, não uma lista
            AxonValue record = ds.execute("SELECT * FROM outro.segredo:1", s, null);
            assertEquals("a", record.asObject().get("v").asString());
        }
    }

    @Test
    void leituraDeQuemEscreveTambemNaoCriaTabela() {
        Datastore ds = ds();

        ds.execute("SELECT * FROM legado", token("DATABASE", "editor"), null);

        assertFalse(tables(ds).contains("legado"));
    }

    // ------------------------------------------------------------- ligação entre bancos de dados

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM remoto.t",
        "SELECT * FROM remoto.t:1",
        "EXPLAIN SELECT * FROM remoto.t",
        "RETURN (SELECT * FROM remoto.t)",
        "SELECT (SELECT * FROM remoto.t) AS x FROM semente",
        "SELECT * FROM semente WHERE v IN (SELECT VALUE v FROM remoto.t)"})
    void somenteLeituraNaoUsaLigacao(String sql) {
        Datastore ds = withLink();

        assertForbidden(ds, sql, token("DATABASE", "viewer"));
        assertForbidden(ds, sql, cappedRoot("app", "main"));
    }

    @Test
    void quemEscreveContinuaTentandoALigacao() {
        Datastore ds = withLink();

        RuntimeException unreachable = assertThrows(RuntimeException.class,
            () -> ds.execute("SELECT * FROM remoto.t", token("DATABASE", "editor"), null));

        assertTrue(!(unreachable instanceof AxonError e) || e.code() != FORBIDDEN, unreachable.getMessage());
    }

    // ------------------------------------------------------------- INFO

    @ParameterizedTest
    @ValueSource(strings = {"DATABASE", "NAMESPACE"})
    void infoForRootExigeEscopoDeRaiz(String scope) {
        Datastore ds = ds();

        for (String role : new String[] {"viewer", "editor", "admin"}) {
            assertForbidden(ds, "INFO FOR ROOT", token(scope, role));
        }
    }

    @Test
    void raizContinuaVendoInfoForRootMesmoComTetoDeLeitura() {
        Datastore ds = ds();

        AxonValue info = ds.execute("INFO FOR ROOT", cappedRoot("app", "main"), null);

        assertTrue(info.asObject().containsKey("users"));
    }

    @Test
    void infoForNamespaceMostraSoOQueOTokenAlcanca() {
        Datastore ds = ds();

        assertEquals(List.of("main"), databases(ds, token("DATABASE", "viewer")));
        assertEquals(List.of("main"), databases(ds, token("DATABASE", "admin")));
        assertEquals(List.of("main", "outro"), databases(ds, token("NAMESPACE", "viewer")));
        assertEquals(List.of("main", "outro"), databases(ds, local("main")));
    }

    private static List<String> databases(Datastore ds, Session s) {
        return ds.execute("INFO FOR NAMESPACE", s, null).asObject().get("databases").asArray().stream()
            .map(AxonValue::asString).toList();
    }

    // ------------------------------------------------------------- LIVE e KILL

    @ParameterizedTest
    @ValueSource(strings = {"LIVE SELECT * FROM semente", "LIVE SELECT * FROM fantasma", "KILL \"qualquer\""})
    void somenteLeituraNaoAbreNemEncerraConsultaAoVivo(String sql) {
        Datastore ds = ds();

        assertForbidden(ds, sql, token("DATABASE", "viewer"));
        assertForbidden(ds, sql, cappedRoot("app", "main"));
        assertFalse(tables(ds).contains("fantasma"));
    }

    @Test
    void consultaAoVivoAlheiaSobreviveAoKillDeQuemSoLe() {
        Datastore ds = ds();
        String id = ds.execute("LIVE SELECT * FROM semente", token("DATABASE", "editor"), null).asString();

        assertForbidden(ds, "KILL \"" + id + "\"", token("DATABASE", "viewer"));

        assertTrue(ds.liveBus().kill(id), "a assinatura deveria continuar registrada");
    }
}
