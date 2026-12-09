package com.limelight.ui.gamemenu;

import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.nvstream.http.HostPlatform;
import com.limelight.ui.gamemenu.bean.GameMenuQuickBean;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MacOsShortcutsTest {
    @Test
    public void desktopAndAllWindowsShortcutsAdaptForMacOs() {
        assertArrayEquals(
                new short[]{KeyboardTranslator.VK_F11},
                GameMenuFragment.getDesktopShortcutKeys(HostPlatform.MACOS));
        assertArrayEquals(
                new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_UP},
                GameMenuFragment.getAllWindowsShortcutKeys(HostPlatform.MACOS));

        assertArrayEquals(
                new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D},
                GameMenuFragment.getDesktopShortcutKeys(HostPlatform.WINDOWS));
        assertArrayEquals(
                new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_TAB},
                GameMenuFragment.getAllWindowsShortcutKeys(HostPlatform.UNKNOWN));
        assertArrayEquals(
                new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D},
                GameMenuFragment.getDesktopShortcutKeys(null));
    }

    @Test
    public void quickShortcutsSwitchToMacOsPresets() {
        List<GameMenuQuickBean> macShortcuts =
                GameListQuickFragment.buildDefaultShortcuts(HostPlatform.MACOS);

        assertEquals(14, macShortcuts.size());
        boolean hasSpotlight = false;
        boolean hasMissionControl = false;
        boolean hasForceQuit = false;
        for (GameMenuQuickBean bean : macShortcuts) {
            assertFalse("macOS presets should not contain Windows Start menu label",
                    bean.getName().contains("Win"));
            if (bean.getName().contains("聚焦搜索")) {
                hasSpotlight = true;
                assertArrayEquals(
                        new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_SPACE},
                        bean.getDatas());
            }
            if (bean.getName().contains("调度中心")) {
                hasMissionControl = true;
                assertArrayEquals(
                        new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_UP},
                        bean.getDatas());
            }
            if (bean.getName().contains("强制退出")) {
                hasForceQuit = true;
                assertArrayEquals(
                        new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_ESCAPE},
                        bean.getDatas());
            }
        }
        assertTrue(hasSpotlight);
        assertTrue(hasMissionControl);
        assertTrue(hasForceQuit);
    }

    @Test
    public void quickShortcutsPreserveWindowsPresetsForNonMacHosts() {
        List<GameMenuQuickBean> winShortcuts =
                GameListQuickFragment.buildDefaultShortcuts(HostPlatform.WINDOWS);
        List<GameMenuQuickBean> unknownShortcuts =
                GameListQuickFragment.buildDefaultShortcuts(HostPlatform.UNKNOWN);

        assertEquals(11, winShortcuts.size());
        assertEquals(11, unknownShortcuts.size());
        assertEquals("ESC (退出/菜单)", winShortcuts.get(0).getName());
        assertEquals("Win + D (返回桌面)", winShortcuts.get(6).getName());
    }

    @Test
    public void customQuickShortcutStorageIsolatesMacOs() {
        assertEquals(
                GameListQuickFragment.PREF_QUICK_LIST_NAME_MACOS,
                GameListQuickFragment.getQuickListPrefName(HostPlatform.MACOS));
        assertEquals(
                GameListQuickFragment.PREF_QUICK_LIST_NAME,
                GameListQuickFragment.getQuickListPrefName(HostPlatform.WINDOWS));
        assertEquals(
                GameListQuickFragment.PREF_QUICK_LIST_NAME,
                GameListQuickFragment.getQuickListPrefName(HostPlatform.LINUX));
        assertEquals(
                GameListQuickFragment.PREF_QUICK_LIST_NAME,
                GameListQuickFragment.getQuickListPrefName(HostPlatform.UNKNOWN));
        assertEquals(
                GameListQuickFragment.PREF_QUICK_LIST_NAME,
                GameListQuickFragment.getQuickListPrefName(null));
    }
}
