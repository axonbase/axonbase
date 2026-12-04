package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Definição de tabelas e restrições (1.0.4)")
class SchemaRulesTest {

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

    private String refused(String sql) {
        return assertThrows(RuntimeException.class, () -> run(sql)).getMessage();
    }

    private String tables() {
        return run("INFO FOR DATABASE").asObject().get("tables").toString();
    }

    @Test
    void checkDeColunaComFuncaoRecusaValorInvalido() {
        run("CREATE TABLE a (codigo string CHECK (string::len(codigo) >= 5))");

        refused("CREATE a:1 SET codigo = 'ab'");
        run("CREATE a:2 SET codigo = 'abcdef'");
        run("ALTER TABLE a ADD COLUMN sigla string CHECK (string::len(sigla) = 2)");
        refused("UPDATE a:2 SET sigla = 'abc'");
        assertTrue(refused("CREATE TABLE b (i int, f int CHECK (f > i))").contains("'i'"));
    }

    @Test
    void addConstraintEForeignKeySaoRecusados() {
        run("CREATE TABLE a (q int)");

        assertTrue(refused("ALTER TABLE a ADD CONSTRAINT ck CHECK (q > 0)").contains("ADD CONSTRAINT"));
        assertTrue(refused("CREATE TABLE b (x string, FOREIGN KEY (x) REFERENCES a(id))").contains("FOREIGN KEY"));
        assertTrue(refused("CREATE TABLE b (x string, CONSTRAINT f FOREIGN KEY (x) REFERENCES a(id))").length() > 0);
        assertEquals("[\"a\"]", tables());
        assertEquals(1, run("DESCRIBE a").asArray().size());
    }

    @Test
    void modifyNullRetiraONotNull() {
        run("CREATE TABLE a (n int NOT NULL)");
        run("ALTER TABLE a MODIFY COLUMN n int NULL");
        run("CREATE a:1 SET x = 1");

        assertTrue(refused("ALTER TABLE a MODIFY COLUMN n int NOT NULL").contains("a:1"));
        run("CREATE TABLE k (c string PRIMARY KEY)");
        refused("ALTER TABLE k MODIFY COLUMN c string NULL");
    }

    @Test
    void defineFieldNaoRetiraONotNull() {
        run("CREATE TABLE a (n int NOT NULL)");

        assertTrue(refused("DEFINE FIELD n ON TABLE a TYPE int").contains("NOT NULL"));
        refused("CREATE a:1 SET x = 1");
    }

    @Test
    void modifyDeTipoConfereOsDados() {
        run("CREATE TABLE a (v string)");
        run("CREATE a:1 SET v = 'doze'");

        assertTrue(refused("ALTER TABLE a MODIFY COLUMN v int").contains("a:1"));
        run("ALTER TABLE a MODIFY COLUMN v any");
        run("UPDATE a:1 SET v = 12");
        run("ALTER TABLE a MODIFY COLUMN v int");
    }

    @Test
    void dropColumnApagaOsValores() {
        run("CREATE TABLE a (v string, w string)");
        run("CREATE a:1 SET v = 'x', w = 'y'");
        run("ALTER TABLE a DROP COLUMN v");

        assertTrue(!run("SELECT * FROM a:1").asObject().containsKey("v"));
        run("CREATE INDEX i ON TABLE a COLUMNS w UNIQUE");
        assertTrue(refused("ALTER TABLE a DROP COLUMN w").contains("'i'"));
    }

    @Test
    void leituraNaoCriaTabelaEAlterNaoCria() {
        run("CREATE TABLE a (v string)");
        run("DROP TABLE a");

        assertEquals(0, run("SELECT * FROM a").asArray().size());
        run("SELECT count() FROM b");
        run("SELECT * FROM c LIMIT 1");
        run("SELECT * FROM d ORDER BY x LIMIT 1");
        refused("ALTER TABLE naoexiste ADD COLUMN z int");
        assertEquals("[]", tables());
    }
}
