package com.axonbase.server;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.engine.HistoryMaintenance;

/** Métricas do histórico de versões (Time Travel), no formato do Prometheus. */
final class HistoryMetrics {

    private HistoryMetrics() {
    }

    static void append(StringBuilder sb, Datastore ds, HistoryMaintenance maintenance) {
        var store = ds.historyBackend();
        if (store == null) {
            metric(sb, "axe_time_travel_entries", "gauge", 0);
            return;
        }
        var oldest = store.oldestHistory();
        metric(sb, "axe_time_travel_entries", "gauge", store.historyEntries());
        metric(sb, "axe_time_travel_bytes", "gauge", store.historyBytes());
        metric(sb, "axe_time_travel_oldest_entry_timestamp_seconds", "gauge",
            oldest == null ? 0 : oldest.physical() / 1000);
        metric(sb, "axe_time_travel_collected_total", "counter", maintenance == null ? 0 : maintenance.removedTotal());
        metric(sb, "axe_time_travel_last_collection_timestamp_seconds", "gauge",
            maintenance == null ? 0 : maintenance.lastRunMillis() / 1000);
    }

    private static void metric(StringBuilder sb, String name, String type, Number value) {
        sb.append("# TYPE ").append(name).append(' ').append(type).append('\n')
          .append(name).append(' ').append(value).append('\n');
    }
}
