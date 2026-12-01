package es.scandic.minions;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

final class Comando implements TabExecutor {
    private final ScandicMinions pl;
    Comando(ScandicMinions pl) { this.pl = pl; }

    @Override public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase();
        if (sub.equals("dar") || sub.equals("recargar")) {
            if (!s.hasPermission("scminion.admin")) { pl.mensaje(s, "sin-permiso", null, 0); return true; }
            if (sub.equals("recargar")) {
                pl.reloadConfig();
                pl.minions.values().forEach(pl::quitarEntidades); // se vuelven a crear en 1s
                s.sendMessage("Configuración recargada.");
                return true;
            }
            Player p = a.length > 2 ? Bukkit.getPlayerExact(a[1]) : null;
            if (p == null || pl.tipo(a[2].toLowerCase()) == null) {
                s.sendMessage("Uso: /minion dar <jugador conectado> <tipo> [nivel]");
                return true;
            }
            int nivel = 1;
            if (a.length > 3) {
                try { nivel = Integer.parseInt(a[3]); } catch (NumberFormatException ex) { nivel = 0; }
            }
            if (!pl.getConfig().isConfigurationSection("niveles." + nivel)) { s.sendMessage("Ese nivel no existe."); return true; }
            p.getInventory().addItem(pl.objetoMinion(a[2].toLowerCase(), nivel)).values()
                .forEach(i -> p.getWorld().dropItem(p.getLocation(), i).setOwner(p.getUniqueId()));
            s.sendMessage("Minion entregado a " + p.getName() + ".");
            return true;
        }
        if (s instanceof Player p && p.hasPermission("scminion.usar")
                && List.of("recoger", "mejorar", "retirar", "herramienta", "quitar").contains(sub)) {
            pl.accion(p, sub);
            return true;
        }
        s.sendMessage("/minion <recoger|mejorar|retirar|herramienta|quitar|dar|recargar>");
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 1) return filtrar(s.hasPermission("scminion.admin")
            ? List.of("recoger", "mejorar", "retirar", "herramienta", "quitar", "dar", "recargar")
            : List.of("recoger", "mejorar", "retirar", "herramienta", "quitar"), a[0]);
        if (a.length == 3 && a[0].equalsIgnoreCase("dar")) {
            ConfigurationSection t = pl.getConfig().getConfigurationSection("tipos");
            return t == null ? List.of() : filtrar(List.copyOf(t.getKeys(false)), a[2]);
        }
        return null;
    }

    private List<String> filtrar(List<String> l, String inicio) {
        return l.stream().filter(x -> x.startsWith(inicio.toLowerCase())).toList();
    }
}
