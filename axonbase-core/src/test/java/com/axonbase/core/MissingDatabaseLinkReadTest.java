package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ler por um nome que não é DATABASE LINK nem banco do namespace falha como a escrita, sem criar banco. */
class MissingDatabaseLinkReadTest {

    private static Session session() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.createDatabase("app", "outro");
        ds.execute("CREATE semente:1 CONTENT {v: 1}", session(), null);
        Session other = session();
        other.database("outro");
        ds.execute("CREATE semente:2 CONTENT {v: 2}", other, null);
        return ds;
    }

    private static void assertLinkMissing(Datastore ds, String statement, String name) {
        RuntimeException refused = assertThrows(RuntimeException.class,
            () -> ds.execute(statement, session(), null), statement);
        assertTrue(refused.getMessage().contains("database link não encontrado: " + name), refused.getMessage());
        assertNull(ds.findDatabase("app", name), "a leitura não pode criar um banco de dados");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM \"nada\".semente",
        "SELECT * FROM nada.semente:1",
        "SELECT count() FROM nada.semente GROUP ALL",
        "SELECT * FROM semente WHERE v IN (SELECT VALUE v FROM nada.semente)",
        "RETURN (SELECT * FROM nada.semente)",
        "EXPLAIN SELECT * FROM nada.semente"})
    void leituraPorLigacaoInexistenteFalha(String statement) {
        assertLinkMissing(ds(), statement, "nada");
    }

    @Test
    void leituraDepoisDeRemoverALigacaoFalha() {
        Datastore ds = ds();
        ds.execute("DEFINE DATABASE LINK \"remoto\" CONNECT BY \"http://127.0.0.1:1\"", session(), null);
        ds.execute("DROP DATABASE LINK \"remoto\"", session(), null);

        assertLinkMissing(ds, "SELECT * FROM remoto.semente", "remoto");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM main.semente",
        "SELECT * FROM main.semente:1",
        "SELECT * FROM outro.semente",
        "SELECT * FROM outro.semente:2"})
    void leituraQualificadaDeBancoExistenteContinua(String statement) {
        AxonValue rows = ds().execute(statement, session(), null);

        assertTrue(rows.toString().contains("semente:"), rows.toString());
    }

    @Test
    void bancoDaSessaoAindaNaoCriadoContinuaLendoVazio() {
        Datastore ds = Datastore.memory();

        AxonValue rows = ds.execute("SELECT * FROM main.semente", session(), null);

        assertEquals(0, rows.asArray().size());
    }

    @Test
    void nomeDoNamespaceContinuaAceito() {
        assertDoesNotThrow(() -> ds().execute("SELECT * FROM app.semente", session(), null));
    }
}
