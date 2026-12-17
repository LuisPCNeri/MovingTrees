package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class XrayCucumberReportListenerTest {

    @Test
    void mapsUserStoryTagsToMunicipalStories() {
        assertEquals("MT-29", XrayCucumberReportListener.requirementKey("US_01"));
        assertEquals("MT-51", XrayCucumberReportListener.requirementKey("US_23"));
    }

    @Test
    void mapsTheServiceMonitoringScenarioToTheIndicatorsStory() {
        assertEquals("MT-51", XrayCucumberReportListener.requirementKey("SC_24"));
    }

    @Test
    void ignoresTagsWithoutAStory() {
        assertNull(XrayCucumberReportListener.requirementKey("CROSS_WORKFLOW"));
        assertNull(XrayCucumberReportListener.requirementKey("US_24"));
        assertNull(XrayCucumberReportListener.requirementKey("US_00"));
    }
}
