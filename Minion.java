package es.scandic.minions;

import java.util.UUID;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.TextDisplay;

final class Minion {
    final UUID id, dueno;
    final String nombreDueno, tipo, mundo;
    final double x, y, z;
    final float yaw;
    int nivel, almacen, espera;
    ArmorStand cuerpo;
    TextDisplay holograma;

    Minion(UUID id, UUID dueno, String nombreDueno, String tipo, String mundo,
           double x, double y, double z, float yaw, int nivel, int almacen) {
        this.id = id; this.dueno = dueno; this.nombreDueno = nombreDueno; this.tipo = tipo;
        this.mundo = mundo; this.x = x; this.y = y; this.z = z; this.yaw = yaw;
        this.nivel = nivel; this.almacen = almacen;
    }
}
