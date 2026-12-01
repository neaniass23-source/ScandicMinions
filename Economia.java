package es.scandic.minions;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Cobro por XP o por Vault (por reflexión, sin dependencia al compilar). */
final class Economia {
    static boolean cobrar(Player p, int coste, String moneda) {
        if (coste <= 0) return true;
        if (!moneda.equalsIgnoreCase("vault")) {
            if (p.getLevel() < coste) return false;
            p.setLevel(p.getLevel() - coste);
            return true;
        }
        try {
            Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
            if (vault == null) return false;
            Class<?> clase = Class.forName("net.milkbowl.vault.economy.Economy", true, vault.getClass().getClassLoader());
            RegisteredServiceProvider<?> registro = Bukkit.getServicesManager().getRegistration(clase);
            if (registro == null) return false;
            Object eco = registro.getProvider();
            Object tiene = clase.getMethod("has", OfflinePlayer.class, double.class).invoke(eco, p, (double) coste);
            if (!(Boolean) tiene) return false;
            Object res = clase.getMethod("withdrawPlayer", OfflinePlayer.class, double.class).invoke(eco, p, (double) coste);
            return (Boolean) res.getClass().getMethod("transactionSuccess").invoke(res);
        } catch (ReflectiveOperationException e) {
            Bukkit.getLogger().warning("[ScandicMinions] Error con Vault: " + e);
            return false;
        }
    }
}
