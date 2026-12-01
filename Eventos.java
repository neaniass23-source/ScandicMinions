package es.scandic.minions;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class Eventos implements Listener {
    private final ScandicMinions pl;
    Eventos(ScandicMinions pl) { this.pl = pl; }

    private boolean esMinion(ItemStack i) {
        return i != null && i.hasItemMeta()
            && i.getItemMeta().getPersistentDataContainer().has(pl.claveTipo, PersistentDataType.STRING);
    }

    /** Impide que la cabeza se coloque como bloque normal. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void bloque(BlockPlaceEvent e) {
        if (esMinion(e.getItemInHand())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void colocar(PlayerInteractEvent e) {
        ItemStack item = e.getItem();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || !esMinion(item)) return;
        boolean denegado = e.useInteractedBlock() == Event.Result.DENY;
        e.setCancelled(true);
        if (denegado || e.getHand() == null || e.getClickedBlock() == null) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("scminion.usar")) { pl.mensaje(p, "sin-permiso", null, 0); return; }
        Block destino = e.getClickedBlock().getRelative(e.getBlockFace());
        Location l = destino.getLocation().add(0.5, 0, 0.5);
        boolean ocupado = pl.minions.values().stream().anyMatch(m -> m.mundo.equals(destino.getWorld().getName())
            && Math.floor(m.x) == destino.getX() && Math.floor(m.y) == destino.getY() && Math.floor(m.z) == destino.getZ());
        if (ocupado || !destino.isPassable() || destino.isLiquid() || !destino.getRelative(BlockFace.UP).isPassable()) {
            pl.mensaje(p, "sin-espacio", null, 0); return;
        }
        if (pl.cuantos(p.getUniqueId()) >= pl.limite(p)) { pl.mensaje(p, "limite", null, 0); pl.sonido(p, "error"); return; }
        var datos = item.getItemMeta().getPersistentDataContainer();
        String tipo = datos.get(pl.claveTipo, PersistentDataType.STRING);
        if (pl.tipo(tipo) == null) return;
        int nivel = datos.getOrDefault(pl.claveNivel, PersistentDataType.INTEGER, 1);
        Minion m = new Minion(UUID.randomUUID(), p.getUniqueId(), p.getName(), tipo, destino.getWorld().getName(),
            l.getX(), l.getY(), l.getZ(), p.getLocation().getYaw() + 180f, nivel);
        pl.minions.put(m.id, m);
        ItemStack enMano = p.getInventory().getItem(e.getHand());
        enMano.setAmount(enMano.getAmount() - 1);
        pl.guardar();
        pl.mensaje(p, "colocado", m, 0);
        pl.sonido(p, "colocar");
    }

    private Minion de(Entity entidad) {
        String id = entidad.getPersistentDataContainer().get(pl.claveEntidad, PersistentDataType.STRING);
        return id == null ? null : pl.minions.get(UUID.fromString(id));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void clic(PlayerInteractAtEntityEvent e) {
        Minion m = de(e.getRightClicked());
        if (m == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!pl.puedeUsar(p, m)) { pl.mensaje(p, "no-es-tuyo", m, 0); pl.sonido(p, "error"); return; }
        pl.seleccion.put(p.getUniqueId(), m.id);
        pl.sonido(p, "abrir");
        // Un tick después, para no abrir inventarios dentro del propio evento.
        pl.getServer().getScheduler().runTask(pl, () -> {
            if (!p.isOnline() || !pl.minions.containsKey(m.id)) return;
            if (pl.getConfig().getString("menu.modo", "interno").equalsIgnoreCase("deluxemenus")) {
                pl.getServer().dispatchCommand(pl.getServer().getConsoleSender(),
                    pl.getConfig().getString("menu.comando-deluxemenus", "").replace("%player%", p.getName()));
            } else {
                Menu.abrir(pl, p, m);
            }
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void danar(org.bukkit.event.entity.EntityDamageEvent e) {
        if (de(e.getEntity()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void manipular(PlayerArmorStandManipulateEvent e) {
        if (de(e.getRightClicked()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void pulsar(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() == null) return;
        ClickType c = e.getClick();
        if (c != ClickType.LEFT && c != ClickType.RIGHT && c != ClickType.SHIFT_LEFT && c != ClickType.SHIFT_RIGHT) return;
        boolean arriba = e.getClickedInventory() == e.getView().getTopInventory();
        int casilla = e.getSlot();
        String accion = !arriba ? "dar" : switch (e.getRawSlot()) {
            case Menu.HERRAMIENTA -> "quitar";
            case Menu.RECOGER -> "recoger";
            case Menu.MEJORAR -> "mejorar";
            case Menu.RETIRAR -> "retirar";
            default -> null;
        };
        if (accion == null || (!arriba && e.getCurrentItem() == null)) return;
        pl.getServer().getScheduler().runTask(pl, () -> {
            if (p.getOpenInventory().getTopInventory().getHolder() != menu) return;
            pl.seleccion.put(p.getUniqueId(), menu.minion);
            if (accion.equals("dar")) {
                Minion elegido = pl.seleccionado(p);
                if (elegido != null) pl.darHerramienta(p, elegido, casilla);
                else pl.mensaje(p, "sin-seleccion", null, 0);
            } else {
                pl.accion(p, accion);
            }
            Minion m = pl.minions.get(menu.minion);
            if (m != null) menu.pintar(pl, m);
        });
    }

    @EventHandler
    public void arrastrar(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void salir(PlayerQuitEvent e) { pl.seleccion.remove(e.getPlayer().getUniqueId()); }
}
