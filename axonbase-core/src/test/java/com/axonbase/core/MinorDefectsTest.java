package com.axonbase.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinorDefectsTest extends Defect105 {

    @Test
    void explainAnalyzeContaAParadaDoLimit() {
        for (int i = 0; i < 50; i++) {
            run("CREATE t:" + i + " SET n = " + i);
        }
        assertTrue(json("EXPLAIN ANALYZE SELECT * FROM t LIMIT 3").contains("\"examinedRows\":3"));
        assertTrue(json("EXPLAIN ANALYZE SELECT * FROM t").contains("\"examinedRows\":50"));
    }

    @Test
    void timeoutNaoViraApelido() {
        run("CREATE t:1 SET n = 1");
        refused("SELECT * FROM t TIMEOUT", "TIMEOUT");
        refused("SELECT * FROM t timeout;", "TIMEOUT");
        assertEquals("[1]", json("SELECT VALUE timeout.n FROM t timeout WHERE timeout.n = 1"));
    }

    @Test
    void fetchDeColunaQueNaoEstaNaConsulta() {
        run("CREATE c:1 SET nome = 'x'; CREATE p:1 SET dono = c:1, v = 1");
        run("SELECT * FROM p FETCH dono");
        run("SELECT dono FROM p FETCH dono");
        run("SELECT dono AS d FROM p FETCH d");
        run("SELECT * FROM p FETCH opcional");
        refused("SELECT v FROM p FETCH naoexiste", "naoexiste");
        run("CREATE TABLE s (a int)");
        refused("SELECT * FROM s FETCH naoexiste", "naoexiste");
    }

    @Test
    void graphPathRecusaSentidoInvalido() {
        run("CREATE a:1; CREATE a:2; RELATE a:1->r->a:2");
        refused("RETURN graph::path(a:1, a:2, 'r', 5, 'lado')", "lado");
        assertEquals("2", json("RETURN array::len(graph::path(a:1, a:2, 'r', 5, 'both'))"));
    }
}
