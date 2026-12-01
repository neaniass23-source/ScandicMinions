package es.scandic.minions;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;

final class Placeholders extends PlaceholderExpansion {
    private final ScandicMinions pl;
    Placeholders(ScandicMinions pl) { this.pl = pl; }

    @Override public String getIdentifier() { return "scminion"; }
    @Override public String getAuthor() { return "Scandic"; }
    @Override public String getVersion() { return "2.0.0"; }
    @Override public boolean persist() { return true; }

    @Override public String onPlaceholderRequest(Player p, String id) {
        if (p == null) return "";
        if (id.equals("total")) return String.valueOf(pl.cuantos(p.getUniqueId()));
        if (id.equals("limite")) return String.valueOf(pl.limite(p));
        Minion m = pl.seleccionado(p);
        if (m == null) return "-";
        return switch (id) {
            case "tipo", "dueno", "nivel", "almacen", "capacidad", "coste", "estado", "herramienta" -> pl.rellenar("%" + id + "%", m);
            default -> null;
        };
    }
}
