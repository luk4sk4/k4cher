# Poemas incluidos: para revisar

Los poemas de `app/src/main/res/raw/poemas.json`, que salen como «poema de hoy» en LECTURAS y en la puerta. Todos son de dominio público: autores en español muertos antes de 1946.

Están escritos de memoria, con la ortografía modernizada que usan las ediciones de lectura actuales. Conviene cotejarlos uno a uno con una edición fiable (por ejemplo, la Biblioteca Virtual Miguel de Cervantes) y marcar la casilla. Si un verso no cuadra, se corrige en el JSON; el test `PoemsTest` comprueba que cada título siga en esta lista.

| ✓ | Título | Autor | Libro y año de la edición de referencia |
|---|---|---|---|
| [ ] | Rima XXI («¿Qué es poesía?…») | Gustavo Adolfo Bécquer | *Rimas*, en *Obras* (1871, póstuma) |
| [ ] | Rima XXIII («Por una mirada, un mundo…») | Gustavo Adolfo Bécquer | *Rimas* (1871) |
| [ ] | Rima XXX («Asomaba a sus ojos una lágrima…») | Gustavo Adolfo Bécquer | *Rimas* (1871) |
| [ ] | Rima XXXVIII («Los suspiros son aire…») | Gustavo Adolfo Bécquer | *Rimas* (1871) |
| [ ] | Rima LIII («Volverán las oscuras golondrinas…») | Gustavo Adolfo Bécquer | *Rimas* (1871) |
| [ ] | Caminante, no hay camino (Proverbios y cantares XXIX) | Antonio Machado | *Campos de Castilla* (1912) |
| [ ] | Proverbios y cantares XLIV («Todo pasa y todo queda…») | Antonio Machado | *Campos de Castilla* (1912; ed. ampliada en *Poesías completas*, 1917) |
| [ ] | Anoche cuando dormía | Antonio Machado | *Soledades. Galerías. Otros poemas* (1907) |
| [ ] | Canción de jinete («Córdoba. Lejana y sola.») | Federico García Lorca | *Canciones* (1927) |
| [ ] | La guitarra | Federico García Lorca | *Poema del cante jondo* (1931) |
| [ ] | Lo fatal | Rubén Darío | *Cantos de vida y esperanza* (1905) |
| [ ] | Amor constante más allá de la muerte | Francisco de Quevedo | *El Parnaso español* (1648) |
| [ ] | Soneto V («Escrito está en mi alma vuestro gesto…») | Garcilaso de la Vega | *Las obras de Boscán y algunas de Garcilaso de la Vega* (1543) |

Puntos con variantes conocidas entre ediciones, a mirar con más cuidado:

- **Caminante, no hay camino**: la coma tras «Caminante, no hay camino» del último par de versos y la puntuación de «el camino y nada más».
- **Canción de jinete**: algunas ediciones ponen coma tras «¡Ay» en «¡Ay que la muerte me espera».
- **Amor constante**: «hora a su afán ansioso lisonjera» y «medulas» (sin tilde) siguen la lectura más extendida.
- **Rima LIII**: la puntuación de los puntos suspensivos y «desengáñate».
- **Soneto V**: «escribistes» es la forma antigua, no una errata.
