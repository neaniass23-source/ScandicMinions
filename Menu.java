package es.scandic.minions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class Menu implements InventoryHolder {
    static final int HERRAMIENTA = 20, RECOGER = 22, MEJORAR = 24, RETIRAR = 49;
    private static final int[] VISTA = {28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private Inventory inv;
    final java.util.UUID minion;

    private Menu(java.util.UUID minion) { this.minion = minion; }

    @Override public Inventory getInventory() { return inv; }

    static void abrir(ScandicMinions pl, Player p, Minion m) {
        Menu menu = new Menu(m.id);
        menu.inv = Bukkit.createInventory(menu, 54, Texto.de(pl.rellenar(pl.getConfig().getString("menu.titulo", "Minion"), m)));
        menu.pintar(pl, m);
        p.openInventory(menu.inv);
    }

    void pintar(ScandicMinions pl, Minion m) {
        ItemStack oscuro = boton(Material.BLACK_STAINED_GLASS_PANE, " ");
        ItemStack amarillo = boton(Material.YELLOW_STAINED_GLASS_PANE, " ");
        ItemStack naranja = boton(Material.ORANGE_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) {
            boolean borde = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, !borde ? oscuro : i % 2 == 0 ? amarillo : naranja);
        }
        for (int i : VISTA) inv.setItem(i, null);

        ItemStack info = pl.cabeza(m.dueno);
        poner(info, "<gradient:#fffa74:#fdbe6f>ɪɴꜰᴏʀᴍᴀᴄɪóɴ</gradient>", List.of(
            pl.rellenar("<gray>Dueño: <white>%dueno%", m),
            pl.rellenar("<gray>Tipo: <white>%tipo%", m),
            pl.rellenar("<gray>Nivel: <white>%nivel%", m),
            "<gray>Cada: <white>" + pl.dato(m.nivel, "segundos") + "s <gray>Radio: <white>" + pl.dato(m.nivel, "radio"),
            pl.rellenar("<gray>Estado: <white>%estado%", m)));
        inv.setItem(4, info);

        if (m.herramienta == null) {
            inv.setItem(HERRAMIENTA, boton(Material.ITEM_FRAME, "<#ff8b94>ꜱɪɴ ʜᴇʀʀᴀᴍɪᴇɴᴛᴀ",
                "<gray>Haz clic en una herramienta", "<gray>de tu inventario para dársela"));
        } else {
            // Copia solo para mostrar: la real está en el minion.
            ItemStack vista = m.herramienta.clone();
            ItemMeta meta = vista.getItemMeta();
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            if (meta.lore() != null) lore.addAll(meta.lore());
            lore.add(Texto.item("<yellow>Clic para recuperarla"));
            meta.lore(lore);
            vista.setItemMeta(meta);
            inv.setItem(HERRAMIENTA, vista);
        }

        inv.setItem(RECOGER, boton(Material.CHEST, "<#a8e6cf>ʀᴇᴄᴏɢᴇʀ ᴛᴏᴅᴏ",
            pl.rellenar("<gray>Guardado: <white>%almacen%/%capacidad%", m), "<yellow>Clic para recoger"));

        if (pl.haySiguiente(m)) {
            int n = m.nivel + 1;
            String coste = pl.getConfig().getString("moneda-mejoras", "vault").equalsIgnoreCase("vault")
                ? "$" + String.format(java.util.Locale.GERMANY, "%,d", pl.dato(n, "coste"))
                : pl.dato(n, "coste") + " niveles de XP";
            inv.setItem(MEJORAR, boton(Material.EMERALD, "<#ffd3b6>ᴍᴇᴊᴏʀᴀʀ ᴀ ɴɪᴠᴇʟ " + n,
                "<gray>Cada: <white>" + pl.dato(n, "segundos") + "s",
                "<gray>Cantidad: <white>" + pl.dato(n, "cantidad"),
                "<gray>Radio: <white>" + pl.dato(n, "radio"),
                "<gray>Capacidad: <white>" + pl.dato(n, "capacidad"),
                "<gray>Precio: <#a8e6cf>" + coste));
        } else {
            inv.setItem(MEJORAR, boton(Material.NETHER_STAR, "<#fffa74>ɴɪᴠᴇʟ ᴍáxɪᴍᴏ"));
        }

        for (int i = 0; i < VISTA.length && i < m.objetos.size(); i++) inv.setItem(VISTA[i], m.objetos.get(i).clone());
        if (m.objetos.size() > VISTA.length)
            inv.setItem(47, boton(Material.PAPER, "<gray>Y " + (m.objetos.size() - VISTA.length) + " montones más"));

        inv.setItem(RETIRAR, boton(Material.BARRIER, "<#ff8b94>ʀᴇᴛɪʀᴀʀ ᴍɪɴɪᴏɴ",
            "<gray>Antes recoge su contenido", "<gray>y su herramienta"));
    }

    private static ItemStack boton(Material mat, String nombre, String... lore) {
        ItemStack i = new ItemStack(mat);
        poner(i, nombre, Arrays.asList(lore));
        return i;
    }

    private static void poner(ItemStack i, String nombre, List<String> lore) {
        ItemMeta meta = i.getItemMeta();
        meta.displayName(Texto.item(nombre));
        meta.lore(lore.stream().map(Texto::item).toList());
        i.setItemMeta(meta);
    }
}
