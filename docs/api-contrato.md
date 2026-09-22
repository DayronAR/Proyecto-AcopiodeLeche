# Contrato API de sincronización móvil — `/api/v1`

Esta API es la superficie **nueva y versionada** para la sincronización offline-first de la app
móvil (Kotlin Multiplatform, repo `acopio-repo`). **Coexiste** con `/api/proveedores` (sin
versión, piloto de sincronización unidireccional Proveedor/Entrega) — no lo reemplaza en esta
fase. Fases cubiertas por este documento: **autenticación** y **bajada incremental**. La subida
(push de entregas/análisis capturados en campo) es una fase posterior.

## Convenciones generales

- Prefijo de todas las rutas: `/api/v1`.
- `Content-Type: application/json` y `Accept: application/json` en toda petición con body.
- JSON en `snake_case`, igual que el resto de la app (`ProveedorResource`, etc.).
- **Fechas y horas**: ISO-8601 **con offset de zona horaria**, siempre `America/Lima`
  (`-05:00`, Perú no observa horario de verano). Formato `Y-m-d\TH:i:sP`, ejemplo:
  `"2026-09-22T14:30:00-05:00"`. Esto es una decisión deliberada, distinta de
  `/api/proveedores` (que manda ISO-8601 **sin** offset) — ver nota en el diagnóstico previo.
- **Fechas sin hora** (columnas `date`, como `rutas_acopio.fecha` o
  `precios_temporada.fecha_inicio/fecha_fin`): `Y-m-d`, ejemplo `"2026-09-22"`.
- **Montos, cantidades y coordenadas** (toda columna `decimal` en BD): se serializan como
  **string decimal**, nunca como `number`/float — evita pérdida de precisión y parsing distinto
  entre plataformas. Aplica a `precio_por_litro`, `capacidad_litros_dia`,
  `capacidad_tanque_litros`, `volumen_descargado_litros`, `rango_min`, `rango_max`, `latitud`,
  `longitud`. Los enteros (`numero_vacas`, `orden`) sí van como `number` JSON normal.
- Todos los endpoints de `/api/v1/sync/*` requieren `Authorization: Bearer <token>` (Sanctum).
  Sin token válido → `401`.
- Todas las respuestas de error usan el envelope estándar de Laravel:
  `{"message": "..."}` (aborts/excepciones) o `{"message": "...", "errors": {...}}`
  (`FormRequest`/`ValidationException`). Códigos extra específicos de un endpoint (como
  `minutos_restantes`) se documentan en cada caso.

## Catálogo de enums usados en las respuestas

| Enum | Valores |
|---|---|
| `rol` | `ACOPIADOR`, `ADMINISTRADOR`, `ENCARGADO_PAGOS`, `PRODUCTOR_LACTEOS`, `PRODUCTOR` |
| `sector` | `"Sector Norte"`, `"Sector Sur"`, `"Sector Este"`, `"Sector Oeste"` |
| `calificacion` (proveedor) | `A`, `B`, `C` |
| `tipo_centro` | `CENTRO_SECTOR`, `PLANTA_PRINCIPAL` |
| `estado` (ruta) | `EN_CURSO`, `FINALIZADA` |
| `estado_parada` | `PENDIENTE`, `VISITADO`, `OMITIDO` |
| `parametro` (rango de calidad) | `DENSIDAD`, `GRASA`, `PROTEINA`, `LACTOSA`, `TEMPERATURA`, `PH` |

---

## Fase 2 — Autenticación

### `POST /api/v1/auth/login`

Reutiliza el caso de uso `App\Application\Auth\IniciarSesion` (bloqueo por intentos incluido, RF-01)
tal cual lo usa `Livewire\Auth\Login`. **Sin restricción por rol**: los 5 roles de `RolUsuario`
pueden autenticarse (confirmado: la app móvil real ya tiene pantalla propia para cada uno de los
5 roles — `AcopioLecheNavHost.kt` — con login 100% local hoy; este endpoint es lo que le permitirá
pasar a login remoto sin cambiar esa lista). **Esto reemplaza el "Otros roles → 403" del encargo
original**, según lo confirmado.

Sujeto a throttle por IP (ver abajo) además del bloqueo por cuenta (3 intentos fallidos → 10 min).

**Headers**
```
Content-Type: application/json
Accept: application/json
```

**Body**
```json
{
  "usuario": "jacopiador1",
  "contrasena": "clave-secreta",
  "dispositivo": "Pixel 7 Pro - Android 14"
}
```

