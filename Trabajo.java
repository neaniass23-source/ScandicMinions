package es.scandic.minions;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Lo que hace cada minion con su herramienta. */
final class Trabajo implements Listener {
    private final ScandicMinions pl;
    private Minion atacando;
    private LivingEntity objetivo;

    Trabajo(ScandicMinions pl) { this.pl = pl; }

    void avanzar(Minion m, Location l) {
        ConfigurationSection t = pl.tipo(m.tipo);
        if (t == null) return;
        Player dueno = Bukkit.getPlayer(m.dueno);
        if (pl.getConfig().getStringList("trabajo.mundos-bloqueados").contains(m.mundo)) { m.estado = "Mundo bloqueado"; return; }
        if (dueno == null && pl.getConfig().getBoolean("trabajo.requiere-dueno-conectado", true)) { m.estado = "Dueño desconectado"; return; }
        if (m.herramienta == null || !pl.sirve(m, m.herramienta)) { m.estado = "Falta herramienta"; return; }
        if (gastada(m)) { m.estado = "Herramienta gastada"; return; }
        if (m.total() >= pl.dato(m.nivel, "capacidad")) { m.estado = "Almacén lleno"; return; }

        int segundos = Math.max(1, pl.dato(m.nivel, "segundos"));
        if (m.tipo.equals("pescador")) {
            int cebo = m.herramienta.getEnchantmentLevel(Enchantment.LURE);
            segundos = Math.max(1, (int) Math.round(segundos * 2 * (1 - 0.15 * Math.min(cebo, 3))));
        }
        if (++m.espera < segundos) {
            if (!m.estado.startsWith("Sin ")) m.estado = "Trabajando";
            return;
        }
        m.espera = 0;

        int radio = Math.max(1, Math.min(8, pl.dato(m.nivel, "radio")));
        int veces = Math.max(1, pl.dato(m.nivel, "cantidad"));
        boolean algo = switch (m.tipo) {
            case "cazador" -> cazar(m, l, radio, veces);
            case "pescador" -> pescar(m, l, radio, veces, t);
            default -> romper(m, l, radio, veces, t, dueno);
        };
        if (algo) {
            m.estado = "Trabajando";
            pl.animar(m, l);
        } else {
            m.estado = switch (m.tipo) {
                case "cazador" -> "Sin mobs cerca";
                case "pescador" -> "Sin agua cerca";
                default -> "Sin nada que recoger";
            };
        }
    }

    // ---------- cazador ----------
    private boolean cazar(Minion m, Location l, int radio, int veces) {
        boolean sinNombre = pl.getConfig().getBoolean("trabajo.cazador-ignora-mobs-con-nombre", true);
        int hechos = 0;
        for (Entity e : l.getWorld().getNearbyEntities(l, radio, radio, radio)) {
            if (hechos >= veces || gastada(m)) break;
            // Solo monstruos normales: nunca jugadores, animales, aldeanos ni jefes.
            if (!(e instanceof Enemy) || !(e instanceof LivingEntity mob) || e instanceof Boss
                || e instanceof Warden || e instanceof ElderGuardian) continue;
            if (mob.isDead() || mob.isInvulnerable() || (sinNombre && mob.customName() != null)) continue;
            if (mob instanceof Tameable domable && domable.isTamed()) continue;
            atacando = m;
            objetivo = mob;
            try {
                mob.damage(dano(m.herramienta), m.cuerpo);
            } finally {
                atacando = null;
                objetivo = null;
            }
            desgastar(m);
            hechos++;
        }
        return hechos > 0;
    }

    private double dano(ItemStack espada) {
        String material = espada.getType().name();
        double base = material.startsWith("NETHERITE") ? 8 : material.startsWith("DIAMOND") ? 7
            : material.startsWith("IRON") ? 6 : material.startsWith("STONE") || material.startsWith("COPPER") ? 5 : 4;
        int filo = espada.getEnchantmentLevel(Enchantment.SHARPNESS);
        return base + (filo > 0 ? 0.5 * filo + 0.5 : 0);
    }

