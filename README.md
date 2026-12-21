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
</table>

### Why

The phone is fastest at the things you regret. k4cher slows those down, keeps the useful things one tap away, and puts reading where the scrolling used to be.

### Censorship levels and the wait screen

Long-press any app (or a whole drawer category) to set its level:

* **Libre**: opens straight away.
* **Media**: always the same short wait.
* **Censurada**: a wait that doubles every time you open it today.

Censored apps look dimmed on the home screen and in the drawer. Opening one shows the **wait screen**. It has a breathing countdown, the time you have already spent there today, and the question *¿a qué vienes?* ("what are you here for?"). It also offers **something better to do instead**: pick up your current reading where you left it, read a short poem, or open one of your free apps. *Mejor no* ("better not") takes you back home. *Abrir* ("open") only unlocks when the countdown ends.

### CAMPO, page by page

* **INICIO**: a big clock whose colour warms through the day, your next event, the reading you are on, and your pinned apps.
* **para hoy**: today's tasks, a small time plan and a flash card to review.
* **calendario**: the week, today's hours and the next few days.
* **lecturas**: your current PDF with its page and progress, Substack posts, a queue of papers, and a poem for the day.
* **widgets**: Android widgets, plus the Centralita pairing and the lock-screen switch.
* **Drawer**: swipe up. It has categories you build yourself and an A-Z list. The search box looks through everything at once: apps, tasks, readings and the web.
* **Lock screen** (optional, off by default): a CAMPO face shown over the system lock screen. It has the clock, the date and the notifications as **icons only**, with no text. It also gives quick access to your reading or a poem. Swipe up to unlock. Every action goes through the system unlock first, and an app tapped here still passes through the wait screen.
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

### Supernova developer
* X/Twitter [@tanujnotes](https://x.com/tanujnotes)
* Website [tanujnotes.com](https://tanujnotes.github.io)
