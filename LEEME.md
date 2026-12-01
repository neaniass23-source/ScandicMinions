# ScandicMinions (Paper 26.1.2)

## Conseguir el .jar (sin instalar nada)
1. Crea un repositorio en github.com (puede ser privado).
2. Sube el contenido de esta carpeta (pom.xml tiene que quedar en la raíz).
   La carpeta .github está oculta en algunos ordenadores: si no se sube, en GitHub usa
   "Add file > Create new file", nombre `.github/workflows/compilar.yml`, y pega su contenido.
3. Pestaña Actions > Compilar plugin > Run workflow.
4. Al terminar en verde, descarga "ScandicMinions" (abajo, en Artifacts). Dentro está el .jar.
5. Si sale en rojo, copia el error y pásamelo.

Con JDK 25 y Maven en tu PC también vale: `mvn package`.

## Instalar
Pon el .jar en plugins/ y reinicia. Pruébalo primero en un servidor de pruebas.

## Comandos
- /minion dar <jugador> <minero|granjero|lenador|cazador> [nivel]  (admin)
- /minion recargar  (admin)
- /minion recoger | mejorar | retirar | herramienta | quitar  (sobre el último minion clicado, a 8 bloques o menos)

## DeluxeMenus (opcional; necesita PlaceholderAPI)
1. Copia deluxemenus/minion.yml a plugins/DeluxeMenus/gui_menus/
2. En el config.yml de DeluxeMenus, dentro de gui_menus:
       minion:
         file: minion.yml
3. En ScandicMinions/config.yml pon `modo: deluxemenus`
4. /dm reload y /minion recargar

Para vender minions desde una tienda: `[console] minion dar %player_name% minero 1`
(añade ahí tu requisito y cobro de DeluxeMenus).

Placeholders: %scminion_tipo% dueno nivel almacen capacidad coste total limite

## Versión 2.0
- Dale la herramienta haciendo clic en ella en tu inventario con el menú abierto.
- Minero: pico. Granjero: azada (replanta). Leñador: hacha (solo troncos con hojas naturales).
  Cazador: espada (monstruos, sin jefes). Pescador: caña (necesita agua cerca).
- Mejoras con dinero: necesita Vault y un plugin de economía.
