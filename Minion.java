package es.scandic.minions;

import java.util.UUID;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.TextDisplay;

final class Minion {
    final UUID id, dueno;
    final String nombreDueno, tipo, mundo;
    final double x, y, z;
    final float yaw;
    int nivel, espera;
    final java.util.List<org.bukkit.inventory.ItemStack> objetos = new java.util.ArrayList<>();
    org.bukkit.inventory.ItemStack herramienta; // null = sin herramienta
    String estado = "Esperando";

    int total() { return objetos.stream().mapToInt(org.bukkit.inventory.ItemStack::getAmount).sum(); }

    /** Guarda una copia del objeto, juntando montones iguales. */
    void meter(org.bukkit.inventory.ItemStack item) {
        int quedan = item.getAmount();
        for (var o : objetos) {
            if (quedan > 0 && o.isSimilar(item)) {
                int n = Math.max(0, Math.min(quedan, o.getMaxStackSize() - o.getAmount()));
                o.setAmount(o.getAmount() + n);
                quedan -= n;
            }
        }
        if (quedan > 0) { var copia = item.clone(); copia.setAmount(quedan); objetos.add(copia); }
    }
    ArmorStand cuerpo;
    TextDisplay holograma;

    Minion(UUID id, UUID dueno, String nombreDueno, String tipo, String mundo,
           double x, double y, double z, float yaw, int nivel) {
        this.id = id; this.dueno = dueno; this.nombreDueno = nombreDueno; this.tipo = tipo;
        this.mundo = mundo; this.x = x; this.y = y; this.z = z; this.yaw = yaw;
        this.nivel = nivel;
    }
}
