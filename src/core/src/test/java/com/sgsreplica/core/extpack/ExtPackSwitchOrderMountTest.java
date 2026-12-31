package com.sgsreplica.core.extpack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P3 包开关、依赖拓扑与用户优先级排序、四层独立挂载/卸载与加载失败回退测试。 */
class ExtPackSwitchOrderMountTest {
    @TempDir Path tmp;

    @Test void defaultFourLayersMountOnRealWorkspace() {
        Path ws = ExtPackTestSupport.wsRoot();
        ExtPackManager m = BuiltinExtPacks.registerDefaultWithDeps(ws);
        for (String id : m.registeredIds()) {
            assertTrue(m.enableWithDependencies(id), () -> "enable failed: " + m.state(id).reason());
        }
        List<ExtPackManager.PackState> states = m.states();
        assertEquals(4, states.size());
        assertTrue(states.stream().allMatch(s -> s.enabled() && s.mounted() && s.shaOk() && !s.fallbackActive()));
        // 拓扑要求依赖在前
        List<String> order = m.resolveOrder();
        assertTrue(order.indexOf("builtin-rule-official-86") < order.indexOf("builtin-anim-official-sk"));
        assertTrue(order.indexOf("builtin-rule-official-86") < order.indexOf("builtin-ui-official-hall"));
    }

    @Test void toggleOffUnloadsOnlyTargetPack() {
        ExtPackManager m = BuiltinExtPacks.registerDefaultWithDeps(ExtPackTestSupport.wsRoot());
        for (String id : m.registeredIds()) m.enableWithDependencies(id);
        assertTrue(m.setEnabled("builtin-ui-official-hall", false));
        assertFalse(m.state("builtin-ui-official-hall").enabled());
        assertFalse(m.state("builtin-ui-official-hall").mounted());
        assertTrue(m.state("builtin-rule-official-86").enabled());
        assertTrue(m.state("builtin-rule-official-86").mounted());
        assertTrue(m.state("builtin-portrait-official-hall").mounted());
    }

    @Test void enableWithoutEnabledDependencyFailsAndFallsBack() {
        ExtPackManager m = BuiltinExtPacks.registerDefaultWithDeps(ExtPackTestSupport.wsRoot());
        assertFalse(m.setEnabled("builtin-anim-official-sk", true)); // 依赖 RulePack 未启用
        ExtPackManager.PackState st = m.state("builtin-anim-official-sk");
        assertFalse(st.enabled());
        assertFalse(st.mounted());
        assertTrue(st.fallbackActive());
        assertFalse(m.failureLog().isEmpty());
    }

    @Test void enableWithDependenciesMountsAll() {
        ExtPackManager m = BuiltinExtPacks.registerDefaultWithDeps(ExtPackTestSupport.wsRoot());
        assertTrue(m.enableWithDependencies("builtin-ui-official-hall"));
        assertTrue(m.state("builtin-rule-official-86").mounted());
        assertTrue(m.state("builtin-ui-official-hall").mounted());
    }

    @Test void dependencyVersionRangeMismatchFallsBack() throws Exception {
        Path root = tmp.resolve("v");
        ExtPackManifest base = ExtPackTestSupport.basicBuilder("dep-base", ExtPackLayer.RulePack, root,
                "b.txt").build();
        ExtPackManifest dep = ExtPackTestSupport.basicBuilder("dep-app", ExtPackLayer.UiThemePack, root, "a.txt")
                .addDependency("dep-base", ">=9.0.0").build();
        ExtPackManager m = new ExtPackManager("standby");
        m.register(base, root); m.register(dep, root);
        assertTrue(m.setEnabled("dep-base", true));
        assertFalse(m.setEnabled("dep-app", true));
        assertTrue(m.state("dep-app").fallbackActive());
        assertTrue(m.state("dep-app").reason().contains("依赖版本不匹配"));
    }

