package dev.geco.gsit.link;

import dev.geco.gsit.GSitMain;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.logging.Level;

public class BharatLandsLink {

    private final GSitMain gSitMain;
    private Method getLandManagerMethod;
    private Method isAllowedMethod;
    private Object interactFlag;
    private boolean initialized = false;
    private boolean failed = false;

    public BharatLandsLink(GSitMain gSitMain) {
        this.gSitMain = gSitMain;
    }

    private boolean ensureInitialized(Plugin plugin) {
        if (initialized) return true;
        if (failed) return false;
        try {
            Class<?> pluginClass = plugin.getClass();
            getLandManagerMethod = pluginClass.getMethod("getLandManager");
            Class<?> landFlagClass = Class.forName("com.sryel.bharatlands.model.LandFlag", true, pluginClass.getClassLoader());
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object flag = Enum.valueOf((Class<Enum>) landFlagClass, "INTERACT_DOOR");
            interactFlag = flag;
            Object landManager = getLandManagerMethod.invoke(plugin);
            if (landManager == null) return false;
            isAllowedMethod = landManager.getClass().getMethod("isAllowed", Player.class, Location.class, landFlagClass);
            initialized = true;
            return true;
        } catch (Throwable e) {
            failed = true;
            gSitMain.getLogger().log(Level.WARNING, "Could not initialize BharatLands reflection hook!", e);
            return false;
        }
    }

    public boolean canUseInLocation(Location location, Player player) {
        if (location == null || location.getWorld() == null || player == null) return true;
        Plugin plugin = Bukkit.getPluginManager().getPlugin("BharatLands");
        if (plugin == null || !plugin.isEnabled()) return true;
        if (!ensureInitialized(plugin)) return true;
        try {
            Object landManager = getLandManagerMethod.invoke(plugin);
            if (landManager == null) return true;
            Object allowed = isAllowedMethod.invoke(landManager, player, location, interactFlag);
            return !Boolean.FALSE.equals(allowed);
        } catch (Throwable e) {
            if (!failed) {
                failed = true;
                gSitMain.getLogger().log(Level.WARNING, "Could not check BharatLands location!", e);
            }
            return true;
        }
    }
}
