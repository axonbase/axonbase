package com.axonbase.core;

import com.axonbase.core.engine.HistoryMaintenance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Time Travel: coleta do histórico vencido")
class HistoryMaintenanceTest extends Defect105 {

    @Test
    @DisplayName("a rodada apaga o que passou da retenção e não apaga o que ainda vale")
    void apagaSoOVencido() {
        run("ALTER DATABASE SET TIME TRAVEL true RETENTION 1h SINCE 1 0");
        run("CREATE pessoa:ana SET nome = 'Ana'");
        run("UPDATE pessoa:ana SET nome = 'Ana Maria'");
        var store = ds.historyBackend();
        assertNotNull(store.oldestHistory());

        HistoryMaintenance agora = new HistoryMaintenance(ds, Duration.ofSeconds(60), System::currentTimeMillis);
        assertEquals(0, agora.runOnce(), "dentro da retenção nada é apagado");

        HistoryMaintenance daquiADuasHoras = new HistoryMaintenance(ds, Duration.ofSeconds(60),
            () -> System.currentTimeMillis() + 7_200_000L);
        assertTrue(daquiADuasHoras.runOnce() >= 2, "passou da retenção de 1h");
        assertNull(store.oldestHistory());
        assertEquals(0, daquiADuasHoras.runOnce());
        assertEquals("{\"nome\":\"Ana Maria\",\"id\":\"pessoa:ana\"}", json("SELECT * FROM pessoa:ana"));
    }

    @Test
    @DisplayName("o intervalo vem de AXON_TIME_TRAVEL_MAINTENANCE_SECONDS, com 60 s por padrão")
    void intervalo() {
        assertEquals(Duration.ofSeconds(60), HistoryMaintenance.intervalFromEnvironment(Map.of()));
        assertEquals(Duration.ofSeconds(5),
            HistoryMaintenance.intervalFromEnvironment(Map.of("AXON_TIME_TRAVEL_MAINTENANCE_SECONDS", "5")));
        assertEquals(Duration.ZERO,
            HistoryMaintenance.intervalFromEnvironment(Map.of("AXON_TIME_TRAVEL_MAINTENANCE_SECONDS", "0")));
    }
}
