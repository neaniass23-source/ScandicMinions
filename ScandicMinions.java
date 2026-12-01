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
    Trabajo trabajo;

    @Override public void onEnable() {
        saveDefaultConfig();
        if (!actualizarConfig()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        claveTipo = new NamespacedKey(this, "tipo");
        claveNivel = new NamespacedKey(this, "nivel");
        claveEntidad = new NamespacedKey(this, "minion");
        if (!cargar()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        trabajo = new Trabajo(this);
        getServer().getPluginManager().registerEvents(trabajo, this);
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

    /** Si el config.yml es de la versión 1.0, guarda una copia y pone el nuevo. */
    private boolean actualizarConfig() {
        File actual = new File(getDataFolder(), "config.yml");
        if (YamlConfiguration.loadConfiguration(actual).getInt("version-config", 1) >= 2) return true;
        try {
            Files.move(actual.toPath(), new File(getDataFolder(), "config-antiguo.yml").toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            getLogger().severe("No se pudo actualizar config.yml: " + e);
            return false;
        }
        saveDefaultConfig();
        reloadConfig();
        return true;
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
                    m.getInt("nivel", 1));
                mn.herramienta = m.getItemStack("herramienta");
                List<?> lista = m.getList("objetos");
                if (lista != null) for (Object o : lista) {
                    if (!(o instanceof ItemStack item)) throw new IllegalStateException("Objeto ilegible en " + k);
                    mn.objetos.add(item);
                }
                // Datos de la versión 1.0: el almacén era solo un número.
                int antiguo = m.getInt("almacen");
                Material producto = switch (mn.tipo) {
                    case "minero" -> Material.COBBLESTONE;
                    case "granjero" -> Material.WHEAT;
                    case "lenador" -> Material.OAK_LOG;
                    case "cazador" -> Material.ROTTEN_FLESH;
                    default -> null;
                };
                while (antiguo > 0 && producto != null) {
                    int n = Math.min(64, antiguo);
                    mn.meter(new ItemStack(producto, n));
                    antiguo -= n;
                }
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
            s.set("nivel", m.nivel); s.set("herramienta", m.herramienta); s.set("objetos", m.objetos);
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
            .replace("%almacen%", String.valueOf(m.total()))
            .replace("%estado%", m.estado)
            .replace("%herramienta%", m.herramienta == null ? "Ninguna" : bonito(m.herramienta.getType()))
            .replace("%capacidad%", String.valueOf(dato(m.nivel, "capacidad")))
            .replace("%coste%", haySiguiente(m) ? String.valueOf(dato(m.nivel + 1, "coste")) : "-");
    }

    static String bonito(Material m) {
        return switch (m.name().substring(m.name().lastIndexOf('_') + 1)) {
            case "PICKAXE" -> "Pico";
            case "AXE" -> "Hacha";
            case "SWORD" -> "Espada";
            case "HOE" -> "Azada";
            case "ROD" -> "Caña";
            default -> m.name();
        };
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
            e.setItemInMainHand(m.herramienta == null ? null : m.herramienta.clone());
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

    /** Una vez por segundo. Solo con el chunk cargado. */
    private void tick() {
        for (Minion m : List.copyOf(minions.values())) {
            Location l = lugar(m);
            if (l == null || !l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) continue;
            if (m.cuerpo == null || !m.cuerpo.isValid() || m.holograma == null || !m.holograma.isValid())
                crearEntidades(m, l);
            try {
                trabajo.avanzar(m, l);
            } catch (RuntimeException e) {
                getLogger().warning("Error en el minion " + m.id + ": " + e);
            }
            actualizar(m);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu) {
                Minion m = minions.get(menu.minion);
                if (m == null) p.closeInventory(); else menu.pintar(this, m);
            }
        }
    }

    void animar(Minion m, Location l) {
        ArmorStand cuerpo = m.cuerpo;
        cuerpo.setRightArmPose(new org.bukkit.util.EulerAngle(-1.8, 0, 0));
        getServer().getScheduler().runTaskLater(this, () -> {
            if (cuerpo.isValid()) cuerpo.setRightArmPose(new org.bukkit.util.EulerAngle(-0.3, 0, 0));
        }, 8L);
        ConfigurationSection t = tipo(m.tipo);
        String s = t == null ? "" : t.getString("sonido", "");
        if (!s.isEmpty()) l.getWorld().playSound(l, s, (float) getConfig().getDouble("sonidos.volumen-trabajo", 0.35), 1f);
        if (getConfig().getBoolean("particulas-al-trabajar", true))
            l.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 0.8, 0), 4, 0.3, 0.3, 0.3);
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
            case "herramienta" -> darHerramienta(p, m, p.getInventory().getHeldItemSlot());
            case "quitar" -> quitarHerramienta(p, m);
            default -> { }
        }
    }

    private void recoger(Player p, Minion m) {
        if (m.objetos.isEmpty()) { mensaje(p, "vacio", m, 0); return; }
        int antes = m.total();
        for (Iterator<ItemStack> it = m.objetos.iterator(); it.hasNext(); ) {
            ItemStack o = it.next();
            int sobra = p.getInventory().addItem(o.clone()).values().stream().mapToInt(ItemStack::getAmount).sum();
            if (sobra == 0) it.remove(); else o.setAmount(sobra);
        }
        int total = antes - m.total();
        if (total == 0) { mensaje(p, "inventario-lleno", m, 0); sonido(p, "error"); return; }
        actualizar(m);
        guardar();
        mensaje(p, "recogido", m, total);
        sonido(p, "recoger");
    }

    boolean sirve(Minion m, ItemStack item) {
        ConfigurationSection t = tipo(m.tipo);
        if (t == null || item == null || item.getType().isAir() || item.getAmount() != 1) return false;
        String sufijo = t.getString("acepta", "");
        return !sufijo.isEmpty() && (item.getType().name().equals(sufijo) || item.getType().name().endsWith("_" + sufijo));
    }

    /** Pasa la herramienta de una casilla del inventario al minion (cambia la anterior). */
    void darHerramienta(Player p, Minion m, int casilla) {
        ItemStack nueva = p.getInventory().getItem(casilla);
        if (!sirve(m, nueva)) { mensaje(p, "herramienta-no-valida", m, 0); sonido(p, "error"); return; }
        // Solo el dueño: así nadie mete objetos suyos en un minion ajeno por error.
        if (!m.dueno.equals(p.getUniqueId())) { mensaje(p, "no-es-tuyo", m, 0); return; }
        p.getInventory().setItem(casilla, m.herramienta);
        m.herramienta = nueva.clone();
        cambioHerramienta(p, m, "herramienta-puesta");
    }

    private void quitarHerramienta(Player p, Minion m) {
        if (m.herramienta == null) return;
        if (p.getInventory().firstEmpty() < 0) { mensaje(p, "inventario-lleno", m, 0); sonido(p, "error"); return; }
        ItemStack vieja = m.herramienta;
        m.herramienta = null;
        p.getInventory().addItem(vieja);
        cambioHerramienta(p, m, "herramienta-quitada");
    }

    private void cambioHerramienta(Player p, Minion m, String mensaje) {
        m.espera = 0;
        if (m.cuerpo != null) m.cuerpo.getEquipment().setItemInMainHand(m.herramienta == null ? null : m.herramienta.clone());
        actualizar(m);
        guardar();
        mensaje(p, mensaje, m, 0);
        sonido(p, "recoger");
    }

    private void mejorar(Player p, Minion m) {
        if (!haySiguiente(m)) { mensaje(p, "nivel-maximo", m, 0); return; }
        if (!Economia.cobrar(p, dato(m.nivel + 1, "coste"), getConfig().getString("moneda-mejoras", "vault"))) {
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
        if (!m.objetos.isEmpty() || m.herramienta != null) { mensaje(p, "vacia-primero", m, 0); sonido(p, "error"); return; }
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