| Campo | Tipo | Notas |
|---|---|---|
| `usuario` | string, requerido | Coincide con `users.nombre_usuario`. |
| `contrasena` | string, requerido | Texto plano, viaja solo por HTTPS en producción. |
| `dispositivo` | string, requerido, max 255 | Nombre del token Sanctum (`personal_access_tokens.name`); permite identificar y revocar sesiones por dispositivo desde el panel admin a futuro. |

**Respuesta `200 OK`** (credenciales correctas)
```json
{
  "token": "1|k3jH9s7dQeYxN2pR8mVzT4wA6bC1eFgH0iJkLmNoPqRs",
  "token_type": "Bearer",
  "usuario": {
    "id": "0f2a5e34-8c1b-4b7a-9e2d-1a3f5c7b9d0e",
    "nombre_usuario": "jacopiador1",
    "nombre_completo": "Juan Pérez Quispe",
    "rol": "ACOPIADOR",
    "acopiador_id": "3b1e7f2a-6d4c-4a9b-8e1f-2c5d7a9b3e0f",
    "centro_acopio_id": "9a8b7c6d-5e4f-3a2b-1c0d-9e8f7a6b5c4d",
    "proveedor_id": null
  }
}
```

`usuario.centro_acopio_id` se resuelve vía `acopiador_id → acopiadores.centro_acopio_id` (nulo si
`acopiador_id` es nulo). Se incluye porque el modelo Kotlin actual (`SesionActiva.centroAcopioId`)
todavía no se actualizó al esquema nuevo del backend (ficha `acopiadores` separada) — ver nota de
Fase 0. `acopiador_id` también viaja para cuando el cliente se actualice.

Para un usuario `PRODUCTOR`, `proveedor_id` viene con valor y `acopiador_id`/`centro_acopio_id`
son `null`; para `ADMINISTRADOR`, `ENCARGADO_PAGOS` y `PRODUCTOR_LACTEOS`, los tres campos
(`acopiador_id`, `centro_acopio_id`, `proveedor_id`) son `null`.

**Errores**

| Código | Cuándo | Body ejemplo |
|---|---|---|
| `401` | Usuario no existe o contraseña incorrecta (`CredencialesInvalidas` — nunca se distingue cuál falló, por seguridad) | `{"message": "Usuario o contraseña incorrectos."}` |
| `423` | Cuenta bloqueada por 3+ intentos fallidos consecutivos (`CuentaBloqueada`) | `{"message": "Cuenta bloqueada por intentos fallidos. Intenta de nuevo en 8 minuto(s).", "minutos_restantes": 8}` |
| `422` | Falta `usuario`, `contrasena` o `dispositivo`, o exceden `max:255` | `{"message": "The usuario field is required. (and 1 more error)", "errors": {"usuario": ["The usuario field is required."], "contrasena": ["The contrasena field is required."]}}` |
| `429` | Se superó el límite de intentos por IP (ver throttle abajo) | `{"message": "Too Many Attempts."}` (header `Retry-After` en segundos) |

**Throttle por IP**: `RateLimiter::for('auth-login', ...)` — 10 peticiones/minuto por IP,
independiente del bloqueo por cuenta (que es 3 intentos/10 min por **usuario**, ya existente en
`PoliticaBloqueoLogin`). Middleware `throttle:auth-login` solo en esta ruta.

---

### `POST /api/v1/auth/logout`

Revoca **únicamente el token con el que se autenticó la petición** (no todos los dispositivos del
usuario — cerrar sesión en el celular no debe desconectar el panel admin en otra sesión).

**Headers**
```
Authorization: Bearer 1|k3jH9s7dQeYxN2pR8mVzT4wA6bC1eFgH0iJkLmNoPqRs
Accept: application/json
```

**Body**: ninguno.

**Respuesta `200 OK`**
```json
{
  "message": "Sesión cerrada."
}
```

**Errores**

| Código | Cuándo | Body ejemplo |
|---|---|---|
| `401` | Sin header `Authorization` o token inválido/revocado | `{"message": "Unauthenticated."}` |

---

## Fase 3 — Bajada incremental

### `GET /api/v1/sync/bajada`

**Solo rol `ACOPIADOR`** — los demás roles reciben `403` en esta fase (el alcance del encargo es
"rutas asignadas al acopiador autenticado"; la bajada de datos para los otros roles es una fase
futura, fuera de este documento).

**Headers**
```
Authorization: Bearer 1|k3jH9s7dQeYxN2pR8mVzT4wA6bC1eFgH0iJkLmNoPqRs
Accept: application/json
```

