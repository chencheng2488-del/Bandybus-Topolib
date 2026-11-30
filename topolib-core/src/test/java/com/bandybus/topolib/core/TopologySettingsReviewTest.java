package com.bandybus.topolib.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 审查 P2：连锁 withX 不能静默丢掉 uniqueStrongSource。 */
class TopologySettingsReviewTest {

    @Test
    void uniqueStrongSourceSurvivesOtherWithMethods() {
        TopologySettings settings = TopologySettings.DEFAULT
                .withUniqueStrongSource(true)
                .withDefaultTransferRate(1)
                .withNetworkCapacity(2)
                .withMaxNodesPerNetwork(3)
                .withMaxNodesPerPlayer(4)
                .withAllowCreativeStorage(false)
                .withEnabled(false);
        assertTrue(settings.uniqueStrongSource(),
                "withDefaultTransferRate/withNetworkCapacity/... 不能重置 uniqueStrongSource");
    }
}
