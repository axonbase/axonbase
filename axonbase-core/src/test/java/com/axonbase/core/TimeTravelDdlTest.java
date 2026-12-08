package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.RocksDbBackend;
import com.axonbase.parser.AxonQl;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Time Travel: ALTER DATABASE SET TIME TRAVEL")
class TimeTravelDdlTest {

    @TempDir
    Path dir;

    private static Session session() {
        Session s = Session.create();
        s.namespace("test");
        s.database("dev");
        return s;
    }

    /** O campo time_travel de INFO FOR DATABASE: só existe com o recurso ligado, e some com ele desligado. */
    private static AxonValue timeTravel(Datastore ds) {
        AxonValue field = ds.execute("INFO FOR DATABASE", session(), null).asObject().get("time_travel");
        return field != null ? field : AxonValue.object(java.util.Map.of("enabled", AxonValue.bool(false)));
    }

    @Test
    @DisplayName("nasce desligado e a instrução liga com a retenção pedida")
    void ligaEDesliga() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("test", "dev");
        assertFalse(timeTravel(ds).asObject().get("enabled").asBool());

        ds.execute("ALTER DATABASE SET TIME TRAVEL true RETENTION 12h", session(), null);
        var on = timeTravel(ds).asObject();
        assertTrue(on.get("enabled").asBool());
        assertEquals(12L * 3600 * 1000, on.get("retention_ms").asLong());

        ds.execute("ALTER DATABASE SET TIME TRAVEL false", session(), null);
        assertFalse(timeTravel(ds).asObject().get("enabled").asBool());
    }

    @Test
    @DisplayName("sem RETENTION vale a padrão de 7 dias")
    void retencaoPadrao() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("test", "dev");
        ds.execute("ALTER DATABASE SET TIME TRAVEL true", session(), null);
        assertEquals(7L * 24 * 3600 * 1000, timeTravel(ds).asObject().get("retention_ms").asLong());
    }

    @Test
    @DisplayName("ligar de novo só muda a retenção e mantém o instante inicial")
    void religarMantemInicio() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("test", "dev");
        ds.execute("ALTER DATABASE SET TIME TRAVEL true RETENTION 1d", session(), null);
        String since = timeTravel(ds).asObject().get("since").asString();
        ds.execute("ALTER DATABASE SET TIME TRAVEL true RETENTION 2d", session(), null);
        var on = timeTravel(ds).asObject();
        assertEquals(since, on.get("since").asString());
        assertEquals(2L * 24 * 3600 * 1000, on.get("retention_ms").asLong());
    }

    @Test
    @DisplayName("retenção inválida e valor que não é booleano são recusados")
    void recusaEntradaInvalida() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("test", "dev");
        assertThrows(RuntimeException.class, () -> ds.execute("ALTER DATABASE SET TIME TRAVEL true RETENTION 0d", session(), null));
        assertThrows(RuntimeException.class, () -> ds.execute("ALTER DATABASE SET TIME TRAVEL talvez", session(), null));
    }

    @Test
    @DisplayName("a instrução faz o caminho de ida e volta no parser")
    void idaEVolta() {
        String sql = "ALTER DATABASE SET TIME TRAVEL true RETENTION \"604800000ms\" SINCE 1765200000000 3";
        assertEquals(sql, AxonQl.render(AxonQl.parse(sql)));
        assertEquals("ALTER DATABASE SET TIME TRAVEL false", AxonQl.render(AxonQl.parse("ALTER DATABASE SET TIME TRAVEL false")));
    }

    @Test
    @DisplayName("o estado sobrevive a um reinício com o mesmo instante inicial")
    void sobreviveAoReinicio() {
        String since;
        RocksDbBackend first = new RocksDbBackend(dir.resolve("rocks").toString());
        try {
            Datastore ds = new Datastore(first);
            ds.createDatabase("test", "dev");
            ds.execute("ALTER DATABASE SET TIME TRAVEL true RETENTION 3d", session(), null);
            since = timeTravel(ds).asObject().get("since").asString();
        } finally {
            first.close();
        }
        RocksDbBackend second = new RocksDbBackend(dir.resolve("rocks").toString());
        try {
            Datastore ds = new Datastore(second);
            var on = timeTravel(ds).asObject();
            assertTrue(on.get("enabled").asBool(), "voltou ligado");
            assertEquals(since, on.get("since").asString());
            assertEquals(3L * 24 * 3600 * 1000, on.get("retention_ms").asLong());
            ds.execute("ALTER DATABASE SET TIME TRAVEL false", session(), null);
        } finally {
            second.close();
        }
        RocksDbBackend third = new RocksDbBackend(dir.resolve("rocks").toString());
        try {
            assertFalse(timeTravel(new Datastore(third)).asObject().get("enabled").asBool(), "voltou desligado");
        } finally {
            third.close();
        }
    }
}
