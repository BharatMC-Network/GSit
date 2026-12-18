package dev.geco.gsit.link;

import com.sryel.bharatlands.model.LandFlag;
import dev.geco.gsit.GSitMain;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BharatLandsLinkTest {

    public interface BharatLandsPluginProxy extends Plugin {
        LandManagerProxy getLandManager();
    }

    public interface LandManagerProxy {
        boolean isAllowed(Player player, Location location, LandFlag flag);
    }

    private static Server previousServer;
    private static boolean installedTestServer;
    private static final AtomicReference<Plugin> BHARATLANDS_PLUGIN = new AtomicReference<>();

    @BeforeAll
    static void initBukkitServer() throws Exception {
        if (Bukkit.getServer() != null) {
            return;
        }
        Logger logger = Logger.getLogger("GSitBharatLandsLinkTest");
        PluginManager pmProxy = (PluginManager) Proxy.newProxyInstance(
                BharatLandsLinkTest.class.getClassLoader(),
                new Class<?>[]{PluginManager.class},
                (proxy, method, args) -> {
                    if ("getPlugin".equals(method.getName()) && args != null && args.length == 1 && "BharatLands".equals(args[0])) {
                        return BHARATLANDS_PLUGIN.get();
                    }
                    if ("isPluginEnabled".equals(method.getName())) {
                        Plugin p = BHARATLANDS_PLUGIN.get();
                        return p != null && p.isEnabled();
                    }
                    return null;
                }
        );
        Server serverProxy = (Server) Proxy.newProxyInstance(
                BharatLandsLinkTest.class.getClassLoader(),
                new Class<?>[]{Server.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "TestServer";
                    case "getVersion" -> "1.0-TEST";
                    case "getBukkitVersion" -> "26.1.2";
                    case "getLogger" -> logger;
                    case "getPluginManager" -> pmProxy;
                    case "getOnlinePlayers" -> Collections.emptyList();
                    default -> null;
                }
        );
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        previousServer = (Server) serverField.get(null);
        serverField.set(null, serverProxy);
        installedTestServer = true;
    }

    @AfterAll
    static void restoreBukkitServer() throws Exception {
        BHARATLANDS_PLUGIN.set(null);
        if (installedTestServer) {
            Field serverField = Bukkit.class.getDeclaredField("server");
            serverField.setAccessible(true);
            serverField.set(null, previousServer);
            installedTestServer = false;
        }
    }

    @Test
    void canUseInLocationReflectsBharatLandsProxyTrueAndFalseAndFailsSafeWhenAbsent() throws Exception {
        GSitMain gSitMain = allocateGSitMain();
        World world = (World) Proxy.newProxyInstance(
                BharatLandsLinkTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> "getName".equals(method.getName()) ? "world" : null
        );
        Player player = (Player) Proxy.newProxyInstance(
                BharatLandsLinkTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> "getName".equals(method.getName()) ? "TestPlayer" : null
        );
        Location location = new Location(world, 10, 64, 10);

        // Fail-safe true when BharatLands is absent
        BHARATLANDS_PLUGIN.set(null);
        BharatLandsLink absentLink = new BharatLandsLink(gSitMain);
        assertTrue(absentLink.canUseInLocation(location, player));

        // Proxy BharatLands returning false then true
        AtomicBoolean allowResult = new AtomicBoolean(false);
        LandManagerProxy landManagerProxy = (LandManagerProxy) Proxy.newProxyInstance(
                BharatLandsLinkTest.class.getClassLoader(),
                new Class<?>[]{LandManagerProxy.class},
                (proxy, method, args) -> {
                    if ("isAllowed".equals(method.getName())) {
                        assertSame(player, args[0]);
                        assertSame(location, args[1]);
                        assertEquals(LandFlag.INTERACT_DOOR, args[2]);
                        return allowResult.get();
                    }
                    return null;
                }
        );
        Plugin blPluginProxy = (Plugin) Proxy.newProxyInstance(
                BharatLandsLinkTest.class.getClassLoader(),
                new Class<?>[]{BharatLandsPluginProxy.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isEnabled" -> true;
                    case "getLandManager" -> landManagerProxy;
                    default -> null;
                }
        );
        BHARATLANDS_PLUGIN.set(blPluginProxy);

        BharatLandsLink link = new BharatLandsLink(gSitMain);
        assertFalse(link.canUseInLocation(location, player));

        allowResult.set(true);
        assertTrue(link.canUseInLocation(location, player));

        // Null/invalid inputs fail-safe to true
        assertTrue(link.canUseInLocation(null, player));
        assertTrue(link.canUseInLocation(new Location(null, 0, 64, 0), player));
        assertTrue(link.canUseInLocation(location, null));
    }

    private static GSitMain allocateGSitMain() throws Exception {
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Unsafe unsafe = (Unsafe) unsafeField.get(null);
        return (GSitMain) unsafe.allocateInstance(GSitMain.class);
    }
}
