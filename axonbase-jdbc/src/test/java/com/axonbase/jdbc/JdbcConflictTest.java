package com.axonbase.jdbc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTransactionRollbackException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Um conflito precisa ser reconhecível como "repita a transação" e não pode deixar a conexão inutilizável. */
class JdbcConflictTest {

    private static final String BAIXA = "UPDATE estoque:a SET quantidade = quantidade - 1";

    private JdbcTestServer server;
    private Connection first;
    private Connection second;

    @BeforeEach
    void setUp() throws Exception {
        server = new JdbcTestServer();
        first = server.connect();
        second = server.connect();
        execute(first, "CREATE estoque:a SET quantidade = 10");
        first.setAutoCommit(false);
        second.setAutoCommit(false);
    }

    @AfterEach
    void tearDown() throws Exception {
        first.close();
        second.close();
        server.close();
    }

    @Test
    void conflitoNoCommitPedeRepeticaoELiberaAConexao() throws Exception {
        execute(first, BAIXA);
        execute(second, BAIXA);
        first.commit();

        SQLTransactionRollbackException conflict =
            assertThrows(SQLTransactionRollbackException.class, () -> second.commit());

        assertEquals("40001", conflict.getSQLState());
        second.setAutoCommit(true);
        assertEquals(9, quantity(second));
    }

    @Test
    void depoisDoConflitoATransacaoSeguinteConfirma() throws Exception {
        execute(first, BAIXA);
        execute(second, BAIXA);
        first.commit();
        assertThrows(SQLTransactionRollbackException.class, () -> second.commit());

        execute(second, BAIXA);
        second.commit();

        assertEquals(8, quantity(second));
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static long quantity(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT * FROM estoque:a")) {
            rows.next();
            return rows.getLong("quantidade");
        }
    }
}