    @Test void shaMismatchTriggersFallbackAndStaysUnmounted() throws Exception {
        Path root = tmp.resolve("sha");
        ExtPackManifest m1 = ExtPackTestSupport.basicBuilder("sha-pack", ExtPackLayer.RulePack, root,
                "rule.cfg").build();
        ExtPackManager m = new ExtPackManager("standby");
        m.register(m1, root);
        assertTrue(m.setEnabled("sha-pack", true));
        ExtPackTestSupport.write(root, "rule.cfg", "corrupted-after-mount");
        assertFalse(m.recheckSha("sha-pack"));
        assertFalse(m.state("sha-pack").enabled());
        assertFalse(m.state("sha-pack").mounted());
        assertTrue(m.state("sha-pack").fallbackActive());
        // 关闭后再次开启仍因 SHA 失配回退
        assertFalse(m.setEnabled("sha-pack", true));
        assertFalse(m.state("sha-pack").enabled());
    }

    @Test void userPriorityOrderRespectsTopoAndMove() throws Exception {
        ExtPackManager m = new ExtPackManager("s");
        m.register(ExtPackTestSupport.basicBuilder("p-a", ExtPackLayer.RulePack, tmp, "1.txt").build(), tmp);
        m.register(ExtPackTestSupport.basicBuilder("p-b", ExtPackLayer.UiThemePack, tmp, "2.txt")
                .addDependency("p-a", "^1.0.0").build(), tmp);
        m.register(ExtPackTestSupport.basicBuilder("p-c", ExtPackLayer.PortraitPack, tmp, "3.txt").build(), tmp);
        assertFalse(m.moveUp("p-a")); // 首元素上移无效
        assertTrue(m.moveDown("p-a"));
        assertTrue(m.moveUp("p-c"));
        List<String> order = m.resolveOrder();
        assertTrue(order.indexOf("p-a") < order.indexOf("p-b"));
        assertDoesNotThrow(() -> m.setPriorityOrder(List.of("p-b", "p-a", "p-b")));
        assertEquals(List.of("p-b", "p-a", "p-c"), m.priorityOrder());
        assertTrue(m.resolveOrder().indexOf("p-a") < m.resolveOrder().indexOf("p-b"));
    }

    @Test void cyclicDependenciesRejected() throws Exception {
        ExtPackManager m = new ExtPackManager("s");
        m.register(ExtPackTestSupport.basicBuilder("cyc-a", ExtPackLayer.RulePack, tmp, "ca.txt")
                .addDependency("cyc-b", "").build(), tmp);
        m.register(ExtPackTestSupport.basicBuilder("cyc-b", ExtPackLayer.RulePack, tmp, "cb.txt")
                .addDependency("cyc-a", "").build(), tmp);
        assertThrows(ExtPackException.class, m::resolveOrder);
    }

    @Test void independentMountAndUnmountAcrossFourLayers() {
        ExtPackManager m = BuiltinExtPacks.registerDefaultWithDeps(ExtPackTestSupport.wsRoot());
        for (String id : m.registeredIds()) m.enableWithDependencies(id);
        assertTrue(m.unmount("builtin-anim-official-sk"));
        assertTrue(m.state("builtin-anim-official-sk").enabled()); // 卸载不关闭开关
        assertFalse(m.state("builtin-anim-official-sk").mounted());
        assertTrue(m.mount("builtin-anim-official-sk"));
        assertTrue(m.state("builtin-anim-official-sk").mounted());
        // 卸载 RulePack 不连带卸载其他层挂载标记（层独立），但 AnimPack 重新加载需依赖启用
        assertTrue(m.unmount("builtin-rule-official-86"));
        assertTrue(m.state("builtin-portrait-official-hall").mounted());
        assertTrue(m.state("builtin-ui-official-hall").mounted());
    }

    @Test void duplicateAndUnregisteredIdsHandledSafely() throws Exception {
        ExtPackManager m = new ExtPackManager("s");
        ExtPackManifest m1 = ExtPackTestSupport.basicBuilder("only-one", ExtPackLayer.RulePack, tmp,
                "one.txt").build();
        m.register(m1, tmp);
        assertThrows(ExtPackException.class, () -> m.register(m1, tmp));
        assertFalse(m.setEnabled("not-exists", true));
        assertFalse(m.mount("not-exists"));
        assertFalse(m.unmount("not-exists"));
        assertFalse(m.recheckSha("not-exists"));
        assertNull(m.state("not-exists"));
        assertNull(m.manifest("not-exists"));
    }
}
