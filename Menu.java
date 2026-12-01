package es.scandic.minions;

import java.util.Arrays;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class Menu implements InventoryHolder {
    private Inventory inv;
    final java.util.UUID minion;

    private Menu(java.util.UUID minion) { this.minion = minion; }

    @Override public Inventory getInventory() { return inv; }

    static void abrir(ScandicMinions pl, Player p, Minion m) {
        Menu menu = new Menu(m.id);
        menu.inv = Bukkit.createInventory(menu, 27, Texto.de(pl.rellenar(pl.getConfig().getString("menu.titulo", "Minion"), m)));
        menu.pintar(pl, m);
        p.openInventory(menu.inv);
    }

    void pintar(ScandicMinions pl, Minion m) {
        ItemStack relleno = boton(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, relleno);

        ItemStack info = pl.cabeza(m.dueno);
        poner(info, "<#fffa74>ɪɴꜰᴏʀᴍᴀᴄɪóɴ", pl.rellenar("<gray>Dueño: <white>%dueno%", m),
            pl.rellenar("<gray>Tipo: <white>%tipo%", m), pl.rellenar("<gray>Nivel: <white>%nivel%", m));
        inv.setItem(4, info);

        inv.setItem(11, boton(pl.material(m, "produce", Material.CHEST), "<#a8e6cf>ʀᴇᴄᴏɢᴇʀ",
            pl.rellenar("<gray>Guardado: <white>%almacen%/%capacidad%", m), "<yellow>Clic para recoger"));

        if (pl.haySiguiente(m)) {
            int n = m.nivel + 1;
            String moneda = pl.getConfig().getString("moneda-mejoras", "xp").equalsIgnoreCase("vault") ? "$" : " niveles de XP";
            inv.setItem(13, boton(Material.EXPERIENCE_BOTTLE, "<#ffd3b6>ᴍᴇᴊᴏʀᴀʀ ᴀ ɴɪᴠᴇʟ " + n,
                "<gray>Cada <white>" + pl.dato(n, "segundos") + "s<gray>: <white>" + pl.dato(n, "cantidad"),
                "<gray>Capacidad: <white>" + pl.dato(n, "capacidad"),
                "<gray>Coste: <white>" + pl.dato(n, "coste") + moneda));
        } else {
            inv.setItem(13, boton(Material.NETHER_STAR, "<#fffa74>ɴɪᴠᴇʟ ᴍáxɪᴍᴏ"));
        }

        inv.setItem(15, boton(Material.BARRIER, "<#ff8b94>ʀᴇᴛɪʀᴀʀ", "<gray>Primero recoge su contenido"));
    }

    private static ItemStack boton(Material mat, String nombre, String... lore) {
        ItemStack i = new ItemStack(mat);
        poner(i, nombre, lore);
        return i;
    }

    private static void poner(ItemStack i, String nombre, String... lore) {
        ItemMeta meta = i.getItemMeta();
        meta.displayName(Texto.item(nombre));
        meta.lore(Arrays.stream(lore).map(Texto::item).toList());
        i.setItemMeta(meta);
    }
}
