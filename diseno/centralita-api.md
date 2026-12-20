# k4cher ↔ Centralita: contrato de la API

La dirección de la Centralita no va en el código: el usuario la escribe en los ajustes de k4cher y se guarda solo en su móvil. En este archivo no hay direcciones, tokens ni datos de nadie.

## Autenticación de dispositivo
- **La clave.** k4cher crea un par de claves ECDSA P-256 en el Android Keystore. La clave privada no se puede exportar; la Centralita solo guarda la pública, en formato SPKI DER.
- **La huella** son los 8 primeros bytes de `sha256(SPKI DER)`, en hexadecimal en mayúsculas, agrupados de 4 en 4 cifras: `4F2A · 9C71 · B03E · 77D5`.
- **Las cabeceras** de cada petición firmada:
  - `X-K4-Device`: el id del dispositivo;
  - `X-K4-Time`: la hora en milisegundos Unix;
  - `X-K4-Nonce`: 16 bytes aleatorios en base64url;
  - `X-K4-Signature`: la firma SHA256withECDSA en DER y base64url.
- **El texto firmado**:

  ```
  METHOD\nPATH_CON_QUERY\nTIME\nNONCE\nSHA256_HEX_DEL_CUERPO
  ```

  Un cuerpo vacío cuenta como cadena vacía, y su SHA-256 es el de "".
- **Lo que comprueba el servidor:**
  - que |ahora − TIME| ≤ 300 s;
  - que el nonce no se haya visto en los últimos 10 min;
  - que el dispositivo esté aprobado y no revocado;
  - que la firma sea válida.

  Si algo falla, responde 401 sin dar detalles.

## Emparejado (sin firma)
- `POST /api/k4cher/pair` con `{"device_name": str, "public_key": base64(SPKI DER)}` → `{"device_id", "fingerprint", "status": "pending"}`.
  - La Centralita manda por Telegram al usuario permitido: «Un dispositivo quiere conectarse: <nombre> · huella <huella>», con los botones Aceptar y Rechazar.
  - Como mucho 3 emparejados pendientes a la vez; cada uno caduca a los 10 min.
- `GET /api/k4cher/pair/{device_id}` → `{"status": "pending" | "approved" | "rejected" | "expired"}`. Solo devuelve el estado.
- **Desde Telegram:**
  - `/dispositivos` lista los dispositivos con su huella y su último uso;
  - la revocación se hace con un botón o un comando.

## Datos (con firma)
- `GET /api/k4cher/today` → `{"tasks": [Task], "plan": [{"time": "HH:MM", "title": str}], "card": {"id", "front", "back"} | null}`.
- `Task` = `{"id": str, "title": str, "date": "AAAA-MM-DD", "time": "HH:MM" | null, "done": bool, "updated_at": ms}`.
  - El `id` es estable y se guarda en la bóveda.
  - Si un cambio viene de los dos lados, gana el `updated_at` más reciente.
- `POST /api/k4cher/tasks` con un `Task` sin `id`, o con el `id` local del móvil → el `Task` guardado con su `id` de la bóveda.
- `PATCH /api/k4cher/tasks/{id}` con los campos parciales y `updated_at` → el `Task`.
- `DELETE /api/k4cher/tasks/{id}` → 204.
- `POST /api/k4cher/card/{id}/answer` con `{"grade": "again" | "hard" | "good" | "easy"}` → 204.
- `POST /api/k4cher/summary` → 204, apuntado en la nota del diario de ese día. El cuerpo:

  ```json
  {
    "date": "AAAA-MM-DD",
    "screen_minutes": 0,
    "reading_minutes": 0,
    "apps": [{"name": "Instagram", "minutes": 72, "opens": 7}]
  }
  ```

  Solo lleva totales del día: ni la hora de cada apertura ni lo que se escribe en «¿a qué vienes?».

## Transporte
Por Tailscale, que ya cifra el tráfico. Cloudflare Access pide iniciar sesión en el navegador y no sirve para una app nativa.