**Query params**

| Param | Tipo | Requerido | Notas |
|---|---|---|---|
| `desde` | string ISO-8601 con offset | No | Ausente → primera sincronización: se devuelve todo lo vigente. Presente → solo lo creado/modificado/dado de baja desde ese instante **inclusive** (ver nota de "mismo segundo" abajo). Formato inválido → `422`. |

**Aislamiento de datos (por diseño, ver Fase 0)**

- `rutas` y `proveedores`: **estrictamente scoped al `acopiador_id` del usuario autenticado**.
  Un acopiador nunca recibe rutas ni proveedores de otro. `proveedores` se limita al conjunto de
  proveedores que aparecen (o aparecieron) en alguna parada de alguna ruta de ese acopiador —
  nunca el padrón completo.
- `centros_acopio`, `precios_temporada`, `rangos_calidad`: **catálogos globales**, no atados a un
  acopiador (precio y rangos de calidad son política de toda la operación, no de una ruta
  particular; centros de acopio es una tabla pequeña de referencia — 3 centros de sector + 1
  planta principal). Se envían completos o incrementales por igual a cualquier acopiador
  autenticado, sin filtrar por su `acopiador_id`.

**Qué se considera "vigente" quiere decir esto en una primera sincronización (`desde` ausente)**

| Entidad | Regla de "vigente" |
|---|---|
| `rutas` | Todas las rutas del acopiador con `estado = EN_CURSO`. Las `FINALIZADA` de antes de este corte no se reenvían completas en frío — el histórico no es el propósito de esta bajada operativa. |
| `proveedores` | Todos los que aparecen en las paradas de las rutas devueltas arriba, **incluyendo los `activo:false`** (no se omiten — RN-11/12 los conserva en historial). |
| `centros_acopio`, `precios_temporada`, `rangos_calidad` | Catálogo completo. |

En sincronizaciones incrementales (`desde` presente), cada entidad se filtra por
`actualizado_en >= desde` dentro de su alcance (ver "mismo segundo" abajo) — así, una ruta que
sigue `EN_CURSO` sin cambios no se reenvía, pero si uno de sus proveedores cambió de teléfono sí
se detecta y se reenvía ese proveedor aunque la ruta en sí no haya cambiado.

**Detección de cambios en `rutas`**: por cómo `RutaAcopioRepositorioEloquent::guardar()` persiste
hoy (reemplaza todas las paradas en cada guardado, pero solo toca `rutas_acopio.updated_at` si
algún campo propio de la ruta cambió), una ruta se considera modificada si
`rutas_acopio.updated_at >= desde` **O** cualquiera de sus paradas tiene `updated_at >= desde`
(cubre el caso de que solo se hayan tocado las paradas). El caso límite de una ruta que pierde su
**última** parada sin que ningún campo propio cambie (ruta se queda con 0 paradas) no lo cubre
ninguna comparación de timestamps — se resuelve en la implementación forzando un `touch()` de la
ruta dentro de `RutaAcopioRepositorioEloquent::guardar()` en cada llamada, no solo cuando hay
campos dirty.

**"Mismo segundo" / sin pérdida de registros**: la comparación es `>= desde` (inclusive), no
`> desde`. `servidor_hasta` se captura **antes** de ejecutar cualquier consulta, así que un
registro modificado durante la ventana de esta misma petición simplemente calificará (con
`updated_at >= ese servidor_hasta`) en la **siguiente** sincronización — nunca se pierde. El costo
es que un registro puede llegar duplicado (mismo dato, sin cambios reales) en dos sincronizaciones
consecutivas cuando su cambio cayó justo en el segundo de corte; aplicarlo dos veces es inofensivo
(reemplazo idempotente por id).

**Baja lógica por entidad** (marcado como `activo: false`, nunca omitido):

| Entidad | Cómo se deriva `activo` |
|---|---|
| `proveedores` | `activo_negocio (RN-11/12) Y NO eliminado (soft delete de /api/proveedores)` — si cualquiera de los dos dice "de baja", `activo` sale `false`. Un cliente de la app móvil no necesita saber cuál de los dos motivos fue. |
| `centros_acopio` | La columna `activo` directamente. |
| `rutas` | **No aplica** — no existe concepto de baja para una ruta, solo `estado` (`EN_CURSO`/`FINALIZADA`), que ya viaja en el JSON. No se incluye un campo `activo` en `rutas`. |
| `precios_temporada`, `rangos_calidad` | **No aplica** — no existe baja lógica en el dominio actual (nunca se desactivan ni se borran, solo se editan in-place). No se incluye un campo `activo`. |

