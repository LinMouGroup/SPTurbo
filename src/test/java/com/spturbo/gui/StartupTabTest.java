package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * 启动标签参数解析的纯逻辑测试（无显示依赖）。
 */
public class StartupTabTest {

    @Test
    public void resolvesNamedTabCaseInsensitively() {
        assertEquals("Tracking", StartupTab.resolveTitle("tab=Tracking"));
        assertEquals("Tracking", StartupTab.resolveTitle("tab=tracking"));
        assertEquals(3, StartupTab.resolveIndex("tab=Tracking"));
    }

    @Test
    public void resolvesMultiWordTab() {
        assertEquals("Simulated Data", StartupTab.resolveTitle("tab=Simulated Data"));
        assertEquals(0, StartupTab.resolveIndex("tab=Simulated Data"));
    }

    @Test
    public void resolvesNumericIndex() {
        assertEquals("Detection", StartupTab.resolveTitle("tab=2"));
        assertEquals(2, StartupTab.resolveIndex("tab=2"));
        assertEquals("Analysis", StartupTab.resolveTitle("tab=4"));
    }

    @Test
    public void ignoresSurroundingQuotesAndWhitespace() {
        assertEquals("Denoise", StartupTab.resolveTitle("  \"tab=Denoise\"  "));
    }

    @Test
    public void effectiveArgFallsBackToMacroOptions() {
        assertEquals("tab=Tracking",
                StartupTab.effectiveTabArg("tab=Tracking", null));
        assertEquals("tab=Tracking",
                StartupTab.effectiveTabArg("", "tab=Tracking"));
        assertEquals("tab=Tracking",
                StartupTab.effectiveTabArg("   ", "tab=Tracking"));
        assertEquals("tab=Tracking",
                StartupTab.effectiveTabArg(null, "tab=Tracking"));
        assertNull(StartupTab.effectiveTabArg(null, null));
        assertNull(StartupTab.effectiveTabArg("", "  "));
    }

    @Test
    public void effectiveArgPlusResolveSelectsTrackingFromMacroOptions() {
        String effective = StartupTab.effectiveTabArg("", "tab=Tracking");
        assertEquals("Tracking", StartupTab.resolveTitle(effective));
    }

    @Test
    public void returnsNullForMissingOrUnknownArguments() {
        assertNull(StartupTab.resolveTitle(null));
        assertNull(StartupTab.resolveTitle(""));
        assertNull(StartupTab.resolveTitle("batch"));
        assertNull(StartupTab.resolveTitle("tab=Unknown"));
        assertEquals(-1, StartupTab.resolveIndex("tab=99"));
        assertEquals(-1, StartupTab.resolveIndex("tab=-1"));
    }
}
