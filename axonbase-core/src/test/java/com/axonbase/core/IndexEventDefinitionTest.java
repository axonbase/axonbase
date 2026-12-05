package com.axonbase.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndexEventDefinitionTest extends Defect105 {

    @Test
    void createIndexRecusaTabelaInexistente() {
        refused("CREATE INDEX idx_x ON TABLE naoexiste COLUMNS a", "naoexiste");
        assertEquals("null", json("CREATE TABLE vazia (a int); CREATE INDEX i ON TABLE vazia COLUMNS a"));
        run("DEFINE TABLE livre SCHEMALESS; CREATE INDEX i ON TABLE livre COLUMNS qualquer");
        run("CREATE solta:1 SET a = 1; CREATE INDEX i ON TABLE solta COLUMNS outra");
    }

    @Test
    void createIndexRecusaColunaInexistenteSoEmTabelaComEsquema() {
        run("CREATE TABLE s (a int)");
        run("CREATE s:1 SET a = 1, solto = 2; CREATE INDEX k ON TABLE s COLUMNS solto");
        refused("CREATE INDEX i ON TABLE s COLUMNS b", "b");
        run("CREATE INDEX i ON TABLE s COLUMNS a; CREATE INDEX j ON TABLE s COLUMNS id");
    }

    @Test
    void createIndexRecusaNomeRepetidoNaMesmaTabela() {
        run("CREATE c:1 SET cidade = 'x', nome = 'y'; CREATE d:1 SET cidade = 'x'");
        run("CREATE INDEX i ON TABLE c COLUMNS cidade");
        run("CREATE INDEX i ON TABLE c COLUMNS cidade");
        run("CREATE INDEX i ON TABLE d COLUMNS cidade");
        refused("CREATE INDEX i ON TABLE c COLUMNS nome", "i");
        refused("CREATE INDEX i ON TABLE c COLUMNS cidade UNIQUE", "i");
        refused("DROP INDEX i", "ON TABLE");
        run("DROP INDEX i ON TABLE c; CREATE INDEX i ON TABLE c COLUMNS nome");
    }

    @Test
    void dropEventDizATabela() {
        run("CREATE EVENT aviso ON TABLE a WHEN true THEN (CREATE log SET t = 'a')");
        run("CREATE EVENT aviso ON TABLE b WHEN true THEN (CREATE log SET t = 'b')");
        refused("DROP EVENT aviso", "ON TABLE");
        run("DROP EVENT aviso ON TABLE b");
        refused("DROP EVENT aviso ON TABLE b", "aviso");
        run("CREATE b:1; CREATE a:1");
        assertEquals("[\"a\"]", json("SELECT VALUE t FROM log"));
        run("DROP EVENT aviso");
    }

    @Test
    void createEventRecusaSubstituirEmSilencio() {
        run("CREATE EVENT e ON TABLE a WHEN true THEN (CREATE log SET t = 1)");
        run("CREATE EVENT e ON TABLE a WHEN true THEN (CREATE log SET t = 1)");
        refused("CREATE EVENT e ON TABLE a WHEN true THEN (CREATE log SET t = 2)", "e");
        run("DEFINE EVENT e ON TABLE a WHEN true THEN (CREATE log SET t = 2)");
    }
}
