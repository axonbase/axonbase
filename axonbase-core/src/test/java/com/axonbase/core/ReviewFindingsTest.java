package com.axonbase.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Achados da revisão antes da publicação da 1.0.5. */
class ReviewFindingsTest extends Defect105 {

    /** Toda forma de igualdade na tabela indexada devolve o mesmo que na tabela sem índice. */
    private void assertNumbersAsScan(String index) {
        List<String> differences = new ArrayList<>();
        for (String type : List.of("float", "number", "decimal", "int")) {
            String plain = "p_" + type;
            String indexed = "i_" + type;
            for (String table : List.of(plain, indexed)) {
                run("CREATE TABLE " + table + " (preco " + type + ")");
            }
            run("CREATE INDEX x ON TABLE " + indexed + " COLUMNS preco" + index);
            for (String table : List.of(plain, indexed)) {
                run("CREATE " + table + ":1 SET preco = 10");
                run("CREATE " + table + ":2 SET preco = " + (type.equals("int") ? "11" : "10.5"));
            }
            for (String value : List.of("10", "10.0", "10.00", "'10'", "'10.0'", "10.5", "'10.50'", "11")) {
                run("LET $p = " + value);
                for (String shape : List.of("preco = $p", "$p = preco", value + " = preco", "preco = " + value)) {
                    String expected = json("SELECT * FROM " + plain + " WHERE " + shape).replace(plain + ":", "t:");
                    String actual = json("SELECT * FROM " + indexed + " WHERE " + shape).replace(indexed + ":", "t:");
                    if (!expected.equals(actual)) {
                        differences.add(type + " " + shape + " [" + value + "] " + expected + " != " + actual);
                    }
                }
            }
        }
        assertTrue(differences.isEmpty(), String.join("\n", differences));
    }

    @Test
    void uniqueNumericoDevolveOMesmoQueAVarredura() {
        assertNumbersAsScan(" UNIQUE");
    }

    @Test
    void indiceSimplesNumericoDevolveOMesmoQueAVarredura() {
        assertNumbersAsScan("");
    }

    @Test
    void escritaPeloUniqueNumericoAlcancaALinha() {
        run("CREATE TABLE prod (preco float)");
        run("CREATE INDEX u ON TABLE prod COLUMNS preco UNIQUE");
        run("CREATE prod:1 SET preco = 10, n = 0; LET $p = 10");
        run("UPDATE prod SET n = 1 WHERE preco = $p");
        assertEquals("[{\"n\":1}]", json("SELECT n FROM prod"));
        run("DELETE prod WHERE preco = $p");
        assertEquals("[]", json("SELECT * FROM prod"));
    }

    @Test
    void joinComOrigemQueNaoETabela() {
        run("CREATE cliente:1 SET cod = 'a', nome = 'Ana'");
        run("LET $v = [{cod: 'a', total: 5}]");
        String expected = "[{\"cliente.nome\":\"Ana\",\"v.total\":5}]";
        for (String source : List.of("$v v", "[{cod: 'a', total: 5}] v", "(SELECT cod, total FROM $v) v")) {
            assertEquals(expected,
                json("SELECT cliente.nome, v.total FROM cliente JOIN " + source + " ON cliente.cod = v.cod"), source);
        }
        assertEquals(expected, json("SELECT cliente.nome, v.total FROM cliente JOIN $v ON cliente.cod = v.cod"));
        assertEquals(expected, json("SELECT cliente.nome, v.total FROM cliente JOIN $v ON cliente.cod = $v.cod"));
        assertEquals(expected, json("SELECT cliente.nome, v.total FROM cliente JOIN $v ON cliente.cod = cod"));
        assertEquals(expected, json("SELECT cliente.nome, v.total FROM $v v JOIN cliente ON cliente.cod = v.cod"));
        assertEquals(expected, json("SELECT cliente.nome, v.total FROM $v JOIN cliente ON cliente.cod = v.cod"));
        assertEquals(expected, json("SELECT c.nome AS `cliente.nome`, x.total AS `v.total` FROM cliente c "
            + "JOIN $v x ON c.cod = x.cod WHERE x.total = 5"));
    }

    @Test
    void repetirCreateIndexSimplesNaoReconstroi() {
        run("CREATE t:1 SET a = 1");
        run("CREATE INDEX i ON TABLE t COLUMNS a");
        long epoch = ds.findDatabase("test", "dev").indexEpoch();
        run("CREATE INDEX i ON TABLE t COLUMNS a");
        assertEquals(epoch, ds.findDatabase("test", "dev").indexEpoch());
        // pedir COLUMNAR sobre o índice simples ainda muda o que ele atende
        run("CREATE INDEX i ON TABLE t COLUMNS a COLUMNAR");
        assertTrue(ds.findDatabase("test", "dev").indexEpoch() > epoch);
    }

    @Test
    void juncaoOrdenaEFiltraPeloNomeDoAgregado() {
        run("CREATE c:1 SET k = 'a'; CREATE c:2 SET k = 'b'");
        run("CREATE p:1 SET k = 'a'; CREATE p:2 SET k = 'b'; CREATE p:3 SET k = 'b'");
        assertEquals("[{\"c.k\":\"b\",\"count\":2},{\"c.k\":\"a\",\"count\":1}]",
            json("SELECT c.k, count() FROM c JOIN p ON c.k = p.k GROUP BY c.k ORDER BY count DESC"));
        assertEquals("[{\"c.k\":\"b\",\"count\":2}]",
            json("SELECT c.k, count() FROM c JOIN p ON c.k = p.k GROUP BY c.k HAVING count > 1"));
    }
}
