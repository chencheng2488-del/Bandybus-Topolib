package com.bandybus.topolib.mc.storage;

import com.bandybus.topolib.mc.convert.NbtDataView;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertThrows;

/** 审查 P0 回归：损坏存档的 DataStore 必须拒绝读写，不能静默变成空档。 */
class TopolibSavedDataTest {

    @Test
    void corruptStoreRefusesLoadSaveAndMark() {
        Throwable cause = new IOException("bad gzip");
        TopolibSavedData.SavedDataStore store =
                new TopolibSavedData.SavedDataStore(null, "bandybus_topolib_test", cause);

        assertThrows(IllegalStateException.class, () -> store.load("bandybus_topolib_test"));
        assertThrows(IllegalStateException.class,
                () -> store.save("bandybus_topolib_test", new NbtDataView(new CompoundTag())));
        assertThrows(IllegalStateException.class, store::markChanged);
    }
}
