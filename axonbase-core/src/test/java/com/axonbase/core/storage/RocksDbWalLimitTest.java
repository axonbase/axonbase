package com.axonbase.core.storage;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.rocksdb.DBOptions;
import org.rocksdb.RocksDB;

class RocksDbWalLimitTest {

    @Test
    void logDeEscritaTemTetoMenorQueOPadraoDoRocksDb() {
        RocksDB.loadLibrary();
        try (DBOptions options = RocksDbBackend.defaultDbOptions()) {
            // zero é o padrão do RocksDB: quatro vezes a soma dos buffers, vários gigabytes
            assertTrue(options.maxTotalWalSize() > 0, "sem teto");
            assertTrue(options.maxTotalWalSize() <= 512L << 20, "teto " + options.maxTotalWalSize());
        }
    }
}
