package es.scandic.minions;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class ScandicMinions extends JavaPlugin {
    final Map<UUID, Minion> minions = new LinkedHashMap<>();
    /** Último minion que ha tocado cada jugador (lo usan los comandos y DeluxeMenus). */
    final Map<UUID, UUID> seleccion = new HashMap<>();
    NamespacedKey claveTipo, claveNivel, claveEntidad;

    @Override public void onEnable() {
        saveDefaultConfig();
        claveTipo = new NamespacedKey(this, "tipo");
        claveNivel = new NamespacedKey(this, "nivel");
        claveEntidad = new NamespacedKey(this, "minion");
        if (!cargar()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getPluginManager().registerEvents(new Eventos(this), this);
        Comando comando = new Comando(this);
        PluginCommand pc = Objects.requireNonNull(getCommand("minion"));
        pc.setExecutor(comando);
        pc.setTabCompleter(comando);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) new Placeholders(this).register();
        getServer().getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
        getServer().getScheduler().runTaskTimer(this, this::guardar, 20L * 60, 20L * 60);
    }

    private boolean listo = false;

    @Override public void onDisable() {
        if (listo) guardar();
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
        minions.values().forEach(this::quitarEntidades);
    }

    // ---------- datos ----------
    private File archivo() { return new File(getDataFolder(), "datos.yml"); }

    private boolean cargar() {
        YamlConfiguration y = new YamlConfiguration();
        try {
            if (archivo().exists()) y.load(archivo());
            ConfigurationSection s = y.getConfigurationSection("minions");
            if (s != null) for (String k : s.getKeys(false)) {
                ConfigurationSection m = Objects.requireNonNull(s.getConfigurationSection(k));
                Minion mn = new Minion(UUID.fromString(k), UUID.fromString(m.getString("dueno", "")),
                    m.getString("nombre"), m.getString("tipo"), m.getString("mundo"),
                    m.getDouble("x"), m.getDouble("y"), m.getDouble("z"), (float) m.getDouble("yaw"),
                    m.getInt("nivel", 1), m.getInt("almacen"));
                minions.put(mn.id, mn);
            }
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            // No arrancar: así nunca se sobrescribe un datos.yml dañado.
            getLogger().severe("No se pudo leer datos.yml: " + e);
            return false;
        }
        listo = true;
        return true;
    }

    void guardar() {
        YamlConfiguration y = new YamlConfiguration();
        for (Minion m : minions.values()) {
            ConfigurationSection s = y.createSection("minions." + m.id);
            s.set("dueno", m.dueno.toString()); s.set("nombre", m.nombreDueno);
            s.set("tipo", m.tipo); s.set("mundo", m.mundo);
            s.set("x", m.x); s.set("y", m.y); s.set("z", m.z); s.set("yaw", m.yaw);
            s.set("nivel", m.nivel); s.set("almacen", m.almacen);
        }
        try {
            File tmp = new File(getDataFolder(), "datos.tmp");
            y.save(tmp);
            Files.move(tmp.toPath(), archivo().toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            getLogger().severe("No se pudo guardar datos.yml: " + e);
        }
    }

    // ---------- configuración ----------
    ConfigurationSection tipo(String id) { return getConfig().getConfigurationSection("tipos." + id); }

    int dato(int nivel, String campo) { return getConfig().getInt("niveles." + nivel + "." + campo); }

    boolean haySiguiente(Minion m) { return getConfig().isConfigurationSection("niveles." + (m.nivel + 1)); }

    Material material(Minion m, String campo, Material defecto) {
        ConfigurationSection t = tipo(m.tipo);
        Material r = t == null ? null : Material.matchMaterial(t.getString(campo, ""));
        return r == null ? defecto : r;
    }

    String rellenar(String s, Minion m) {
        ConfigurationSection t = tipo(m.tipo);
        return s.replace("%tipo%", t == null ? m.tipo : t.getString("nombre", m.tipo))
            .replace("%dueno%", m.nombreDueno)
            .replace("%nivel%", String.valueOf(m.nivel))
            .replace("%almacen%", String.valueOf(m.almacen))
            .replace("%capacidad%", String.valueOf(dato(m.nivel, "capacidad")))
            .replace("%coste%", haySiguiente(m) ? String.valueOf(dato(m.nivel + 1, "coste")) : "-");
    }

    void mensaje(CommandSender a, String clave, Minion m, int total) {
        String s = getConfig().getString("mensajes." + clave, clave);
        if (m != null) s = rellenar(s, m);
        a.sendMessage(Texto.de(getConfig().getString("mensajes.prefijo", "") + s.replace("%total%", String.valueOf(total))));
    }

    void sonido(Player p, String clave) {
        String s = getConfig().getString("sonidos." + clave, "");
        if (!s.isEmpty()) p.playSound(p.getLocation(), s, 1f, 1f);
    }

    // ---------- entidades ----------
    Location lugar(Minion m) {
        World w = Bukkit.getWorld(m.mundo);
        return w == null ? null : new Location(w, m.x, m.y, m.z, m.yaw, 0);
    }

    void quitarEntidades(Minion m) {
        if (m.cuerpo != null) m.cuerpo.remove();
        if (m.holograma != null) m.holograma.remove();
        m.cuerpo = null;
        m.holograma = null;
    }

    private ItemStack ropa(Material mat, Color color) {
        ItemStack i = new ItemStack(mat);
        LeatherArmorMeta meta = (LeatherArmorMeta) i.getItemMeta();
        meta.setColor(color);
        i.setItemMeta(meta);
        return i;
    }

    ItemStack cabeza(UUID dueno) {
        ItemStack i = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) i.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(dueno));
        i.setItemMeta(meta);
        return i;
    }

    private Color color(String hex) {
        try { return Color.fromRGB(Integer.parseInt(hex.replace("#", ""), 16)); }
        catch (IllegalArgumentException e) { return Color.WHITE; }
    }

    private void crearEntidades(Minion m, Location l) {
        quitarEntidades(m);
        ConfigurationSection t = tipo(m.tipo);
        Color c = color(t == null ? "#ffffff" : t.getString("color-ropa", "#ffffff"));
        m.cuerpo = l.getWorld().spawn(l, ArmorStand.class, a -> {
            a.setPersistent(false);
            a.setSmall(true); a.setArms(true); a.setBasePlate(false);
            a.setGravity(false); a.setInvulnerable(true);
            a.getPersistentDataContainer().set(claveEntidad, PersistentDataType.STRING, m.id.toString());
            EntityEquipment e = a.getEquipment();
            e.setHelmet(cabeza(m.dueno));
            e.setChestplate(ropa(Material.LEATHER_CHESTPLATE, c));
            e.setLeggings(ropa(Material.LEATHER_LEGGINGS, c));
            e.setBoots(ropa(Material.LEATHER_BOOTS, c));
            e.setItemInMainHand(new ItemStack(material(m, "herramienta", Material.STICK)));
        });
        Location arriba = l.clone().add(0, getConfig().getDouble("holograma.altura", 1.55), 0);
        m.holograma = l.getWorld().spawn(arriba, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(getConfig().getBoolean("holograma.sombra", true));
            d.setSeeThrough(getConfig().getBoolean("holograma.ver-a-traves-de-bloques"));
            d.setDefaultBackground(false);
            int alfa = getConfig().getBoolean("holograma.fondo-transparente", true) ? 0
                : Math.max(0, Math.min(255, getConfig().getInt("holograma.opacidad-fondo", 100)));
            Color f = color(getConfig().getString("holograma.color-fondo", "#000000"));
            d.setBackgroundColor(Color.fromARGB(alfa, f.getRed(), f.getGreen(), f.getBlue()));
        });
        actualizar(m);
    }

    void actualizar(Minion m) {
        if (m.holograma != null)
            m.holograma.text(Texto.de(rellenar(String.join("<newline>", getConfig().getStringList("holograma.lineas")), m)));
    }

    /** Una vez por segundo. Solo trabajan los minions en chunks cargados. */
    private void tick() {
        for (Minion m : minions.values()) {
            Location l = lugar(m);
            if (l == null || !l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) continue;
            if (m.cuerpo == null || !m.cuerpo.isValid() || m.holograma == null || !m.holograma.isValid())
                crearEntidades(m, l);
            ConfigurationSection t = tipo(m.tipo);
            int capacidad = dato(m.nivel, "capacidad");
            if (t == null || m.almacen >= capacidad) continue;
            if (++m.espera < Math.max(1, dato(m.nivel, "segundos"))) continue;
            m.espera = 0;
            m.almacen = Math.min(capacidad, m.almacen + dato(m.nivel, "cantidad"));
            actualizar(m);
            m.cuerpo.setRightArmPose(new org.bukkit.util.EulerAngle(-1.8, 0, 0));
            ArmorStand cuerpo = m.cuerpo;
            getServer().getScheduler().runTaskLater(this, () -> {
                if (cuerpo.isValid()) cuerpo.setRightArmPose(new org.bukkit.util.EulerAngle(-0.3, 0, 0));
            }, 8L);
            String s = t.getString("sonido", "");
            if (!s.isEmpty()) l.getWorld().playSound(l, s, (float) getConfig().getDouble("sonidos.volumen-trabajo", 0.35), 1f);
            if (getConfig().getBoolean("particulas-al-trabajar", true))
                l.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 0.8, 0), 4, 0.3, 0.3, 0.3);
        }
    }

    // ---------- acciones ----------
    ItemStack objetoMinion(String tipo, int nivel) {
        ItemStack i = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = i.getItemMeta();
        String nombre = tipo(tipo).getString("nombre", tipo);
        meta.displayName(Texto.item("<gradient:#fffa74:#fdbe6f>ᴍɪɴɪᴏɴ " + nombre + "</gradient>"));
        meta.lore(List.of(Texto.item("<gray>Nivel: <white>" + nivel), Texto.item("<#a8e6cf>Clic derecho en un bloque para colocarlo")));
        meta.getPersistentDataContainer().set(claveTipo, PersistentDataType.STRING, tipo);
        meta.getPersistentDataContainer().set(claveNivel, PersistentDataType.INTEGER, nivel);
        i.setItemMeta(meta);
        return i;
    }

    int limite(Player p) {
        int r = getConfig().getInt("limite-por-defecto", 3);
        for (int n = 100; n > r; n--) if (p.hasPermission("scminion.limite." + n)) return n;
        return r;
    }

    long cuantos(UUID dueno) { return minions.values().stream().filter(m -> m.dueno.equals(dueno)).count(); }

    boolean puedeUsar(Player p, Minion m) { return m.dueno.equals(p.getUniqueId()) || p.hasPermission("scminion.admin"); }

    /** El minion seleccionado, solo si sigue existiendo, es accesible y está cerca. */
    Minion seleccionado(Player p) {
        UUID id = seleccion.get(p.getUniqueId());
        Minion m = id == null ? null : minions.get(id);
        if (m == null || !puedeUsar(p, m)) return null;
        Location l = lugar(m);
        return l != null && l.getWorld().equals(p.getWorld()) && l.distanceSquared(p.getLocation()) <= 64 ? m : null;
    }

    void accion(Player p, String cual) {
        Minion m = seleccionado(p);
        if (m == null) { mensaje(p, "sin-seleccion", null, 0); return; }
        switch (cual) {
            case "recoger" -> recoger(p, m);
            case "mejorar" -> mejorar(p, m);
            case "retirar" -> retirar(p, m);
            default -> { }
        }
    }

    private void recoger(Player p, Minion m) {
        if (m.almacen <= 0) { mensaje(p, "vacio", m, 0); return; }
        Material mat = material(m, "produce", null);
        if (mat == null) return;
        int antes = m.almacen;
        while (m.almacen > 0) {
            int n = Math.min(m.almacen, mat.getMaxStackSize());
            int sobra = p.getInventory().addItem(new ItemStack(mat, n)).values().stream().mapToInt(ItemStack::getAmount).sum();
            m.almacen -= n - sobra;
            if (sobra > 0) break;
        }
        int total = antes - m.almacen;
        if (total == 0) { mensaje(p, "inventario-lleno", m, 0); sonido(p, "error"); return; }
        actualizar(m);
        guardar();
        mensaje(p, "recogido", m, total);
        sonido(p, "recoger");
    }

    private void mejorar(Player p, Minion m) {
        if (!haySiguiente(m)) { mensaje(p, "nivel-maximo", m, 0); return; }
        if (!Economia.cobrar(p, dato(m.nivel + 1, "coste"), getConfig().getString("moneda-mejoras", "xp"))) {
            mensaje(p, "sin-fondos", m, 0); sonido(p, "error"); return;
        }
        m.nivel++;
        m.espera = 0;
        actualizar(m);
        guardar();
        mensaje(p, "mejorado", m, 0);
        sonido(p, "mejorar");
    }

    private void retirar(Player p, Minion m) {
        if (m.almacen > 0) { mensaje(p, "vacia-primero", m, 0); sonido(p, "error"); return; }
        if (tipo(m.tipo) == null) return;
        if (p.getInventory().firstEmpty() < 0) { mensaje(p, "inventario-lleno", m, 0); sonido(p, "error"); return; }
        if (minions.remove(m.id) == null) return;
        quitarEntidades(m);
        p.getInventory().addItem(objetoMinion(m.tipo, m.nivel));
        guardar();
        p.closeInventory();
        mensaje(p, "retirado", m, 0);
        sonido(p, "retirar");
    }
}
