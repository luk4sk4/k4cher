# k4cher

#### A calm Android launcher against phone addiction.

k4cher is a fork of [Supernova Launcher](https://github.com/tanujnotes/Supernova). It keeps Supernova's home screen and adds friction where the phone pulls you in. Each app has a censorship level, and the launcher offers something to read before it opens a distracting app. The default look is **CAMPO**: soft colour fields, a serif type and almost no chrome.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/inicio.png" width="200" alt="INICIO page"><br><sub>INICIO</sub></td>
    <td align="center"><img src="docs/screenshots/para-hoy.png" width="200" alt="Para hoy page"><br><sub>para hoy</sub></td>
    <td align="center"><img src="docs/screenshots/calendario.png" width="200" alt="Calendar page"><br><sub>calendario</sub></td>
    <td align="center"><img src="docs/screenshots/lecturas.png" width="200" alt="Readings page"><br><sub>lecturas</sub></td>
    <td align="center"><img src="docs/screenshots/widgets.png" width="200" alt="Widgets page"><br><sub>widgets</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/drawer.png" width="200" alt="App drawer"><br><sub>drawer</sub></td>
    <td align="center"><img src="docs/screenshots/drawer-search.png" width="200" alt="Drawer search"><br><sub>search across everything</sub></td>
    <td align="center"><img src="docs/screenshots/espera.png" width="200" alt="Wait screen"><br><sub>wait screen</sub></td>
    <td align="center"><img src="docs/screenshots/bloqueo.png" width="200" alt="Lock screen"><br><sub>lock screen</sub></td>
    <td align="center"><img src="docs/screenshots/lector.png" width="200" alt="Reader"><br><sub>reader</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/foco.png" width="200" alt="Focus settings"><br><sub>foco</sub></td>
    <td align="center"><img src="docs/screenshots/foco-tarjeta.png" width="200" alt="An app outside the focus"><br><sub>an app outside the focus</sub></td>
    <td align="center"><img src="docs/screenshots/fin-de-sesion.png" width="200" alt="End of a session"><br><sub>end of a session</sub></td>
    <td align="center"><img src="docs/screenshots/uso.png" width="200" alt="Phone use"><br><sub>uso</sub></td>
    <td align="center"><img src="docs/screenshots/entregas.png" width="200" alt="Notification deliveries"><br><sub>deliveries</sub></td>
  </tr>
</table>

### Why

The phone is fastest at the things you regret. k4cher slows those down, keeps the useful things one tap away, and puts reading where the scrolling used to be.

### Censorship levels and the wait screen

Long-press any app (or a whole drawer category) to set its level:

* **Libre**: opens straight away.
* **Media**: always the same short wait.
* **Censurada**: a wait that doubles every time you open it today.

Censored apps look dimmed on the home screen and in the drawer. Opening one shows the **wait screen**. It has a breathing countdown, the time you have already spent there today, and the question *¿a qué vienes?* ("what are you here for?"). It also offers **something better to do instead**: pick up your current reading where you left it, read a short poem, or open one of your free apps. *Mejor no* ("better not") takes you back home. *Abrir* ("open") only unlocks when the countdown ends.

### System-wide blocking & focus

With k4cher's accessibility service on, the wait screen stands in front of a censored or half app **however it is opened**: from a notification, from recents, from a link in another app. The service only reads which app comes to the front (the window-change event's package, as [Defang](https://github.com/Scandiking/Defang) does); it never reads the screen.

* **Sessions**: passing the wait screen asks how long this time (5, 15 or 30 min). A small timer sits in a corner while you are in the app; switching away and back inside the session doesn't ask again.
* **End card**: when the time is up the app closes (what it was playing is paused, given notification access) and home comes back with *se acabó* with how long you have spent there today and the rest that follows. *alargar 5 min* sits under those lines and works once a day per app, after a written reason and a 30-second wait; below, your reading or a poem is offered instead, and *Salir* goes home.
* **Rest**: after a session the app rests for a while (10 min by default); the wait screen shows the minutes left instead of a countdown.
* **Focus** (after BlockIt): pick how long and the *maleta*, the apps you take along. Any other app shows a calm card instead: until when (*16:25 · fin del foco*), why (*YouTube no va en la maleta*), *usar un paracaídas* to end the focus early (a few a day, 2 by default), your reading in its place, and *Salir*.
* **Schedules**: blocks that come back on their own, such as *noche 23:00–07:00* on the days you tick. They let only the free apps through, and a paracaídas lifts tonight's.
* **Never trapped**: the phone, the emergency dialer, the default SMS app, Settings and k4cher itself always open, in focus too.
* **Never silently off**: a failure inside the guard is logged and the service keeps running. If Android still stops the service (it can, when the app's process dies, and then it stays off until switched off and on), INICIO says *bloqueo parado · reactivar* and foco explains how to turn it back on.

**Turning it on**: widgets page › *bloqueo en todo el móvil* (or INICIO › *foco*, or long-press k4cher › *Foco*) › *activar en accesibilidad* › k4cher › on. On Android 13+, if the switch is greyed out ("restricted setting"): Settings › Apps › k4cher › ⋮ › *Allow restricted settings*, then turn it on again. Then tap *no optimizar k4cher* so the phone doesn't stop the service.

### Extras

All three are set up from the widgets page, each in its own sheet, and all three are off until you turn them on.

* **Notification deliveries**: notifications from censored apps wait and arrive together at fixed times (12:00 and 18:00 to start with; add, change or remove times in the sheet). Calls, alarms, reminders, events, navigation, ongoing notifications, k4cher's own and the system's always come through at once. The sheet shows how many are held, the next delivery and which apps they come from, never their content; INICIO shows *N retenidas · 18:00* only while something is held. Turning it on: widgets › *entregas de notificaciones* › *retenerlas · sí*; turning it off lets everything held through at once. It needs notification access (the sheet takes you there if it is missing).
* **Grey per app**: while a censored app is in front the screen turns black and white, and your colour settings come back exactly as they were when you leave it (also after a crash or a restart). *también en apps de nivel medio* extends it to half apps. It needs the accessibility service and one permission that can only be given from a computer, once:

  ```
  adb shell pm grant dev.k4cher android.permission.WRITE_SECURE_SETTINGS
  ```

  (`dev.k4cher.debug` for a debug build; the sheet shows the exact line for your install and copies it.) Then widgets › *gris en apps censuradas* › *gris · sí*.
* **Uninstall protection during focus**: k4cher becomes a device admin with no powers at all; it only makes Android ask to deactivate it before it can be uninstalled or force-stopped. During a focus or a schedule, k4cher covers the device admin screens with its calm card and the sheet will not switch it off; outside them it switches off with one tap, here or in Settings. The phone, the emergency dialer and the rest of Settings stay open. Turning it on: widgets › *proteger contra desinstalar* › *proteger · no → activar* › *Activate*.

### CAMPO, page by page

* **INICIO**: a big clock whose colour warms through the day, your next event, the reading you are on, the focus line, today's phone time (*uso*), a *+ nota* to jot something down without leaving home, and your pinned apps.
* **para hoy**: today's tasks, your habits, your quick notes, a small time plan and a flash card to review.
* **Habits**: up to six, ticked once a day, each streak drawn as a *torre* of stacked blocks. *día sin pasarte* ticks itself at midnight if your censored apps stayed under a daily limit (2 h by default), worked out from the phone's own usage history, so past days count even if k4cher wasn't open. *editar* adds, renames, reorders and removes them.
* **uso**: the phone's use today (total, unlocks, reading vs censored minutes), a 7-day bar chart and the top apps; tap one for its week, its opens per day, its level and its session or rest. Opened from INICIO or by searching *uso*. Needs usage access.
* **calendario**: the week, today's hours and the next few days.
* **lecturas**: your current PDF with its page and progress, Substack posts, a queue of papers, and a poem for the day.
* **widgets**: Android widgets, plus the Centralita pairing, the lock-screen switch and the way to focus and system-wide blocking.
* **Drawer**: swipe up. It has categories you build yourself and an A-Z list. The search box looks through everything at once: apps, the *uso* screen, tasks, notes, readings and the web.
* **Lock screen** (optional, off by default): a CAMPO face shown over the system lock screen. The clock field sits on top as on INICIO, with the date and the notifications as **icons only**, no text; low down, in reach of the thumb, your reading or a poem. Swipe up to unlock. Every action goes through the system unlock first, and an app tapped here still passes through the wait screen.
* **Reader**: a built-in PDF reader that remembers your page.

### Centralita

k4cher can pair with **your Centralita**, a small personal server that keeps tasks, plans and readings in sync. Pairing uses a device key kept in the Android Keystore, and you approve it from the Centralita itself. The address is typed in k4cher's settings and stays on your phone. The contract is in [diseno/centralita-api.md](diseno/centralita-api.md). Without a Centralita everything still works locally.

### Design

* [DISENO.md](DISENO.md): the anti-addiction design and its references (Defang, BlockIt, one sec, ScreenZen).
* [diseno/CAMPO-hitos.md](diseno/CAMPO-hitos.md): the CAMPO milestones.
* [diseno/conceptos/](diseno/conceptos/index.html): the HTML concept mockups that led to CAMPO (open `index.html` in a browser).

### Build

Requires JDK 17 and the Android SDK.

```sh
export JAVA_HOME="/path/to/jdk-17"
./gradlew assembleDebug            # app/build/outputs/apk/debug/
./gradlew installDebug             # installs dev.k4cher.debug on a connected device
./gradlew detekt testDebugUnitTest lintDebug   # the checks every change must pass
```

After installing, set k4cher as the default home app. Notification access is optional. It enables the icons on the lock screen.

---

## Based on Supernova Launcher

k4cher is built on **Supernova Launcher**, an infinitely customizable Android homescreen by [@tanujnotes](https://x.com/tanujnotes). All of Supernova's features are still here.

* Supernova on [F-Droid](https://f-droid.org/packages/com.supernova.launcher) · [GitHub](https://github.com/tanujnotes/Supernova)
* Help translate Supernova: see [TRANSLATING.md](TRANSLATING.md).

### License
* AGPL-3.0, like Supernova.
* See [LICENSE](LICENSE).
* Parts of the system-wide guard (`k4cher/guard/`) and of the notification deliveries (`k4cher/notify/`) follow [Defang](https://github.com/Scandiking/Defang) by Scandiking, licensed GPL-3.0, which can be combined with AGPL-3.0 code: reading the app in front from the window-change event alone, skipping the system bars, keyboards and recents, the settle before a check, going home with `CATEGORY_HOME`, the accessibility settings opened on k4cher's row, the battery-optimisation request, the end-of-session card with its timer and rest, grey per app and notifications held for set times. BlockIt, one sec and ScreenZen are closed apps: only their ideas were taken.

### Supernova developer
* X/Twitter [@tanujnotes](https://x.com/tanujnotes)
* Website [tanujnotes.com](https://tanujnotes.github.io)