**Respuesta `200 OK`**

```json
{
  "servidor_hasta": "2026-09-22T14:30:00-05:00",
  "rutas": [
    {
      "id": "6f1a2b3c-4d5e-4f60-9a1b-2c3d4e5f6071",
      "nombre": "Ruta Huata Centro - Mañana",
      "acopiador_id": "3b1e7f2a-6d4c-4a9b-8e1f-2c5d7a9b3e0f",
      "centro_sector_id": "9a8b7c6d-5e4f-3a2b-1c0d-9e8f7a6b5c4d",
      "fecha": "2026-09-22",
      "estado": "EN_CURSO",
      "volumen_descargado_litros": null,
      "fecha_hora_cierre": null,
      "actualizado_en": "2026-09-22T06:15:00-05:00",
      "paradas": [
        {
          "id": "1c2d3e4f-5061-4728-99aa-bbccddeeff00",
          "orden": 1,
          "proveedor_id": "d4e5f6a7-b8c9-4d0e-91f2-a3b4c5d6e7f8",
          "estado_parada": "PENDIENTE",
          "ubicacion": {
            "id": "e5f6a7b8-c9d0-4e1f-a2b3-c4d5e6f7a8b9",
            "nombre": "Establo principal",
            "latitud": "-15.842300",
            "longitud": "-70.021500",
            "referencia": "Frente a la escuela primaria"
          }
        }
      ]
    }
  ],
  "proveedores": [
    {
      "id": "d4e5f6a7-b8c9-4d0e-91f2-a3b4c5d6e7f8",
      "nombre": "Rosa Quispe Mamani",
      "documento": "41028573",
      "telefono": "951034221",
      "sector": "Sector Norte",
      "entrega_directa_en_planta": false,
      "numero_vacas": 9,
      "calificacion": "A",
      "activo": true,
      "actualizado_en": "2026-09-10T08:30:00-05:00"
    }
  ],
  "centros_acopio": [
    {
      "id": "9a8b7c6d-5e4f-3a2b-1c0d-9e8f7a6b5c4d",
      "nombre": "Huata Centro",
      "ubicacion": "Plaza principal de Huata",
      "latitud": "-15.840000",
      "longitud": "-70.020000",
      "capacidad_litros_dia": "5000.00",
      "capacidad_tanque_litros": "2000.00",
      "tipo_centro": "CENTRO_SECTOR",
      "activo": true,
      "actualizado_en": "2026-09-14T08:00:00-05:00"
    }
  ],
  "precios_temporada": [
    {
      "id": "7b8c9d0e-1f2a-4b3c-8d9e-0f1a2b3c4d5e",
      "nombre_temporada": "Temporada seca 2026",
      "fecha_inicio": "2026-05-01",
      "fecha_fin": "2026-10-31",
      "precio_por_litro": "1.350",
      "actualizado_en": "2026-04-28T09:00:00-05:00"
    }
  ],
  "rangos_calidad": [
    {
      "id": "2c3d4e5f-6071-4839-9a0b-1c2d3e4f5061",
      "parametro": "DENSIDAD",
      "rango_min": "1.028",
      "rango_max": "1.034",
      "actualizado_en": "2026-01-15T10:00:00-05:00"
    }
  ]
}
```

Cuando una parada no tiene `ubicacion_proveedor_id` (rutas creadas antes de la Fase 3 del backend
original), `"ubicacion": null`.

**Errores**

| Código | Cuándo | Body ejemplo |
|---|---|---|
| `401` | Sin token válido | `{"message": "Unauthenticated."}` |
| `403` | Usuario autenticado no tiene rol `ACOPIADOR` | `{"message": "Este endpoint solo está disponible para el rol ACOPIADOR."}` |
| `422` | `desde` presente pero no es un ISO-8601 válido | `{"message": "The desde field must be a valid date.", "errors": {"desde": ["The desde field must be a valid date."]}}` |

---

## Decisiones confirmadas (aprobadas antes de programar)

1. Bloqueo por cuenta → `423 Locked` (distinto de `401`).
2. `rutas` en frío (sin `desde`) = solo `EN_CURSO`.
3. `touch()` forzado en `RutaAcopioRepositorioEloquent::guardar()` — implementado.
4. `centros_acopio`/`precios_temporada`/`rangos_calidad` son catálogos globales, no filtrados
   por acopiador.

Implementado: Fase 2 (autenticación) y Fase 3 (bajada incremental). Tests:
`tests/Feature/Api/V1/AuthApiTest.php` (14) y `tests/Feature/Api/V1/SyncBajadaApiTest.php` (12).

