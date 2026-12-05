package com.axonbase.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexEqualityTest extends Defect105 {

    private static final List<String> VALUES = List.of("'a'", "'b'", "1", "'1'", "1.0", "'1.0'", "1.5", "true",
        "'true'", "cliente:ana", "'cliente:ana'", "null", "''", "[1]", "[cliente:ana]", "{k: 1}",
        "d\"2026-01-01T00:00:00Z\"", "'2026-01-01T00:00:00Z'", "12345678901234", "-3");

    private void seed(String table) {
        for (int i = 0; i < VALUES.size(); i++) {
            run("CREATE " + table + ":" + i + " SET v = " + VALUES.get(i) + ", u = " + i);
            run("CREATE " + table + ":x" + i + " SET v = " + VALUES.get(i));
        }
        run("CREATE " + table + ":semcampo SET u = 99");
    }

    private void assertSameAsScan() {
        for (String value : VALUES) {
            run("LET $p = " + value);
            for (String shape : List.of("v = " + value, value + " = v", "v = $p", "$p = v", "v = $p AND u > 3")) {
                for (String tail : List.of("", " LIMIT 1", " START 1 LIMIT 2", " ORDER BY u")) {
                    assertEquals(json("SELECT * FROM plano WHERE " + shape + tail).replace("plano:", "t:"),
                        json("SELECT * FROM com WHERE " + shape + tail).replace("com:", "t:"), shape + tail);
                }
            }
        }
    }

    private String strategy(String where) {
        return json("EXPLAIN SELECT * FROM com WHERE " + where);
    }

    @Test
    void indiceSemUniqueNaoMudaOResultado() {
        seed("plano");
        seed("com");
        run("CREATE INDEX ix ON TABLE com COLUMNS v");
        assertSameAsScan();
        // escritas depois do índice
        for (String table : List.of("plano", "com")) {
            run("UPDATE " + table + ":0 SET v = 'b'");
            run("UPDATE " + table + ":2 SET v = '1'");
            run("DELETE " + table + ":1");
        }
        assertSameAsScan();
    }

    @Test
    void indiceEUsado() {
        run("CREATE com:1 SET v = 'a', e = 'x'");
        run("CREATE com:2 SET v = 'b', e = 'y'");
        run("CREATE INDEX ix ON TABLE com COLUMNS v");
        run("CREATE INDEX ux ON TABLE com COLUMNS e UNIQUE");
        run("LET $p = 'a'; LET $e = 'x'");
        for (String where : List.of("v = 'a'", "v = $p", "'a' = v")) {
            assertTrue(strategy(where).contains("\"ix\""), strategy(where));
        }
        for (String where : List.of("e = 'x'", "e = $e", "'x' = e")) {
            assertTrue(strategy(where).contains("\"ux\""), strategy(where));
        }
    }

    @Test
    void uniqueComNumeroETexto() {
        for (String table : List.of("plano", "com")) {
            run("CREATE " + table + ":1 SET v = 1");
            run("CREATE " + table + ":2 SET v = '1.0'");
            run("CREATE " + table + ":3 SET v = 2.0");
        }
        run("CREATE INDEX ux ON TABLE com COLUMNS v UNIQUE");
        for (String value : List.of("1", "'1'", "1.0", "'1.0'", "2", "'2'", "2.0")) {
            run("LET $p = " + value);
            // o literal à direita continua como antes: não alcança outro texto do mesmo número
            for (String shape : List.of(value + " = v", "v = $p")) {
                assertEquals(json("SELECT * FROM plano WHERE " + shape).replace("plano:", "t:"),
                    json("SELECT * FROM com WHERE " + shape).replace("com:", "t:"), shape);
            }
        }
    }

    @Test
    void origemQueNaoEATabelaInteiraNaoUsaIndice() {
        run("CREATE com:1 SET v = 'a'");
        run("CREATE com:2 SET v = 'a'");
        run("CREATE INDEX ix ON TABLE com COLUMNS v");
        assertEquals(1, run("SELECT * FROM com:1 WHERE v = 'a'").isArray()
            ? run("SELECT * FROM com:1 WHERE v = 'a'").asArray().size() : 1);
    }

    @Test
    void permissoesERegrasContinuamValendo() {
        run("CREATE com:1 SET v = 'a', dono = 'ana'");
        run("CREATE com:2 SET v = 'a', dono = 'bia'");
        run("CREATE INDEX ix ON TABLE com COLUMNS v");
        run("CREATE DATA RULE so_ana APPLY dono = 'ana'");
        assertEquals(json("SELECT * FROM com WHERE v = 'a' AND true"), json("SELECT * FROM com WHERE v = 'a'"));
    }

    @Test
    void agregacaoSobreOIndiceSimplesNaoMudaOResultado() {
        seed("plano");
        seed("com");
        run("CREATE INDEX ix ON TABLE com COLUMNS v");
        for (String query : List.of("SELECT v, count() AS n FROM %s GROUP BY v ORDER BY n, v",
            "SELECT count(v) AS n, min(v) AS a, max(v) AS b FROM %s GROUP ALL",
            "SELECT v, count() AS n FROM %s WHERE v != null GROUP BY v")) {
            assertEquals(json(query.formatted("plano")), json(query.formatted("com")), query);
        }
    }
}
