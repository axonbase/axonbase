package com.axonbase.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BlockControlTest extends Defect105 {

    @Test
    void returnDentroDeBlocoInterrompe() {
        assertEquals("\"fim\"", json("IF true THEN { RETURN 'fim'; CREATE log:3 SET m = 'depois' } END"));
        assertEquals("1", json("IF true THEN { IF true THEN { RETURN 1 } END; CREATE log:4 SET m = 'x' } END"));
        assertEquals("[]", json("SELECT * FROM log"));
        // o bloco usado como valor termina só ele
        run("IF true THEN { LET $x = { RETURN 2 }; CREATE log:5 SET m = $x } END");
        assertEquals("[2]", json("SELECT VALUE m FROM log"));
        // o RETURN solto num script não encerra o script
        assertEquals("2", json("RETURN 1; RETURN 2"));
    }

    @Test
    void returnDentroDeEventoNaoEncerraOBlocoDeFora() {
        run("DEFINE EVENT e ON TABLE a WHEN true THEN (IF true THEN { RETURN 1; CREATE nunca SET v = 1 } END)");
        run("IF true THEN { CREATE a:1; CREATE b:1 } END");
        assertEquals("1", json("RETURN array::len((SELECT * FROM b))"));
        assertEquals("[]", json("SELECT * FROM nunca"));
    }

    @Test
    void errorAbreBloco() {
        refused("IF true THEN ERROR 'sem estoque' END", "sem estoque");
        refused("IF true THEN { ERROR 'sem estoque' } END", "sem estoque");
        refused("LET $m = 'por variavel'; IF true THEN { ERROR $m } END", "por variavel");
        assertEquals("null", json("IF false THEN ERROR 'x' END"));
        // error continua valendo como chave e como campo
        assertEquals("{\"error\":1}", json("RETURN { error: 1 }"));
        run("DEFINE EVENT g ON TABLE c WHEN true THEN (IF false THEN ERROR 'x' END)");
        run("CREATE c:1");
    }

    @Test
    void savepointContinuaDepoisDoRollbackTo() {
        run("BEGIN; SAVEPOINT s1; CREATE t:1; ROLLBACK TO s1; CREATE t:2; ROLLBACK TO s1; CREATE t:3; COMMIT");
        assertEquals("[\"t:3\"]", json("SELECT VALUE id FROM t"));
        refused("BEGIN; SAVEPOINT a; SAVEPOINT b; ROLLBACK TO a; ROLLBACK TO b", "b");
        run("CANCEL");
    }
}
