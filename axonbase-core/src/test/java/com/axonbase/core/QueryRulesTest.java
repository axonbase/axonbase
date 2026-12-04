package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Gravação e consultas (1.0.4)")
class QueryRulesTest {

    private final Datastore ds = Datastore.memory();
    private final Session session = Session.create();

    @BeforeEach
    void open() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
        run("CREATE t:1 SET nome = 'b', preco = 5, q = 1");
        run("CREATE t:2 SET nome = 'a', preco = 50, q = 2");
    }

    private AxonValue run(String sql) {
        return ds.execute(sql, session, null);
    }

    private String refused(String sql) {
        return assertThrows(RuntimeException.class, () -> run(sql), sql).getMessage();
    }

    private int size(String sql) {
        return run(sql).asArray().size();
    }

    @Test
    void insertValuesSemColunasERecusado() {
        assertTrue(refused("INSERT INTO t VALUES (1, 2)").contains("INSERT"));
        assertEquals(2, size("SELECT * FROM t"));
    }

    @Test
    void upsertQueCriaLeOCampoENaoATabela() {
        run("UPDATE t:1 SET estoque = estoque + 1");
        run("UPSERT t:8 SET estoque = estoque + 1");
        assertEquals(run("SELECT * FROM t:1").asObject().get("estoque"),
            run("SELECT * FROM t:8").asObject().get("estoque"));
        run("UPSERT t:9 SET estoque = (estoque ?? 0) + 1");
        assertEquals(1L, run("SELECT * FROM t:9").asObject().get("estoque").asLong());
    }

    @Test
    void onlyDevolveUmRegistroOuErra() {
        assertTrue(run("UPDATE ONLY t:1 SET q = 3").isObject());
        assertTrue(run("SELECT * FROM ONLY t:1").isObject());
        assertTrue(run("SELECT * FROM ONLY t WHERE q = 3").isObject());
        assertTrue(run("SELECT * FROM t:1 ONLY").isObject());
        assertTrue(run("SELECT * FROM ONLY t WHERE q = 99").isNull());
        refused("SELECT * FROM ONLY t");
        refused("UPDATE ONLY t SET q = 7");
        assertEquals(0, size("SELECT * FROM t WHERE q = 7"));
    }

    @Test
    void returnAfterValeEmTodaEscrita() {
        run("CREATE t:5 SET q = 1 RETURN AFTER");
        run("INSERT INTO t {id: '6', q: 1} return after");
        run("UPSERT t:7 SET q = 1 RETURN After");
        assertEquals(9L, run("UPDATE ONLY t:5 SET q = 9 RETURN AFTER").asObject().get("q").asLong());
        run("RELATE t:1->liga->t:2 RETURN AFTER");
        run("DELETE t:7 RETURN AFTER");
        assertEquals(4, size("SELECT * FROM t"));
    }

    @Test
    void returnNaoSuportadoERecusadoAntesDeGravar() {
        refused("UPDATE t:1 SET q = 40 RETURN DIFF");
        refused("UPDATE t:1 SET q = 40 RETURN nome");
        refused("UPDATE t:1 SET q = 40 RETURN q + 1");
        refused("CREATE t:3 SET q = 40 RETURN nome");
        refused("DELETE t:1 RETURN nome");
        assertEquals(0, size("SELECT * FROM t WHERE q = 40"));
        assertEquals(2, size("SELECT * FROM t"));
        run("UPDATE t:1 SET q = 8 RETURN BEFORE");
        run("DELETE t:1 RETURN BEFORE");
    }

    @Test
    void orderByApelidoDeCampoSimples() {
        AxonValue rows = run("SELECT nome AS n FROM t ORDER BY n");
        assertEquals("a", rows.asArray().get(0).asObject().get("n").asString());
        rows = run("SELECT nome AS n FROM t ORDER BY n DESC LIMIT 1");
        assertEquals("b", rows.asArray().get(0).asObject().get("n").asString());
    }

    @Test
    void elvisEIntervalo() {
        AxonValue row = run("SELECT preco ?: 2 AS a, 0 ?: 2 AS b, 5 IN 1..10 AS c, 10 IN 1..10 AS d, "
            + "10 IN 1..=10 AS e, 11 NOT IN 1..10 AS f FROM t:1");
        assertEquals("{\"a\": 5, \"b\": 2, \"c\": true, \"d\": false, \"e\": true, \"f\": true}", row.toString());
        assertEquals(1, size("SELECT * FROM t WHERE preco IN 1..10"));
        refused("SELECT 1..10 AS x FROM t:1");
    }

    @Test
    void startELimitNegativos() {
        assertTrue(refused("SELECT * FROM t START -1").contains("START"));
        assertTrue(refused("SELECT * FROM t LIMIT -1").contains("LIMIT"));
    }

    @Test
    void tiposIncompativeisNaoSelecionam() {
        assertEquals(1, size("SELECT * FROM t WHERE preco < '10'"));
        assertEquals(0, size("SELECT * FROM t WHERE preco < 'dez'"));
        assertEquals(0, size("SELECT * FROM t WHERE nome > 3"));
        assertEquals(0, size("SELECT * FROM t WHERE nome < true"));
        run("CREATE ev:1 SET quando = <datetime> '2026-01-01T00:00:00Z'");
        assertEquals(0, size("SELECT * FROM ev WHERE quando > '2030-01-01T00:00:00Z'"));
        assertEquals(1, size("SELECT * FROM ev WHERE quando < '2030-01-01'"));
        assertEquals(0, size("SELECT * FROM ev WHERE quando < 'amanha'"));
    }

    @Test
    void variavelInexistenteEErro() {
        assertTrue(refused("SELECT * FROM t WHERE nome = $nada").contains("$nada"));
        refused("RETURN $nada");
        assertEquals(1, size("SELECT * FROM t WHERE nome = ($nada ?? 'a')"));
        run("LET $n = 'a'");
        assertEquals(1, size("SELECT * FROM t WHERE nome = $n"));
    }

    @Test
    void funcoesValidamArgumentos() {
        refused("SELECT math::round('doze') AS x FROM t:1");
        refused("SELECT string::uppercase() AS x FROM t:1");
        refused("SELECT string::uppercase('a', 'b') AS x FROM t:1");
        assertEquals("{\"x\": 2}", run("SELECT math::round('1.6') AS x FROM t:1").toString());
    }

    @Test
    void fromTypeRecord() {
        assertEquals("b", run("SELECT * FROM type::record('t', 1)").asObject().get("nome").asString());
        refused("SELECT * FROM type::table('t')");
    }

    @Test
    void agregacaoRecusaOQueViriaDeUmRegistroQualquer() {
        assertTrue(refused("SELECT count() FROM t HAVING count() > 5").contains("GROUP"));
        refused("SELECT nome, count() FROM t GROUP ALL");
        refused("SELECT nome, count() FROM t");
        refused("SELECT * FROM t WHERE sum(preco) > 1");
        refused("SELECT * FROM t WHERE count() > 1");
        refused("SELECT q, count() FROM t GROUP BY q HAVING nome = 'a'");
        assertEquals(2, size("SELECT q, count() AS c FROM t GROUP BY q HAVING c > 0 AND q > 0"));
        assertEquals(1, size("SELECT q AS g, count() FROM t GROUP BY g HAVING g = 1"));
        assertEquals(0, size("SELECT count() FROM t GROUP ALL HAVING count() > 5"));
    }

    @Test
    void upsertComWhereCriaOQueNaoExisteEPreservaOExistente() {
        assertEquals(0, size("UPSERT t:1 SET q = 100 WHERE q > 10"));
        assertEquals(1, size("UPSERT t:50 SET q = 1 WHERE q > 10"));
    }
}
