package com.axonbase.core.cluster;

import com.axonbase.core.hlc.HlcTimestamp;
import com.axonbase.core.storage.RocksDbBackend;
import com.axonbase.core.storage.VersionedKvBackend;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.axonbase.core.cluster.ClusterHarness.write;
import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Cluster: o histórico de versões é igual em todos os nós")
@Tag("lento")
class ClusterTimeTravelTest {

    private static final String DB = "ns\u0000db\u0000";
    private static final String KEY = DB + "pessoa\u0000ana";

    @TempDir
    Path dir;

    private static String text(Optional<byte[]> value) {
        return value.map(v -> new String(v, StandardCharsets.UTF_8)).orElse(null);
    }

    @Test
    @DisplayName("líder e seguidores respondem igual para cada instante, porque usam o carimbo do líder")
    void mesmoPassadoEmTodosOsNos() throws Exception {
        try (ClusterHarness cluster = ClusterHarness.rocks(dir, RaftOptions.defaults(), "n1", "n2", "n3").startAll()) {
            for (ClusterRuntime node : cluster.nodes()) {
                // como no servidor: sem estes ganchos o líder não carimba o lote e cada nó usa o próprio relógio
                node.hooks(new ClockHooks(((RocksDbBackend) node.backend()).clock()));
            }
            ClusterRuntime leader = cluster.awaitLeader();
            for (ClusterRuntime node : cluster.nodes()) {
                // o que o plano de controle faz em cada nó ao reaplicar ALTER DATABASE SET TIME TRAVEL
                node.backend().history(DB, true, HlcTimestamp.NONE, 3_600_000L);
            }
            List<HlcTimestamp> marks = new ArrayList<>();
            List<String> expected = new ArrayList<>();
            marks.add(((VersionedKvBackend) leader.backend()).historyWatermark());
            expected.add(null);
            for (int i = 1; i <= 12; i++) {
                write(leader, KEY, "v" + i);
                marks.add(((VersionedKvBackend) leader.backend()).historyWatermark());
                expected.add("v" + i);
            }
            cluster.awaitConverged();

            for (ClusterRuntime node : cluster.nodes()) {
                VersionedKvBackend backend = (VersionedKvBackend) node.backend();
                for (int i = 0; i < marks.size(); i++) {
                    assertEquals(expected.get(i), text(backend.valueAt(KEY, marks.get(i))),
                        node.config().nodeId() + " no passo " + i);
                }
            }
        }
    }
}
