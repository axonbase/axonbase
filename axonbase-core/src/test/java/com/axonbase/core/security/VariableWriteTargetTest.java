package com.axonbase.core.security;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UPDATE, UPSERT e DELETE sobre uma variável valem as PERMISSIONS e os campos da tabela do registro apontado. */
class VariableWriteTargetTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session user(String id) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str(id));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str("editor"));
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE item:1 CONTENT {dono: 'ana', valor: 'meu'}");
        run(ds, "CREATE item:2 CONTENT {dono: 'bia', valor: 'segredo'}");
        run(ds, "DEFINE TABLE item SCHEMALESS PERMISSIONS FOR select WHERE dono = $auth.id "
            + "FOR update WHERE dono = $auth.id FOR delete WHERE dono = $auth.id");
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, local(), null);
    }

    private static String ofBia(Datastore ds) {
        return ds.execute("SELECT * FROM item", user("bia"), null).toString();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "UPDATE $alvo SET dono = 'ana'",
        "UPDATE $alvo CONTENT {dono: 'ana'}",
        "UPDATE $alvo MERGE {dono: 'ana'}",
        "UPDATE $alvo PATCH [{op: 'replace', path: '/dono', value: 'ana'}]",
        "UPDATE $alvo REPLACE {dono: 'ana'}",
        "UPSERT $alvo SET dono = 'ana'",
        "UPDATE $alvo SET dono = 'ana' WHERE valor = 'segredo'",
        "DELETE $alvo",
        "DELETE $alvo RETURN BEFORE"})
    void escritaPorVariavelNaoTocaRegistroNegado(String write) {
        Datastore ds = ds();
        String before = ofBia(ds);

        AxonValue result = ds.execute("LET $alvo = item:2; " + write, user("ana"), null);

        assertFalse(result.toString().contains("segredo"), result.toString());
        assertEquals(before, ofBia(ds));
    }

    @Test
    void variavelEnviadaNaRequisicaoTambemNaoPassa() {
        Datastore ds = ds();
        String before = ofBia(ds);
        Map<String, AxonValue> vars = Map.of("alvo", AxonValue.record("item", AxonValue.num(2)));

        ds.execute("UPDATE $alvo SET dono = 'ana'", user("ana"), vars);
        ds.execute("DELETE $alvo", user("ana"), vars);

        assertEquals(before, ofBia(ds));
    }

    @Test
    void escritaPorVariavelContinuaValendoParaQuemPode() {
        Datastore ds = ds();

        ds.execute("LET $meu = item:1; UPDATE $meu SET valor = 'novo'", user("ana"), null);
        assertEquals("novo", ds.execute("RETURN item:1.valor", user("ana"), null).asString());

        ds.execute("LET $meu = item:1; DELETE $meu", user("ana"), null);
        assertEquals(0, ds.execute("SELECT * FROM item", user("ana"), null).asArray().size());
        assertTrue(ofBia(ds).contains("segredo"));
    }

    private static Datastore withFields() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE livre:1 CONTENT {n: 1}");
        run(ds, "DEFINE FIELD n ON TABLE livre ASSERT $value > 0");
        run(ds, "DEFINE FIELD idade ON TABLE livre TYPE int");
        run(ds, "DEFINE FIELD marca ON TABLE livre DEFAULT 'padrao'");
        return ds;
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE $a SET n = -1", "UPDATE $a SET idade = 'abc'", "UPSERT $a SET n = -1"})
    void definicoesDeCampoValemNaEscritaPorVariavel(String write) {
        Datastore ds = withFields();

        assertThrows(RuntimeException.class,
            () -> ds.execute("LET $a = livre:1; " + write, user("ana"), null), write);

        assertEquals(1L, run(ds, "RETURN livre:1.n").asLong());
    }

    @Test
    void defaultDoCampoValeNaEscritaPorVariavel() {
        Datastore ds = withFields();

        ds.execute("LET $a = livre:1; UPDATE $a SET n = 2", user("ana"), null);

        assertEquals("padrao", run(ds, "RETURN livre:1.marca").asString());
    }
}
