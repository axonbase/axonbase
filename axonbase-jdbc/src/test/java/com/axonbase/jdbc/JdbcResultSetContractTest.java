package com.axonbase.jdbc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ferramentas como DataGrip e DBeaver consultam o cursor antes de ler valores (tipo, concorrência,
 * tamanho do lote, statement de origem). Um ResultSet que recusa essas perguntas derruba a consulta
 * mesmo com a conexão aberta.
 */
class JdbcResultSetContractTest {

    private JdbcTestServer server;
    private Connection conn;
    private Statement st;
    private ResultSet rs;

    @BeforeEach
    void setUp() throws Exception {
        server = new JdbcTestServer();
        conn = server.connect();
        st = conn.createStatement();
        st.execute("CREATE cliente:1 SET nome = 'Ana', idade = 30, preco = 12.5, ativo = true, "
            + "criado = d\"2026-12-08T10:30:00Z\", texto_data = '2026-12-08T10:30:00Z'");
        rs = st.executeQuery("SELECT nome, idade, preco, ativo, criado, texto_data FROM cliente");
        assertTrue(rs.next());
    }

    @AfterEach
    void tearDown() throws Exception {
        conn.close();
        server.close();
    }

    @Test
    void cursorInformaTipoConcorrenciaESentido() throws Exception {
        assertEquals(ResultSet.TYPE_SCROLL_INSENSITIVE, rs.getType());
        assertEquals(ResultSet.CONCUR_READ_ONLY, rs.getConcurrency());
        assertEquals(ResultSet.FETCH_FORWARD, rs.getFetchDirection());
        assertEquals(ResultSet.CLOSE_CURSORS_AT_COMMIT, rs.getHoldability());
    }

    @Test
    void tamanhoDoLoteEAvisos() throws Exception {
        assertEquals(0, rs.getFetchSize());
        rs.setFetchSize(100);
        rs.setFetchDirection(ResultSet.FETCH_FORWARD);
        assertNull(rs.getWarnings());
        rs.clearWarnings();
    }

    @Test
    void getStatementDevolveOStatementDeOrigem() throws Exception {
        assertSame(st, rs.getStatement());
    }

    @Test
    void getStatementDeUmPreparedDevolveOPrepared() throws Exception {
        try (PreparedStatement ps = conn.prepareStatement("SELECT nome FROM cliente WHERE nome = ?")) {
            ps.setString(1, "Ana");
            try (ResultSet r = ps.executeQuery()) {
                assertSame(ps, r.getStatement());
            }
        }
    }

    @Test
    void unwrapDoResultSet() throws Exception {
        assertTrue(rs.isWrapperFor(ResultSet.class));
        assertFalse(rs.isWrapperFor(String.class));
        assertNotNull(rs.unwrap(ResultSet.class));
        assertThrows(SQLException.class, () -> rs.unwrap(String.class));
    }

    @Test
    void unwrapRecusadoSemClassCastNosDemaisObjetos() throws Exception {
        assertThrows(SQLException.class, () -> rs.getMetaData().unwrap(String.class));
        assertThrows(SQLException.class, () -> st.unwrap(String.class));
        assertThrows(SQLException.class, () -> conn.getMetaData().unwrap(String.class));
        assertTrue(st.isWrapperFor(Statement.class));
        assertSame(st, st.unwrap(Statement.class));
    }

    @Test
    void numerosEmTodosOsTamanhos() throws Exception {
        assertEquals(30, rs.getShort("idade"));
        assertEquals(30, rs.getByte("idade"));
        assertEquals(12.5f, rs.getFloat("preco"));
        assertEquals(0, new BigDecimal("12.5").compareTo(rs.getBigDecimal("preco")));
        assertEquals(0, new BigDecimal("30").compareTo(rs.getBigDecimal(2)));
        assertEquals(new BigDecimal("12.50"), rs.getBigDecimal("preco", 2));
    }

    @Test
    void numeroAusenteViraZeroENulo() throws Exception {
        assertEquals(0f, rs.getFloat("ausente"));
        assertTrue(rs.wasNull());
        assertNull(rs.getBigDecimal("ausente"));
        assertTrue(rs.wasNull());
    }

    @Test
    void textoQueNaoEhNumeroEhErroEmBigDecimal() {
        assertThrows(SQLException.class, () -> rs.getBigDecimal("nome"));
    }

    @Test
    void datasAPartirDeDatetimeEDeTextoIso() throws Exception {
        Timestamp esperado = Timestamp.from(java.time.Instant.parse("2026-12-08T10:30:00Z"));
        assertEquals(esperado, rs.getTimestamp("criado"));
        assertEquals(esperado, rs.getTimestamp(5));
        assertEquals(esperado, rs.getTimestamp("texto_data"));
        assertEquals(esperado.getTime(), rs.getDate("criado").getTime());
        assertEquals(esperado.getTime(), rs.getTime("criado").getTime());
        assertEquals(esperado, rs.getTimestamp("criado", java.util.Calendar.getInstance()));
        assertNull(rs.getTimestamp("ausente"));
        assertTrue(rs.wasNull());
    }

