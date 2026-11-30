package com.axonbase.core.security;

import com.axonbase.common.AxonError;
import com.axonbase.common.Messages;
import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Sessão somente leitura: caminhos indiretos que ainda gravavam ou liam além do próprio banco")
class ReadOnlyBypassTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session token(String roles) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str("quem-" + roles));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str(roles));
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Session cappedRoot() {
        Session s = local();
        s.roleCap(Authz.Role.VIEWER);
        s.auth(AxonValue.object(Map.of("id", AxonValue.str("root"), "scope", AxonValue.str("ROOT"),
            "roles", AxonValue.str("admin"))));
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.execute("CREATE semente:1 CONTENT {v: 'x'}", local(), null);
        return ds;
    }

    private static void assertForbidden(Datastore ds, String sql, Session session) {
        AxonError refused = assertThrows(AxonError.class, () -> ds.execute(sql, session, null), sql);
        assertEquals(-32002, refused.code(), sql + " -> " + refused.getMessage());
    }

    // ------------------------------------------------------------- CANCEL

    @Test
    void cancelSemTransacaoNaoReconstroiOCatalogo() {
        Datastore ds = ds();
        long before = ds.catalogRebuilds();

        ds.execute("CANCEL", token("viewer"), null);

        assertEquals(before, ds.catalogRebuilds());
    }

    @Test
    void cancelDeQuemSoLeuNaoReconstroiOCatalogoDepoisDeDdlAlheio() {
        Datastore ds = ds();
        Session viewer = token("viewer");
        ds.execute("BEGIN", viewer, null);
        ds.execute("DEFINE TABLE depois SCHEMALESS", local(), null);
        long before = ds.catalogRebuilds();

        ds.execute("CANCEL", viewer, null);

        assertEquals(before, ds.catalogRebuilds());
    }

    @Test
    void cancelDeQuemPassouASoLerAindaDesfazOCatalogoQueAlterou() {
        Datastore ds = ds();
        Session session = token("admin");
        ds.execute("BEGIN", session, null);
        ds.execute("SAVEPOINT a", session, null);
        ds.execute("DEFINE TABLE sobra SCHEMALESS", session, null);
        ds.execute("ROLLBACK TO a", session, null);
        session.auth(token("viewer").auth());

        ds.execute("CANCEL", session, null);

        assertTrue(!ds.execute("INFO FOR DATABASE", local(), null).asObject().get("tables").toString()
            .contains("sobra"));
    }

    // ------------------------------------------------------------- SECURITY DEFINER

    @Test
    void funcaoDefinerNaoDevolveALigacaoAQuemSoLe() {
        Datastore ds = ds();
        ds.execute("DEFINE DATABASE LINK \"remoto\" CONNECT BY \"ws://127.0.0.1:1/rpc/ws\" "
            + "WITH ns = \"app\" db = \"main\" user = \"u\" password = \"p\"", local(), null);
        ds.execute("CREATE FUNCTION espia() SECURITY DEFINER AS $$ return db.query('SELECT * FROM remoto.t') $$",
            token("admin"), null);

        RuntimeException refused = assertThrows(RuntimeException.class,
            () -> ds.execute("RETURN espia()", token("viewer"), null));

        assertTrue(refused.getMessage().contains(Messages.get("session_read_only_link")), refused.getMessage());
    }

    @Test
    void funcaoDefinerNaoCriaTabelaParaQuemSoLe() {
        Datastore ds = ds();
        ds.execute("CREATE FUNCTION conta() SECURITY DEFINER AS $$ return db.count('SELECT * FROM fantasma') $$",
            token("admin"), null);
        Session viewer = token("viewer");

        ds.execute("RETURN conta()", viewer, null);

        assertTrue(!ds.execute("INFO FOR DATABASE", local(), null).asObject().get("tables").toString()
            .contains("fantasma"));
        assertEquals("quem-viewer", viewer.auth().asObject().get("id").asString());
    }

    @Test
    void quemEscreveContinuaEscrevendoDepoisDeChamarUmaFuncaoDefiner() {
        Datastore ds = ds();
        ds.execute("CREATE FUNCTION um() SECURITY DEFINER AS $$ return 1 $$", token("admin"), null);
        Session editor = token("editor");

        ds.execute("RETURN um()", editor, null);

        assertDoesNotThrow(() -> ds.execute("CREATE semente:2 SET v = 'y'", editor, null));
    }

    // ------------------------------------------------------------- dados de outros bancos

    @ParameterizedTest
    @ValueSource(strings = {"SELECT * FROM AUDIT_CASES", "SELECT count() FROM audit_cases GROUP ALL",
        "DESCRIBE SAGA pedido"})
    void quemSoLeUmBancoNaoVeOQueEDoServidorInteiro(String sql) {
        Datastore ds = ds();
        ds.execute("CREATE SAGA pedido WITH DATABASES 'outro'", local(), null);

        assertForbidden(ds, sql, token("viewer"));
        assertDoesNotThrow(() -> ds.execute(sql, cappedRoot(), null), sql);
        assertDoesNotThrow(() -> ds.execute(sql, token("admin"), null), sql);
    }

    // ------------------------------------------------------------- leituras que gravavam

    @Test
    void consultarUmaSagaNaoCriaOBancoDoLedger() {
        Datastore ds = ds();

        AxonValue reply = ds.execute("SHOW SAGA TRANSACTION pedido 'nao-existe'", cappedRoot(), null);

        assertTrue(reply.asObject().get("saga").isNull());
        assertNull(ds.findDatabase("system", "saga"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"RETURN kv::get('k')", "RETURN kv::scan('')"})
    void lerChaveVencidaNaoApagaNada(String sql) {
        MemoryBackend backend = new MemoryBackend();
        Datastore ds = new Datastore(backend);
        ds.createDatabase("app", "main");
        ds.execute("RETURN kv::set('k', 1, 60)", local(), null);
        backend.put("KV|app|main|ttl|k", "1".getBytes(StandardCharsets.UTF_8));

        AxonValue read = ds.execute(sql, token("viewer"), null);

        assertTrue(read.isNone() || read.isArray() && read.asArray().isEmpty(), read.toString());
        assertTrue(backend.get("KV|app|main|k").isPresent());
    }
}
