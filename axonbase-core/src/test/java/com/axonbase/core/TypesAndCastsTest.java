package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Tipos de coluna e conversões <tipo>")
class TypesAndCastsTest {

    private final Datastore ds = Datastore.memory();
    private final Session session = Session.create();

    @BeforeEach
    void open() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
    }

    private AxonValue run(String sql) {
        return ds.execute(sql, session, null);
    }

    private AxonValue first(String sql) {
        AxonValue out = run(sql);
        return out.isArray() ? out.asArray().get(0) : out;
    }

    private String refused(String sql) {
        return assertThrows(RuntimeException.class, () -> run(sql)).getMessage();
    }

    @Test
    void colunaDecimalRecusaTextoQueNaoENumero() {
        run("CREATE TABLE p (preco decimal)");

        assertTrue(refused("CREATE p:1 SET preco = 'caro'").contains("preco"));
        assertTrue(refused("CREATE p:2 SET preco = true").contains("preco"));
        assertEquals(0, run("SELECT * FROM p").asArray().size());
    }

    @Test
    void colunaDecimalConverteTextoValidoEMantemNumero() {
        run("CREATE TABLE p (preco decimal)");
        run("CREATE p:1 SET preco = '12.50'");
        run("CREATE p:2 SET preco = 7");

        AxonValue converted = first("SELECT * FROM p:1").asObject().get("preco");
        AxonValue kept = first("SELECT * FROM p:2").asObject().get("preco");

        assertEquals(new BigDecimal("12.50"), converted.raw());
        assertEquals(7L, kept.raw());
    }

    @Test
    void colunaUuidValidaOTextoSemMudarAForma() {
        run("CREATE TABLE p (chave uuid)");
        run("CREATE p:1 SET chave = '550e8400-e29b-41d4-a716-446655440000'");

        assertTrue(refused("CREATE p:2 SET chave = 'abc'").contains("chave"));
        assertTrue(refused("CREATE p:3 SET chave = '1-2-3-4-5'").contains("chave"));
        assertEquals("550e8400-e29b-41d4-a716-446655440000",
            first("SELECT * FROM p:1").asObject().get("chave").asString());
    }

    @Test
    void tipoInexistenteERecusadoNaDefinicaoENadaMuda() {
        assertTrue(refused("CREATE TABLE p (a string, b banana)").contains("banana"));
        assertTrue(refused("DEFINE FIELD b ON TABLE q TYPE banana").contains("banana"));
        assertTrue(refused("DEFINE FIELD b ON TABLE q TYPE array<string>").contains("array<string>"));
        assertTrue(refused("DEFINE FIELD b ON TABLE q TYPE vector<abc>").contains("vector<abc>"));
        run("CREATE TABLE r (a string)");
        assertTrue(refused("ALTER TABLE r ADD COLUMN b banana").contains("banana"));
        assertTrue(refused("ALTER TABLE r MODIFY COLUMN a banana").contains("banana"));

        AxonValue tables = run("INFO FOR DATABASE").asObject().get("tables");
        assertEquals("[\"r\"]", tables.toString());
    }

    @Test
    void tiposSuportadosContinuamAceitos() {
        run("CREATE TABLE p (a any, b VARCHAR(10), c BIGINT, d NUMERIC, e DOUBLE, f BOOLEAN, g TIMESTAMP, "
            + "h uuid, i duration, j bytes, k array, l set, m object, n record, o geometry, p number, q VECTOR(3))");
        run("DEFINE FIELD r ON TABLE p TYPE record<cliente>");
        run("DEFINE FIELD s ON TABLE p TYPE geometry<point>");
        run("DEFINE FIELD t ON TABLE p TYPE vector<3>");
        run("DEFINE FIELD u ON TABLE p TYPE STRING");
    }

    @Test
    void conversaoSobreCampoUsaOValor() {
        run("CREATE t:1 SET n = '42', q = 3");

        AxonValue row = first("SELECT <int> n AS i, <string> q AS s, <string> id AS texto FROM t:1");

        assertEquals(42L, row.asObject().get("i").asLong());
        assertEquals("3", row.asObject().get("s").asString());
        assertEquals("t:1", row.asObject().get("texto").asString());
    }

    @Test
    void conversaoSobreCampoValeNoWhere() {
        run("CREATE t:1 SET n = '42'");
        run("CREATE t:2 SET n = '7'");

        assertEquals(1, run("SELECT * FROM t WHERE <int> n > 10").asArray().size());
    }

    @Test
    void conversaoDeTextoValido() {
        assertTrue(run("RETURN <datetime> '2026-03-10T00:00:00Z'").isDatetime());
        assertEquals(12.0, run("RETURN <number> '12'").asDouble());
        assertEquals(3.5, run("RETURN <float> '3.5'").asDouble());
        assertTrue(run("RETURN <float> null").isNull());
    }

    @Test
    void conversaoDeTextoInvalidoTemMensagemClara() {
        assertTrue(refused("RETURN <float> 'abc'").contains("float"));
        assertTrue(refused("RETURN <float> 'abc'").contains("abc"));
        assertTrue(refused("RETURN <number> 'abc'").contains("abc"));
        assertTrue(refused("RETURN <datetime> 'abc'").contains("abc"));
    }
}