---

## Verificación manual (curl)

Requiere el servidor local corriendo:

```bash
php artisan serve
# escucha en http://127.0.0.1:8000 por defecto
```

Y al menos un usuario `ACOPIADOR` en la base para probar `/sync/bajada` (el comando
`usuarios:crear-admin-prueba` del repo solo crea un `ADMINISTRADOR`, que no sirve para ese
endpoint). Créalo con tinker:

```bash
php artisan tinker --execute '
$centro = App\Infrastructure\Persistence\Eloquent\CentroAcopio::factory()->create(["nombre" => "Huata Centro"]);
$acopiador = App\Infrastructure\Persistence\Eloquent\Acopiador::factory()->create(["centro_acopio_id" => $centro->id]);
App\Infrastructure\Persistence\Eloquent\Usuario::factory()->acopiador($acopiador)->create([
    "nombre_usuario" => "acopiador1",
    "password" => "clave-secreta",
    "nombre_completo" => "Acopiador de Prueba",
]);
echo "listo\n";
'
```

### 1. Login correcto

```bash
curl -i -X POST http://127.0.0.1:8000/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -H "Accept: application/json" \
  -d '{"usuario":"acopiador1","contrasena":"clave-secreta","dispositivo":"curl-test"}'
```
Esperado: `200`, body con `token`, `token_type`, `usuario.rol = "ACOPIADOR"`. Guarda el token:

```bash
TOKEN=$(curl -s -X POST http://127.0.0.1:8000/api/v1/auth/login \
  -H "Content-Type: application/json" -H "Accept: application/json" \
  -d '{"usuario":"acopiador1","contrasena":"clave-secreta","dispositivo":"curl-test"}' \
  | grep -o '"token":"[^"]*"' | cut -d'"' -f4)
echo "$TOKEN"
```

### 2. Contraseña incorrecta → 401

```bash
curl -i -X POST http://127.0.0.1:8000/api/v1/auth/login \
  -H "Content-Type: application/json" -H "Accept: application/json" \
  -d '{"usuario":"acopiador1","contrasena":"incorrecta","dispositivo":"curl-test"}'
```

### 3. Campos faltantes → 422

```bash
curl -i -X POST http://127.0.0.1:8000/api/v1/auth/login \
  -H "Content-Type: application/json" -H "Accept: application/json" \
  -d '{"usuario":"acopiador1"}'
```

### 4. Bajada completa (primera sincronización, sin `desde`)

```bash
curl -i -X GET http://127.0.0.1:8000/api/v1/sync/bajada \
  -H "Authorization: Bearer $TOKEN" \
  -H "Accept: application/json"
```
Esperado: `200`, body con `servidor_hasta` y las 5 listas (`rutas`, `proveedores`,
`centros_acopio`, `precios_temporada`, `rangos_calidad`). Copia el valor de `servidor_hasta`
de la respuesta para el siguiente paso.

### 5. Bajada incremental (con `desde`)

```bash
curl -i -G http://127.0.0.1:8000/api/v1/sync/bajada \
  -H "Authorization: Bearer $TOKEN" \
  -H "Accept: application/json" \
  --data-urlencode "desde=2026-09-22T08:00:00-05:00"
```

### 6. Sin token → 401

```bash
curl -i -X GET http://127.0.0.1:8000/api/v1/sync/bajada -H "Accept: application/json"
```

### 7. Rol no permitido en bajada → 403

Repite el login con un usuario `ADMINISTRADOR` (p. ej. el creado por
`usuarios:crear-admin-prueba`, usuario `admin` / contraseña `admin`), toma su token, y:

```bash
curl -i -X GET http://127.0.0.1:8000/api/v1/sync/bajada \
  -H "Authorization: Bearer $TOKEN_ADMIN" \
  -H "Accept: application/json"
```

### 8. `desde` con formato inválido → 422

```bash
curl -i -G http://127.0.0.1:8000/api/v1/sync/bajada \
  -H "Authorization: Bearer $TOKEN" \
  -H "Accept: application/json" \
  --data-urlencode "desde=no-es-una-fecha"
```

### 9. Logout

```bash
curl -i -X POST http://127.0.0.1:8000/api/v1/auth/logout \
  -H "Authorization: Bearer $TOKEN" \
  -H "Accept: application/json"
```
Esperado: `200`. Repetir con el mismo `$TOKEN` después de esto debe dar `401` en cualquier
endpoint de `/sync/*`.