    /** Los objetos del mob van al almacén; lo que no quepa cae al suelo como siempre. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void muerte(EntityDeathEvent e) {
        if (atacando == null || e.getEntity() != objetivo) return;
        int libre = pl.dato(atacando.nivel, "capacidad") - atacando.total();
        for (Iterator<ItemStack> it = e.getDrops().iterator(); it.hasNext(); ) {
            ItemStack drop = it.next();
            if (drop == null || drop.getType().isAir() || drop.getAmount() > libre) continue;
            atacando.meter(drop);
            libre -= drop.getAmount();
            it.remove();
        }
    }

    // ---------- pescador ----------
    private boolean pescar(Minion m, Location l, int radio, int veces, ConfigurationSection t) {
        if (!hayAgua(l, radio)) return false;
        ConfigurationSection capturas = t.getConfigurationSection("capturas");
        if (capturas == null) return false;
        int suma = capturas.getKeys(false).stream().mapToInt(k -> Math.max(0, capturas.getInt(k))).sum();
        if (suma <= 0) return false;
        for (int i = 0; i < veces && !gastada(m) && m.total() < pl.dato(m.nivel, "capacidad"); i++) {
            int azar = ThreadLocalRandom.current().nextInt(suma);
            for (String k : capturas.getKeys(false)) {
                azar -= Math.max(0, capturas.getInt(k));
                if (azar >= 0) continue;
                Material pez = Material.matchMaterial(k);
                if (pez != null) { m.meter(new ItemStack(pez)); desgastar(m); }
                break;
            }
        }
        l.getWorld().spawnParticle(Particle.SPLASH, l.clone().add(0, 0.3, 0), 20, 1.0, 0.1, 1.0);
        return true;
    }

    private boolean hayAgua(Location l, int radio) {
        for (int x = -radio; x <= radio; x++)
            for (int z = -radio; z <= radio; z++)
                for (int y = -2; y <= 0; y++) {
                    Block b = bloque(l, x, y, z);
                    if (b != null && b.getType() == Material.WATER) return true;
                }
        return false;
    }

    // ---------- minero, granjero y leñador ----------
    private Block bloque(Location l, int x, int y, int z) {
        int bx = l.getBlockX() + x, by = l.getBlockY() + y, bz = l.getBlockZ() + z;
        World w = l.getWorld();
        // Nunca cargar chunks ni salir de los límites del mundo.
        if (by < w.getMinHeight() || by >= w.getMaxHeight() || !w.isChunkLoaded(bx >> 4, bz >> 4)) return null;
        return w.getBlockAt(bx, by, bz);
    }

    private boolean romper(Minion m, Location l, int radio, int veces, ConfigurationSection t, Player dueno) {
        boolean lenador = m.tipo.equals("lenador");
        boolean granjero = m.tipo.equals("granjero");
        Set<String> lista = new HashSet<>(t.getStringList("bloques"));
        int arriba = lenador ? 7 : 2;
        List<Block> candidatos = new ArrayList<>();
        for (int x = -radio; x <= radio; x++)
            for (int z = -radio; z <= radio; z++)
                for (int y = -1; y <= arriba; y++) {
                    if (x == 0 && z == 0 && y < 0) continue; // el suelo del minion
                    Block b = bloque(l, x, y, z);
                    if (b == null) continue;
                    if (lenador ? Tag.LOGS.isTagged(b.getType()) && esArbol(l, b) : lista.contains(b.getType().name()))
                        candidatos.add(b);
                }
        Collections.shuffle(candidatos);

        int hechos = 0;
        for (Block b : candidatos) {
            if (hechos >= veces || gastada(m)) break;
            if (granjero && !(b.getBlockData() instanceof Ageable a && a.getAge() == a.getMaximumAge())) continue;
            List<ItemStack> drops = new ArrayList<>(b.getDrops(m.herramienta));
            if (drops.isEmpty()) continue; // p. ej. un pico que no sirve para ese mineral
            if (m.total() + drops.stream().mapToInt(ItemStack::getAmount).sum() > pl.dato(m.nivel, "capacidad")) continue;

            boolean soltar = true;
            if (pl.getConfig().getBoolean("trabajo.comprobar-protecciones", true)) {
                // Sin el dueño conectado no se puede comprobar, así que no se rompe nada.
                if (dueno == null) break;
                Material antes = b.getType();
                BlockBreakEvent evento = new BlockBreakEvent(b, dueno);
                Bukkit.getPluginManager().callEvent(evento);
                // Otro plugin lo ha denegado o ya ha cambiado el bloque.
                if (evento.isCancelled() || b.getType() != antes) continue;
                soltar = evento.isDropItems();
            }

            if (granjero) {
                Ageable cultivo = (Ageable) b.getBlockData();
                if (soltar) replantar(b.getType(), drops);
                cultivo.setAge(0);
                b.setBlockData(cultivo);
            } else {
                b.setType(Material.AIR);
            }
            if (soltar) drops.forEach(m::meter);
            desgastar(m);
            hechos++;
        }
        return hechos > 0;
    }

    /** Descuenta una semilla por volver a plantar. */
    private void replantar(Material cultivo, List<ItemStack> drops) {
        Material semilla = switch (cultivo) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
        for (Iterator<ItemStack> it = drops.iterator(); it.hasNext(); ) {
            ItemStack d = it.next();
            if (d.getType() != semilla) continue;
            if (d.getAmount() > 1) d.setAmount(d.getAmount() - 1); else it.remove();
            return;
        }
    }

    /** Busca hojas naturales cerca para no talar casas de madera. */
    private boolean esArbol(Location l, Block tronco) {
        int ox = tronco.getX() - l.getBlockX(), oy = tronco.getY() - l.getBlockY(), oz = tronco.getZ() - l.getBlockZ();
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++)
                for (int y = 0; y <= 5; y++) {
                    Block b = bloque(l, ox + x, oy + y, oz + z);
                    if (b != null && b.getBlockData() instanceof Leaves hoja && !hoja.isPersistent()) return true;
                }
        return false;
    }

    // ---------- durabilidad ----------
    private boolean gastada(Minion m) {
        if (!pl.getConfig().getBoolean("trabajo.desgastar-herramienta", true) || m.herramienta == null) return false;
        if (!(m.herramienta.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d) || d.isUnbreakable()) return false;
        int maximo = d.hasMaxDamage() ? d.getMaxDamage() : m.herramienta.getType().getMaxDurability();
        return maximo > 0 && d.getDamage() >= maximo - 1;
    }

    private void desgastar(Minion m) {
        if (!pl.getConfig().getBoolean("trabajo.desgastar-herramienta", true) || gastada(m)) return;
        ItemMeta meta = m.herramienta.getItemMeta();
        if (!(meta instanceof org.bukkit.inventory.meta.Damageable d) || meta.isUnbreakable()) return;
        int irrompible = m.herramienta.getEnchantmentLevel(Enchantment.UNBREAKING);
        if (ThreadLocalRandom.current().nextInt(irrompible + 1) != 0) return;
        d.setDamage(d.getDamage() + 1);
        m.herramienta.setItemMeta(meta);
    }
}