    @Test
    void dataEmTextoInvalidoEhErro() {
        assertThrows(SQLException.class, () -> rs.getTimestamp("nome"));
    }

    @Test
    void getObjectComClasse() throws Exception {
        assertEquals("Ana", rs.getObject("nome", String.class));
        assertEquals(30L, rs.getObject("idade", Long.class));
        assertEquals(30, rs.getObject("idade", Integer.class));
        assertEquals(12.5, rs.getObject("preco", Double.class));
        assertEquals(Boolean.TRUE, rs.getObject("ativo", Boolean.class));
        assertEquals(0, new BigDecimal("12.5").compareTo(rs.getObject("preco", BigDecimal.class)));
        assertEquals(Timestamp.from(java.time.Instant.parse("2026-12-08T10:30:00Z")),
            rs.getObject("criado", Timestamp.class));
        assertEquals("Ana", rs.getObject(1, Object.class));
        assertNull(rs.getObject("ausente", String.class));
        assertThrows(SQLException.class, () -> rs.getObject("nome", java.net.URI.class));
    }

    @Test
    void getNStringEBytes() throws Exception {
        assertEquals("Ana", rs.getNString("nome"));
        assertEquals("Ana", rs.getNString(1));
        assertEquals("Ana", new String(rs.getBytes("nome"), java.nio.charset.StandardCharsets.UTF_8));
        assertNull(rs.getBytes("ausente"));
    }

    @Test
    void metodosDeAtualizacaoSaoRecusadosComExcecaoDeRecursoNaoSuportado() {
        assertThrows(SQLFeatureNotSupportedException.class, () -> rs.updateString("nome", "x"));
        assertThrows(SQLFeatureNotSupportedException.class, () -> rs.deleteRow());
    }

    @Test
    void metodosLargeDoStatementFuncionam() throws Exception {
        try (Statement s = conn.createStatement()) {
            assertEquals(1L, s.executeLargeUpdate("UPDATE cliente:1 SET idade = 31"));
            s.setLargeMaxRows(5);
            assertEquals(5L, s.getLargeMaxRows());
            s.addBatch("UPDATE cliente:1 SET idade = 32");
            assertEquals(1, s.executeLargeBatch().length);
        }
    }

    /**
     * Varredura: nenhuma pergunta de leitura de um ResultSet pode cair no "not supported by this driver" do
     * proxy. O que o driver recusa de propósito (atualização, fluxos, LOB, matrizes, cursor nomeado)
     * continua recusado, mas por uma lista explícita.
     */
    @Test
    void naoHaMetodoDeLeituraSemImplementacao() throws Exception {
        Set<String> recusadosDePropósito = Set.of("getRef", "getArray", "getBlob", "getClob", "getNClob", "getSQLXML",
            "getRowId", "getAsciiStream", "getUnicodeStream", "getBinaryStream", "getCharacterStream",
            "getNCharacterStream", "getCursorName", "getURL", "refreshRow", "insertRow", "deleteRow",
            "cancelRowUpdates", "moveToInsertRow", "moveToCurrentRow", "rowUpdated", "rowInserted", "rowDeleted");
        List<String> faltando = new ArrayList<>();
        for (Method m : ResultSet.class.getMethods()) {
            String nome = m.getName();
            if (Modifier.isStatic(m.getModifiers()) || nome.startsWith("update") || recusadosDePropósito.contains(nome)
                || Set.of("close", "next", "last", "afterLast", "absolute", "relative", "previous", "first",
                    "beforeFirst", "getObject", "findColumn").contains(nome)) {
                continue;
            }
            Object[] args = Arrays.stream(m.getParameterTypes()).map(JdbcResultSetContractTest::argPadrao).toArray();
            try {
                m.invoke(rs, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                if (e.getCause() instanceof SQLFeatureNotSupportedException f
                    && f.getMessage().contains("not supported by this driver")) {
                    faltando.add(nome + Arrays.toString(m.getParameterTypes()));
                }
            }
        }
        assertTrue(faltando.isEmpty(), "ResultSet sem implementação: " + faltando);
    }

    private static Object argPadrao(Class<?> t) {
        if (t == int.class) return 1;
        if (t == long.class) return 1L;
        if (t == boolean.class) return false;
        if (t == String.class) return "nome";
        if (t == Class.class) return String.class;
        if (t == java.util.Calendar.class) return java.util.Calendar.getInstance();
        return null;
    }
}
