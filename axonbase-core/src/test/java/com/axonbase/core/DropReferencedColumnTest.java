package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("DROP COLUMN recusa coluna citada em política, restrição ou evento")
class DropReferencedColumnTest {

    private final Datastore ds = Datastore.memory();
    private final Session session = Session.create();

    @BeforeEach
    void open() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
        run("CREATE TABLE doc (nome string, deletado bool)");
        run("CREATE TABLE u (ativo bool, livre string)");
    }

    private AxonValue run(String sql) {
        return ds.execute(sql, session, null);
    }

    private void recusa(String table, String column, String onde) {
        String message = assertThrows(RuntimeException.class,
            () -> run("ALTER TABLE " + table + " DROP COLUMN " + column)).getMessage();
        assertTrue(message.contains(column) && message.contains(onde), message);
    }

    @Test
    void permissionsDaPropriaTabela() {
        run("DEFINE TABLE doc PERMISSIONS FOR select WHERE deletado != true");

        recusa("doc", "deletado", "PERMISSIONS FOR select ON doc");
        run("ALTER TABLE doc DROP COLUMN nome");
    }

    @Test
    void permissionsDeOutraTabelaPorLigacao() {
        run("DEFINE TABLE doc PERMISSIONS FOR delete WHERE dono.ativo = true");

        recusa("u", "ativo", "PERMISSIONS FOR delete ON doc");
        run("ALTER TABLE u DROP COLUMN livre");
    }

    @Test
    void dataRule() {
        run("CREATE DATA RULE vivos APPLY deletado != true");

        recusa("doc", "deletado", "DATA RULE vivos");
    }

    @Test
    void checkEAssert() {
        run("CREATE TABLE c (a int, b int, d int, CHECK (a > 0))");
        run("DEFINE FIELD d ON TABLE c TYPE int ASSERT $value > b");

        recusa("c", "a", "CHECK ON c");
        recusa("c", "b", "ASSERT ON FIELD d");
        run("ALTER TABLE c DROP COLUMN d");
        run("ALTER TABLE c DROP COLUMN b");
    }

    @Test
    void evento() {
        run("DEFINE EVENT marca ON TABLE doc WHEN $after.deletado = true THEN (CREATE log SET em = 1)");

        recusa("doc", "deletado", "EVENT marca ON doc");
    }
}
