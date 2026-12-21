# Launcher anti-adicción: diseño

Un fork de **Supernova** (estético, tipo Nova) con encima lo mejor de **Defang**, **BlockIt**, **one sec** y **ScreenZen**, más uso por app, hábitos y notas.

## Referencias

| Referencia | Qué tomamos | Licencia |
|---|---|---|
| [Supernova](https://github.com/tanujnotes/Supernova) | La base entera: cuadrícula, cajón, dock, feed, efecto cristal | AGPL-3.0 |
| [Defang](https://github.com/Scandiking/Defang) | Puerta de intención, temporizador de sesión, enfriamiento, gris por app, notificaciones agrupadas | GPL-3.0: se puede copiar código, porque GPLv3 y AGPLv3 son compatibles |
| BlockIt (cerrada) | Modo foco con "maleta" de apps permitidas, "paracaídas" limitados y racha en forma de "torre" | Solo ideas |
| one sec / ScreenZen (cerradas) | Respiración antes de abrir y espera que crece con cada apertura del día | Solo ideas |

**Consecuencia:** el proyecto es **AGPL-3.0** y su código tiene que ser público.

## Cómo es Supernova por dentro

- Kotlin con Views clásicas (XML, sin Compose), unas 90 000 líneas, minSdk 28 (Android 9) y targetSdk 36.
- Guarda los datos con DataStore y JSON (kotlinx-serialization), sin base de datos.
- **Hay un único punto por el que pasa toda apertura de app:** `LauncherActivity.launchWithAnimation()`. Las fricciones del launcher se enganchan ahí.
- **Ya tiene un feed de tarjetas** (`feed/CardSource.kt`, con fuentes de calendario, contactos y multimedia). El uso, los hábitos y las notas encajan como tarjetas nuevas.
- **Ya declara un `AccessibilityService`** (de momento solo para bloquear la pantalla). Extendiéndolo se ve qué app está delante aunque se abra desde una notificación o desde recientes, que es lo que hacen Defang y BlockIt.
- **Regla del fork:** todo lo nuestro va en un paquete propio (`.../focus/`) y en upstream solo se tocan unas pocas líneas de enganche. Así se pueden seguir trayendo las mejoras de Supernova con `git merge upstream/main`.

## Funciones, por fases

### Fase 1: fricción dentro del launcher (sin permisos especiales)
- **Apps vigiladas:** se marcan con una pulsación larga sobre la app y la opción "Vigilar".
- **Puerta de intención:** pantalla completa con respiración y cuenta atrás, y la pregunta "¿a qué vienes?". "Abrir igualmente" se activa cuando termina la cuenta.
- **Espera creciente:** cada apertura del día alarga la espera (5 s, 10 s, 20 s…).
- **Etiqueta de minutos de hoy** bajo el icono de las apps vigiladas, opcional.

### Fase 2: uso del móvil
- Necesita el permiso `PACKAGE_USAGE_STATS`, que da el propio usuario en ajustes.
- **Tarjeta del feed:** tiempo total de hoy, las 5 apps más usadas y el número de desbloqueos.
- **Pantalla de estadísticas:** gráfico semanal y detalle por app.

### Fase 3: hábitos y notas (tarjetas del feed)
- **Hábitos:** lista corta con un check diario y racha en forma de "torre"; el día sin pasarte del límite de móvil cuenta como un hábito automático.
- **Notas rápidas:** escribir sin salir del inicio, más una lista de notas.

### Fase 4: bloqueo en todo el sistema (accesibilidad y overlay) · hecha
- La puerta de intención también salta al abrir la app desde notificaciones o recientes.
- **Temporizador de sesión:** un overlay con la cuenta atrás y una tarjeta final. Para ampliar hay que esperar 30 s y escribir el motivo, una vez al día.
- **Enfriamiento:** durante X minutos no se puede volver a abrir la app.
- **Modo foco a lo BlockIt:** una duración, una maleta de apps permitidas y un número de paracaídas para salir antes.
- **Horarios:** por ejemplo, bloqueo nocturno.

**Cómo quedó (`k4cher/guard/`):**
- El servicio de accesibilidad de Supernova delega en `GuardService`. Escucha solo `TYPE_WINDOW_STATE_CHANGED` y lee el paquete del evento, sin contenido de ventana. De Defang se toma: ignorar la barra del sistema, los teclados (`InputMethodManager`) y recientes; un pequeño margen para que las ráfagas de eventos no cuenten; ir a inicio con `CATEGORY_HOME`; abrir los ajustes de accesibilidad resaltando la fila (`:settings:fragment_args_key`); y pedir quitar la optimización de batería.
- Todas las decisiones están en Kotlin puro (`GuardPolicy`, `Schedule`), con tests. El launcher y el servicio preguntan lo mismo, y las aperturas se cuentan en un solo sitio: al pasar la puerta.
- La puerta y las tarjetas son actividades (`GateActivity`, `GuardActivity`) en una tarea propia. El temporizador va en un `TYPE_ACCESSIBILITY_OVERLAY`, así que no hace falta el permiso de dibujar encima.
- Nunca se bloquean el teléfono, el marcador de emergencia, la app de SMS por defecto, Ajustes, los diálogos de permisos ni k4cher. Solo se vigilan las apps que tienen icono en la lista de apps.

**Diferencias con el plan:**
- Los paracaídas son una reserva diaria, como en BlockIt (2 al día por defecto, se cambia en ajustes · foco). Cada uno termina el foco o levanta el tramo actual de un horario.
- Los horarios dejan pasar las apps libres: su maleta fija son las libres.
- La sesión corre por reloj aunque salgas de la app. El descanso se cuenta desde el final de la sesión.
- Pantalla dividida y PiP: no se distingue la ventana; la puerta sale a pantalla completa sobre la app enfocada.

### Fase 5: extras
- Gris por app (requiere un permiso dado una vez por adb).
- Notificaciones de las apps vigiladas agrupadas a horas fijas.
- Protección contra desinstalar en modo foco (Device Admin).

## Riesgos

- **Google Play** revisa con lupa el uso de `AccessibilityService`. Para uso propio o en F-Droid no es un problema.
- **Fabricantes como Xiaomi o Samsung** matan los servicios en segundo plano. Hay que pedir quitar la optimización de batería, como hace Defang.
- Si Supernova cambia mucho `LauncherActivity`, puede haber conflictos al hacer merge. Por eso los enganches deben ser mínimos.

## Montaje

- Repo propio en GitHub con `upstream` apuntando a Supernova.
- Un `applicationId` propio, para que conviva instalado con Supernova.
- Compila con el JDK 17 de Microsoft (`C:\Program Files\Microsoft\jdk-17.0.12.7-hotspot`). El `jbr` de la primera instalación de Android Studio está roto.
