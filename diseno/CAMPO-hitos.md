# CAMPO · Pila: plan de construcción

Diseño de referencia: `diseno/conceptos/campo-pila.html` (páginas, cajón, espera) y `campo-sistema.html` (panel de bajada y emparejado).

Regla de arquitectura: la lógica vive en `k4cher/campo/`; en los archivos de Supernova (`LauncherActivity`, layouts) solo van enganches pequeños. El escritorio de Supernova (`workspacePager`) se queda intacto, oculto mientras CAMPO está activo, para que fusionar cambios de upstream siga siendo barato.

## Hito 1 · base, inicio y espera
- Lenguaje visual: paleta CAMPO, serif del sistema y un `FieldDrawable` (campo de color con bordes difuminados, `BlurMaskFilter`, acelerado por hardware desde API 28).
- Inicio:
  - un campo con el reloj y la fecha que se calienta del azul al óxido según el tiempo de hoy en apps censuradas;
  - el próximo evento del calendario;
  - una línea de música (`MediaCardSource`);
  - 10 apps fijadas en dos columnas, con icono blanco de línea y nombre. Las de nivel medio y las censuradas salen atenuadas.
- Fijar y quitar apps del inicio desde su menú. Al principio se toman las del escritorio y el dock de Supernova.
- Gestos: hacia arriba, el cajón actual; hacia abajo, el panel del sistema (de momento).
- La pantalla de espera con el estilo CAMPO.

## Hito 2 · páginas
- Un `ViewPager2` horizontal: calendario ← para hoy ← inicio → lecturas → widgets.
- Hay que quitar el tirón del feed desde el borde izquierdo, que choca con el calendario.
- Calendario: hoy como franjas por hora, con la línea del ahora, más los próximos días.
- Para hoy: tareas locales que se pueden añadir, editar y marcar.
- Widgets: reutilizar `WidgetController`.

## Hito 3 · lectura
- Libros y papers del móvil (selector de archivos de Android).
- Poemas de dominio público incluidos en la app.
- Substack por RSS, lo que exige el permiso de internet: decisión explícita.
- Leer enfría el campo; la espera ofrece leer.

## Hito 4 · cajón y panel
- El cajón con el estilo CAMPO, con búsqueda en apps, tareas, lecturas y contactos.
- Panel propio al deslizar hacia abajo: interruptores, brillo, volumen y notificaciones agrupadas.

## Hito 5 · Centralita
- Emparejado con una clave del Android Keystore, la huella confirmada por Telegram y peticiones firmadas.
- Tareas, plan y tarjetas sincronizadas.
- Hay que tocar también la Centralita.
