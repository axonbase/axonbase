package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.KvBackend;
import com.axonbase.core.storage.MemoryBackend;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Redefinir um índice apaga as entradas antigas: enquanto isso a consulta não pode usá-lo. */
@DisplayName("Redefinição de índice columnar não atende consulta pela metade")
class ColumnarRedefineIndexTest {

    /** Chama {@code afterColumnarDelete} depois de cada entrada columnar apagada. */
    private static final class Watching implements KvBackend {
        private final MemoryBackend inner = new MemoryBackend();
        private Runnable afterColumnarDelete;

        @Override
        public Optional<byte[]> get(String key) {
            return inner.get(key);
        }

        @Override
        public void put(String key, byte[] value) {
            inner.put(key, value);
        }

        @Override
        public boolean putIfAbsent(String key, byte[] value) {
            return inner.putIfAbsent(key, value);
        }

        @Override
        public boolean delete(String key) {
            boolean existed = inner.delete(key);
            if (key.startsWith("CI|") && afterColumnarDelete != null) {
                afterColumnarDelete.run();
            }
            return existed;
        }

        @Override
        public List<String> keysWithPrefix(String prefix) {
            return inner.keysWithPrefix(prefix);
        }
    }

    private static Session session() {
        Session s = Session.create();
        s.namespace("test");
        s.database("dev");
        return s;
    }

    @Test
    void consultaDuranteAPurga() {
        Watching backend = new Watching();
        Datastore ds = new Datastore(backend);
        ds.createDatabase("test", "dev");
        ds.execute("DEFINE TABLE t SCHEMALESS", session(), null);
        ds.execute("DEFINE INDEX g_col ON TABLE t COLUMNS g COLUMNAR", session(), null);
        for (int i = 0; i < 50; i++) {
            ds.execute("CREATE t:" + i + " CONTENT {g: 3}", session(), null);
        }
        List<Integer> seen = new ArrayList<>();
        int[] deleted = {0};
        backend.afterColumnarDelete = () -> {
            if (++deleted[0] % 10 == 0) {
                seen.add(ds.execute("SELECT id FROM t WHERE g = 3", session(), null).asArray().size());
            }
        };

        ds.execute("DEFINE INDEX g_col ON TABLE t COLUMNS g COLUMNAR", session(), null);

        assertFalse(seen.isEmpty(), "a redefinição não apagou entradas");
        assertEquals(List.of(), seen.stream().filter(n -> n != 50).toList());
        backend.afterColumnarDelete = null;
        assertEquals(50, ds.execute("SELECT id FROM t WHERE g = 3", session(), null).asArray().size());
    }
}
