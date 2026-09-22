# Auditoría técnica — AcopioLeche v2 (exploratorio)

**Fecha del análisis:** 2026-09-20
**Alcance:** solo lectura, sin modificaciones al código. Fuente de requisitos: `docs/modelo-dominio.md` y `docs/sincronizacion.md` (no existe una matriz de requisitos formal RF/RN en el repositorio; los códigos usados abajo son los que el propio equipo referenció en documentación y comentarios de código).

---

## 1. Resumen general

**Estado aproximado: ~65-70% de avance** sobre el alcance que la propia documentación declara para esta fase exploratoria (no sobre un alcance de producción completo, que sería menor).

Por qué:
- **Compila y pasa todos los tests** (`./gradlew build` → `BUILD SUCCESSFUL`, `androidApp:test` y `shared:allTests` en verde). Esto es una base sólida: no hay deuda de "código roto".
- El **dominio, la persistencia (SQLDelight) y la mayoría de los CRUDs** (Proveedores, Centros, Reuniones, Producción de derivados, Insumos) están completos y coinciden con lo documentado.
- El **login, bloqueo de cuenta y hashing de contraseñas** están implementados y persistidos correctamente.
- Sin embargo, hay **brechas funcionales concretas** que limitan qué tan usable es la app en un escenario real: no hay gestión de usuarios desde la UI, la sincronización con el backend Laravel solo cubre 1 de ~5 entidades, el segundo tramo de la ruta de acopio (Centro de Sector → Planta Principal) no tiene ninguna pantalla, y **prácticamente ninguna pantalla de lista tiene manejo de error/carga/vacío** (0 `CircularProgressIndicator` en toda la app).
- El **desktopApp es intencionalmente un stub** (una sola pantalla de demostración, documentado así) — no es una app de escritorio funcional, solo prueba que `shared` compila fuera de Android.
- **No hay control de versiones** (el directorio no es un repositorio git) — riesgo operativo importante independiente del código.

---

## 2. Stack y arquitectura

| Aspecto | Detalle |
|---|---|
| Lenguaje | Kotlin Multiplatform (Kotlin 2.4.10) |
| UI | Jetpack Compose (Android) + Compose Multiplatform (Desktop, stub) |
| Arquitectura | Clean Architecture + MVVM: `domain/model`, `domain/repository`, `data/sql` (SQLDelight), `presentation/<pantalla>` (ViewModel + UiState + StateFlow) |
| Persistencia local | SQLDelight / SQLite (`AcopioLecheDatabase`), un archivo `.sq` por entidad en `shared/src/commonMain/sqldelight/` |
| Red / sync | Ktor Client + kotlinx.serialization, offline-first con cola de pendientes y resolución de conflictos "el más reciente gana" |
| DI | Sin framework — `ServiceLocator` manual (`shared/.../di/ServiceLocator.kt`), documentado como decisión deliberada de esta fase |
| Backend | Laravel REST, **no está en este repositorio** — solo el contrato cliente (DTOs/mappers/Api) |
| Tests | kotlin.test en `commonTest` (modelo/servicio/ViewModel) y `desktopTest` (repos SQL reales) |
| Control de versiones | **Ninguno** — no es un repositorio git |

---

## 3. Cobertura de requisitos (según lo documentado en `docs/`)

| Requisito | Estado | Evidencia |
|---|---|---|
| RF-01 — Login con 5 roles + bloqueo tras 3 intentos | ✅ | `presentation/login/LoginViewModel.kt`, `domain/service/PoliticaBloqueoLogin.kt`, `data/sql/SqlUsuarioRepository.kt` |
| RNF-02 — Contraseñas no en texto plano | 🟡 | `domain/service/PasswordHasher.kt`: SHA-256 + sal, pero sin *stretching* (bcrypt/Argon2). El propio comentario del archivo lo reconoce como no apto para producción |
| RNF-03 — Persistencia offline que sobrevive reinicios | ✅ | SQLDelight en las 17 entidades vía `ServiceLocator.kt` |
| RF-02 — CRUD Proveedores | ✅ | `presentation/proveedor/ProveedoresViewModel.kt` + `data/sql/SqlProveedorRepository.kt`, baja lógica si tiene entregas |
| RF-12 — CRUD Centros de Acopio | ✅ | `presentation/centro/CentrosAcopioViewModel.kt` + `SqlCentroAcopioRepository.kt` |
| RF-17 — CRUD Reuniones | ✅ | `presentation/agenda/ReunionesViewModel.kt` + `SqlReunionRepository.kt` |
| RF-03 — Progreso de turno + ruta pendiente (panel acopiador) | ✅ | `presentation/dashboard/acopiador/AcopiadorHomeViewModel.kt` |
| RF-13 — Distribución por sectores + alertas (panel admin) | 🟡 | `presentation/dashboard/admin/PanelControlViewModel.kt` calcula distribución real, pero el mismo código (`EvaluadorCalidad.kt`) referencia "RF-13" para *adulteración* — numeración inconsistente entre comentarios, conviene aclarar con el interesado cuál es el RF-13 real |
| RF-26 / RN-20 — Registro, edición y cancelación de entrega con regla antifraude | ✅ | `presentation/entrega/RegistrarEntregaViewModel.kt`, `data/sql/SqlEntregaRepository.kt`, cubierto por `EntregaEstadoTest.kt` |
| RF-24/RF-25/RF-33, RN-17/18/19 — Ruta de acopio, tramo 1 (Proveedor→Centro Sector) | ✅ | `presentation/ruta/AsignarRutaViewModel.kt`, `ui/ruta/AsignarRutaScreen.kt`, `data/sql/SqlRutaRepository.kt` |
| RF-25 / RN-18 — Tramo 2 (Centro de Sector → Planta Principal, "traslado consolidado") | ❌ | Solo existe el enum `TipoCentroAcopio.PLANTA_PRINCIPAL` (`domain/model/TipoCentroAcopio.kt`); no hay ViewModel, pantalla ni repositorio para este tramo |
| RN-15 — Rotación de sectores por temporada de pastos | ❌ | No encontrado ningún mecanismo automático; la reasignación de `RutaAcopio` es 100% manual por el admin, sin lógica de "temporada" |
| RF-04/RF-29, RN-24/25/26 — Análisis de calidad en campo, OCR, firma | 🟡 | Ingreso manual y firma (`firmaProductorPresente`) implementados; OCR real **no existe** — botón etiquetado "📷 Simular escaneo de ticket (DEMO)" (`RegistrarAnalisisViewModel.simularEscaneoOCRTicket()`); rangos de `EvaluadorCalidad.kt` son valores de ejemplo sin confirmar (TODO explícito) |
| RF-08 — Historial completo de entregas por proveedor | 🟡 | El método existe (`EntregaRepository.observarEntregasDe`) y lo usa el propio productor y el cálculo de liquidaciones, pero **no hay pantalla para que Admin/Acopiador consulte el historial de un proveedor específico** desde `ProveedoresScreen` |
| RF-38/RF-35/RF-37, RN-28/29 — Cuenta y panel del Productor, aislamiento de datos | ✅ | `presentation/dashboard/productor/ProductorHomeViewModel.kt` filtra estrictamente por `proveedorId` |
| RF-27/RN-21, INT-11 — Panel de Pagos, registro manual, rol ENCARGADO_PAGOS | ✅ | `presentation/dashboard/pagos/PagosHomeViewModel.kt`, `ui/dashboard/pagos/PagosHomeScreen.kt`. **Cambio de comportamiento visible**: antes, la vista en vivo de la semana en curso construía `Liquidacion` a mano — precio vigente por cada entrega individual (no uno solo por semana) y `tieneSancionPendienteDeMonto = false` siempre, sin importar RN-10. Ahora pasa por `CalculadoraLiquidacion.calcular()`, igual que `LiquidacionesViewModel`: un solo precio por semana (`CalculadoraLiquidacion.fechaReferenciaPrecio`) y aplica la reducción por adulteración (RN-10) si el proveedor tiene una `SancionAplicada.ReduccionPrecioSemanal` pendiente para esa semana — antes esa reducción solo aparecía al generar la liquidación formal, nunca en la vista previa en vivo. `calcularLiquidacionesSemanaActual` es `internal` (no `private`) para poder probarla; test en `PagosHomeViewModelTest.kt` que compara, para la misma semana y el mismo proveedor, el `montoFinal` en vivo de Pagos contra el generado por `LiquidacionesViewModel`, con y sin sanción pendiente |
| RF-28/RN-14 — Precio por temporada | 🟡 | Modelo y `obtenerPrecioVigenteEn()` completos y con test (`FakePrecioTemporadaRepositoryTest.kt`, `SqlPrecioTemporadaRepositoryTest.kt`). **Rediseñado en `feature/reglas-negocio-config`**: el repositorio ahora solo informa si hay o no una `PrecioTemporada` vigente para la fecha (`PrecioTemporada?`, sin `PrecioVigente`/`esRespaldo`) — el respaldo es una decisión de negocio, no de acceso a datos, y la toman `LiquidacionesViewModel`/`PagosHomeViewModel` leyendo `ReglasNegocio.precioReferenciaPorLitro` (RN-14, confirmado, "sujeto a variación") cuando el repositorio devuelve `null`, con `AppLogger.warn`. `LiquidacionesViewModel` ya lo consulta (antes siempre usaba el respaldo 1.70 fijo, sin importar la temporada — con la fecha de hoy, los montos que genere pasan de S/1.70/L a S/1.90/L, la temporada "Baja producción (Estiaje)" vigente en los datos de ejemplo). Pendiente: el % de reducción por sanción (RN-10, ligado a RN-14) sigue siendo un valor **SUPUESTO del equipo, no confirmado por el cliente** — ver sección 9 — y ya está codificado como si fuera definitivo (`ReglasNegocio.porcentajeReduccionAdulteracionLeveProvisional`); la bonificación por grasa alta (RN-14, **NO DEFINIDA** en el Excel de Reglas de Negocio) sigue sin implementar — no se implementa aquí. Los precios de temporada sembrados (S/1.60 Ene-Jun, S/1.90 Jul-Dic) son **datos de ejemplo no confirmados por el cliente** (`FakePrecioTemporadaRepository.kt`, `SqlPrecioTemporadaRepository.kt`, comentario en `seed()`); tampoco hay edición ni eliminación de precios de temporada por el Administrador — `PrecioTemporadaRepository` solo tiene `guardar` (alta), y `PagosHomeScreen.kt` solo permite crear uno nuevo y listarlos (líneas 114-119, 122, 282-306) |
| RF-28 — Qué fecha decide el precio de una liquidación semanal | 🟡 **Pendiente de confirmar con el cliente** | Implementado detrás de una única función, `domain/service/CalculadoraLiquidacion.kt` (`fechaReferenciaPrecio`), para que cambiar la opción elegida sea una línea. Hoy devuelve `semanaInicio` (opción "b", **PROVISIONAL, no confirmada**) de tres evaluadas: **(a) fecha de cada entrega** — la más "justa" por proveedor (ya es lo que hace la vista en vivo de `PagosHomeViewModel` hoy), pero exige romper `litrosAceptados` en un desglose por fecha, no un `Double` único por semana; **(b) inicio del ciclo** (elegida) — un solo precio por semana, sin tocar la firma de `CalculadoraLiquidacion`, pero si el precio cambia a mitad de semana esa semana completa se liquida al precio del jueves, sin importar cuándo entregó cada proveedor; **(c) fecha de pago** (viernes, 8 días después) — mismo costo de implementación que (b), pero repricea retroactivamente toda la semana con un precio que pudo no estar vigente cuando se entregó la leche, la opción menos defendible de las tres |
| RN-10/11/12 — Motor de sanciones por adulteración | ✅ | `domain/service/MotorSanciones` (implícito por tests), muy bien cubierto por `MotorSancionesTest.kt` (5 casos, incluida precedencia RN-11 sobre RN-12) |
| RF-36 — Descuento por compra de queso | ❌ | Explícitamente omitido y documentado como "pendiente de confirmación en la matriz" (`docs/modelo-dominio.md`, sección 9) |
| RF-30/RF-31, INT-12 — CRUD Producción de derivados / Insumos lácteos | ✅ | `presentation/dashboard/lacteos/LacteosHomeViewModel.kt`, `SqlProduccionDerivadoRepository.kt`, `SqlInsumoRepository.kt` (crear/editar vía upsert `INSERT OR REPLACE`, eliminar directo) |
| Gestión de cuentas de usuario (crear/editar acopiadores, productores, etc.) | ❌ | `UsuarioRepository` **no tiene** `guardar`/`actualizar`/`eliminar`; las únicas 5 cuentas existen porque están *hardcodeadas* en `SqlUsuarioRepository.seed()`. No hay pantalla "Usuarios" en `androidApp/ui/` |
| Sincronización offline↔Laravel para Entrega/AnálisisCalidad/Ruta/Liquidación | ❌ | Documentado como "próximos pasos" en `docs/sincronizacion.md`; solo `Proveedor` tiene `*Api`/`*SyncManager`/`*Dto` reales (`ServiceLocator.kt:99-102`) |

---

## 4. Código incompleto / marcadores explícitos

| Ubicación | Hallazgo |
|---|---|
| `domain/service/CalculadoraLiquidacion.kt:14,18,31` | 2 TODOs: % de reducción por adulteración leve (RN-10) y bonificación por grasa alta (RN-14) **no confirmados**, pero el primero ya se aplica en runtime con valor `0.15` |
| `domain/model/SancionAplicada.kt:20` | TODO: monto exacto de multa de RN-10 no especificado por el cliente |
| `domain/service/EvaluadorCalidad.kt:22-26` | TODO: rangos de calidad (densidad, grasa, proteína, etc.) son valores de ejemplo, no confirmados con laboratorio |
| `presentation/analisis/RegistrarAnalisisViewModel.kt` (`simularEscaneoOCRTicket`) | OCR real no implementado, solo precarga de datos de ejemplo etiquetada "DEMO" |
| `presentation/ruta/AsignarRutaViewModel.kt:118` | Comentario propio advierte de un bug potencial: editar y guardar una ruta podría borrar el avance real del acopiador (paradas ya visitadas) — revisar lógica de merge al reasignar |
| ~~`data/sql/SqlEntregaRepository.kt:44-45` (`observarVolumenUltimaSemana`)~~ | ✅ **Resuelto** (rama `fix/grafico-ciclo-acopio`): calcula la suma real de `volumenLitros` agrupada por día vía `sumaVolumenPorFecha` (SQLDelight), ahora anclada al **ciclo de acopio jueves→miércoles** (`CicloSemanal.inicioDeSemana`, no la semana calendario lunes-domingo que usaba antes), con `0.0` en los días sin entregas. `observarVolumenDeSemana(hoy: LocalDate = ...)` acepta la fecha como parámetro inyectable para tests. `VolumenSemanalChart.kt` resalta el día real usando el nuevo `CicloSemanal.indiceEnCiclo()`. Cubierto por tests en `SqlEntregaRepositoryTest.kt` (jueves/miércoles/día intermedio del ciclo, exclusión del ciclo anterior, ambos bordes del ciclo, suma de dos entregas del mismo día) y `CicloSemanalTest.kt` (`indiceEnCiclo`). **Nota:** el gráfico muestra el ciclo EN CURSO; si hoy es jueves, solo hay un día con datos (el resto del ciclo todavía no ocurrió). Definir si se prefiere mostrar el ciclo anterior completo. |
| `data/sql/SqlEntregaRepository.kt` (`observarVolumenDeSemana`) / `presentation/dashboard/admin/PanelControlViewModel.kt` | **Decisión de negocio pendiente, no implementada todavía**: la suma no filtra por estado de la entrega. Se verificó que `EstadoEntrega.Rechazada` y `EstadoEntrega.Cancelada` conservan el `volumenLitros` con el que se registró originalmente (el `copy(estado = ...)` en `RegistrarAnalisisViewModel.kt` y `EntregasDelDiaViewModel.kt` no lo pone en 0), así que hoy el "volumen acopiado" del gráfico semanal y de la distribución por sectores de `PanelControlViewModel` **incluye leche que terminó rechazada o cancelada**. Falta confirmar con el interesado si el volumen acopiado/reportado debe excluir esos estados. |
| `domain/service/PasswordHasher.kt:14-18` | Comentario desactualizado: dice que el hash "vive solo en `FakeUsuarioRepository`", pero desde la Fase 2 se persiste en SQLDelight — documentación interna no actualizada |
| `data/fake/*` (17 archivos) | Repositorios completos en memoria, ya no usados en producción (confirmado en `ServiceLocator.kt`), solo quedan para tests — sin riesgo pero es código muerto en la app real que vale la pena mover explícitamente a `test/` o documentarlo mejor |

---

## 5. Calidad y robustez

**Validaciones:** existen en las pantallas de "formulario" (Login, RegistrarEntrega, RegistrarAnálisis, RegistrarConciliación, AsignarRuta — sus `UiState` tienen campo de error). El resto de formularios de creación (Proveedor, Centro, Reunión, Producción, Insumo) **no exponen validación de campos vacíos/negativos** en el `ViewModel`; si existe, está solo en el Composable de la pantalla (no verificado archivo por archivo, pero no hay `require`/`isBlank` a nivel de dominio para estos casos).

**Manejo de errores:** no se encontró **ningún** `try/catch` en los 23 ViewModels de `presentation/`. Cualquier excepción de SQLDelight (constraint, fila corrupta) se propaga sin control y probablemente termina en un crash de la corrutina, sin mensaje al usuario.

**Estados de UI (carga/error/vacío):** de 23 `UiState`, solo 5 (formularios) tienen campo de error; **ninguno** tiene campo de "cargando". Verificado con grep: **0 usos de `CircularProgressIndicator`** en toda `androidApp/ui/`, y solo **1 pantalla** (`RegistrarEntregaScreen.kt`) tiene texto explícito de estado vacío. Las listas (Proveedores, Centros, Reuniones, Notificaciones, Liquidaciones, Conciliación, Reportes, etc.) no comunican "cargando" ni "sin conexión / error al leer BD", solo listas vacías silenciosas.

**Seguridad:**
- Hashing de contraseñas: SHA-256 + sal por usuario, pero de una sola pasada (sin PBKDF2/bcrypt/Argon2) — débil frente a ataques offline si se filtra la BD; aceptable solo para esta fase exploratoria (ya reconocido en el propio código).
- **Credenciales de demo en texto plano dentro del código fuente** (`SqlUsuarioRepository.seed()`: `"Admin2026"`, `"Pagos2026"`, `"Lacteos2026"`, `"Productor2026"`, `"Acopio2026"`) — normal para semillas de desarrollo, pero deben eliminarse o rotarse antes de cualquier entrega/demo pública del código fuente.
- `AndroidManifest.xml`: `android:allowBackup="true"` sin restricciones — la base SQLite completa (incluyendo hashes de contraseña) es incluida en backups de Android (ADB backup / Auto Backup) por defecto.
- `NetworkConfig.baseUrl` apunta a `http://` (no HTTPS) por defecto; con `targetSdk = 37` (ver `gradle/libs.versions.toml`), **el tráfico en texto plano hacia cualquier host que no sea `10.0.2.2`/`localhost` está bloqueado por la política de cleartext de Android 9+** salvo que se agregue un `network_security_config.xml` — bloqueante para conectar a un servidor real sin HTTPS o sin este archivo.
- No hay control de permisos/roles a nivel de repositorio para la mayoría de entidades (solo `RN-29` para Productor está explícitamente aislado); la separación de roles depende enteramente de qué pantallas expone la navegación (`AcopioLecheNavHost.kt`), no de una verificación en la capa de datos — si un rol llegara a invocar un ViewModel que no le corresponde, no hay una segunda barrera.

**Tests:** buena cobertura en `domain/model` y `domain/service` (14 clases de test, incluye reglas de negocio complejas como `MotorSancionesTest`, `CalculadoraLiquidacionTest`, `PoliticaBloqueoLoginTest`). Cobertura débil en las otras capas:
- **14 de 23 ViewModels** tienen test (crecido bastante desde el audit original de 2 — ver ramas `feature/uistate-plantilla`, `fix/precio-temporada-liquidacion`): `LoginViewModelTest`, `RegistrarAnalisisViewModelTest`, `ProveedoresViewModelTest`, `CentrosAcopioViewModelTest`, `ReunionesViewModelTest`, `AsistenciaViewModelTest`, `EntregasDelDiaViewModelTest`, `AnalisisCalidadListaViewModelTest`, `ConciliacionListaViewModelTest`, `NotificacionesViewModelTest`, `ReportesViewModelTest`, `LacteosHomeViewModelTest`, `LiquidacionesViewModelTest`, `PagosHomeViewModelTest`.
- Solo **5 de 17 repositorios SQL** tienen test contra base de datos real (`SqlEntregaRepositoryTest`, `SqlRutaRepositoryTest`, `SqlUsuarioRepositoryTest`, `SqlPrecioTemporadaRepositoryTest`, `SqlLiquidacionRepositoryTest`, todos en `desktopTest`) — los otros 12 (Proveedor, CentroAcopio, Notificacion, Pago, ProduccionDerivado, Insumo, Sancion, CapacitacionCorrectiva, Asistencia, AnalisisCalidad, EquipoCampo, Reunion) solo se prueban indirectamente vía `Fake*Repository` (in-memory), que no valida el SQL real (mapeos de columnas, tipos, migraciones).
- **0 tests de UI de Compose** (solo `AutorizadorNavTest.kt`, que prueba navegación/routing, no renderizado).

---

## 6. Integración end-to-end

- **App móvil ↔ SQLite local**: coherente, nombres de campos y tipos verificados en varios repositorios (Entrega, ProduccionDerivado, Usuario) — sin discrepancias.
- **App móvil ↔ backend Laravel**: **el backend no existe en este repositorio**, por lo que solo se pudo auditar el lado cliente contra el contrato documentado en `docs/sincronizacion.md`. El contrato para `Proveedor` está completo y consistente (`data/remote/dto/ProveedorDto.kt`, `data/remote/mapper/ProveedorMapper.kt`, `data/remote/api/ProveedorApi.kt`). **No se puede verificar** que un backend Laravel real cumpla ese contrato porque no está disponible para pruebas.
- **Compilación real**: `./gradlew build` ejecutado durante esta auditoría → **BUILD SUCCESSFUL** (1m 41s), incluye `androidApp:assembleDebug`, `assembleRelease`, `desktopApp:build`, y toda la suite de tests (`shared:allTests`, `androidApp:test`) en verde. Única advertencia: un ícono de Compose deprecado (`Icons.Filled.List` en `AcopiadorBottomBar.kt:28`) y advertencias de compatibilidad de Gradle 10 (no bloqueantes).

---

## 7. Tabla de pendientes

| Módulo | Qué falta | Archivo(s) | Prioridad | Esfuerzo |
|---|---|---|---|---|
| Usuarios | No hay UI ni repositorio para crear/editar/desactivar cuentas; todo hardcodeado en `seed()` | `domain/repository/UsuarioRepository.kt`, `data/sql/SqlUsuarioRepository.kt`, falta `ui/usuarios/` | **Alta** | Alto (3-5 días: interfaz + repo + pantalla + validaciones) |
| ~~Reportes / Panel Admin~~ | ✅ **Resuelto** — volumen semanal ahora se calcula real desde SQLite (rama `fix/grafico-volumen`) | `data/sql/SqlEntregaRepository.kt` | — | — |
| Reportes / Panel Admin (decisión de negocio) | Definir si el volumen acopiado debe excluir entregas `Rechazada`/`Cancelada` (hoy se suman igual que las `Aceptada`) — afecta el gráfico semanal y `PanelControlViewModel` | `data/sql/SqlEntregaRepository.kt`, `presentation/dashboard/admin/PanelControlViewModel.kt` | **Media** | Bajo (una vez confirmado el criterio, es un filtro adicional en la query/agregación) |
| Rutas (tramo 2) | Sin pantalla ni lógica para el traslado Centro de Sector → Planta Principal | falta `presentation/ruta/` y `ui/ruta/` para este tramo | **Alta** | Alto (2-4 días) |
| Sincronización | Solo `Proveedor` sincroniza con Laravel; Entrega/AnálisisCalidad/Ruta/Liquidación no | `data/sync/`, `di/ServiceLocator.kt:95-103` | **Alta** | Alto (repetir el patrón del piloto por cada entidad, días por entidad) |
| Robustez UI | 🟡 **En progreso, 4 lotes planeados en `feature/uistate-plantilla`** — `UiState<T>` genérico (Cargando/Éxito/Vacío/Error) implementado en `presentation/core/UiState.kt`. ✅ Piloto: `Proveedores`. ✅ **Lote 1/4 migrado**: `CentrosAcopioViewModel`, `ReunionesViewModel` (`.catch` al final de toda la cadena, incluido el `flatMapLatest`, para atrapar también fallos de los flujos internos de asistencia), `AsistenciaViewModel` (mutadores `onToggleConvocado`/`onEscanearQr` adaptados para operar solo sobre `UiState.Exito`; ajustado además para que 0 convocados sea `Exito` con mensaje inline, no `Vacio`, porque la tarjeta de la reunión es información propia de la pantalla — ver regla general documentada en `presentation/core/UiState.kt`; se eliminó `actaCerrada`/`onCerrarActa` por ser estado local sin persistir y sin ningún lector en la UI — ver fila siguiente). ✅ **Lote 2/4 migrado**: `EntregasDelDiaViewModel`, `AnalisisCalidadListaViewModel`, `ConciliacionListaViewModel` (los tres se quedan en `Vacio` con lista vacía: sus totales/contadores son un recuento derivado de la misma lista, no datos propios independientes). ✅ **Lote 3/4 migrado (reducido)**: `NotificacionesViewModel` (queda en `Vacio` con lista vacía: `numeroNoLeidas` es recuento derivado de la misma lista). `SeleccionarProveedorViewModel` y `ColaEnvioViewModel` se excluyeron del lote por ser híbridos formulario+lista (ver fila de "UiState: 9 pantallas excluidas" y "UiState: rediseñar híbridos formulario+lista"). ✅ **Lote 4/4 migrado (revisión más cuidadosa)**: `ReportesViewModel` y `LacteosHomeViewModel` NO eran híbridos irreducibles (revisión anterior incorrecta) y se migraron: en `ReportesViewModel` el campo local `mensaje` se movió al `Screen` (`remember`, mismo patrón que Proveedores/Centros) porque no dependía de ningún repositorio; queda siempre en `Exito` (nunca `Vacio`) porque `reportes` es el catálogo estático de `ReportesCatalogo`, información propia de la pantalla, igual que la tarjeta de reunión en Asistencia. En `LacteosHomeViewModel`, `guardando`/`mensajeError` eran estado muerto (sin ningún lector en `LacteosHomeScreen.kt`, verificado por grep) y se eliminaron, y `mensajeNotificacion` se movió al `Screen`; queda `Vacio` solo si `producciones` E `insumos` están vacíos a la vez. `LiquidacionesViewModel` se migró en un commit propio, con un diseño distinto porque `cargar()` no es reactiva (es una carga imperativa invocada desde `init` y desde `onGenerarClick`, no un `combine()`): `try/catch` alrededor de `cargar()` que relanza `CancellationException` (nunca la absorbe) y en cualquier otra excepción registra el error con `AppLogger` — en la carga inicial pasa a `UiState.Error`, pero en `onGenerarClick` NO reemplaza `uiState` (para no perder la lista ya cargada), solo actualiza un `mensaje: StateFlow<String?>` separado; `generando` también vive en su propio `StateFlow` fuera de `UiState<T>`; `semanaInicio`/`fechaPago` son `val` simples (no dependen de ningún repositorio, se conocen de inmediato); el botón "Generar" vive fuera del `when` en el `Screen`, siempre visible y habilitado (solo se deshabilita mientras `generando`), incluido en `Vacio`. Con esto el plan de 4 lotes queda completo: piloto (Proveedores) + lote 1 (Centros/Reuniones/Asistencia) + lote 2 (EntregasDelDia/AnálisisCalidadLista/ConciliaciónLista) + lote 3 reducido (Notificaciones) + lote 4 (Reportes/LacteosHome/Liquidaciones) migrados. Quedan pendientes de un diseño propio (no del patrón mecánico): 3 híbridos formulario+lista (`AsignarRuta`, `SeleccionarProveedor`, `ColaEnvio`) + 4 dashboards + 4 formularios puros — ver filas siguientes | Todas las `*ViewModel.kt` de lista + sus `Screen.kt`, salvo `AsignarRutaViewModel.kt`, `SeleccionarProveedorViewModel.kt`, `ColaEnvioViewModel.kt` y los dashboards/formularios de la fila "9 pantallas excluidas" | **Alta** | — (completado) |
| Asistencia: cerrar acta no persiste ningún estado | El botón "Cerrar acta de asistencia" solo navega (`alVolver()`); no queda ningún registro de que el acta se cerró, ni en `UiState` (se eliminó `actaCerrada` por ser estado local sin persistir) ni en BD. Si el negocio requiere "acta cerrada" (p. ej. bloquear cambios de asistencia posteriores a esa reunión), hay que guardarla en BD vía repositorio, no en memoria | `presentation/agenda/AsistenciaViewModel.kt`, `data/sql/SqlAsistenciaRepository.kt` (o un campo nuevo en `Reunion`) | **Baja** hasta confirmar si el negocio lo requiere | Bajo-Medio (una vez definido dónde vive el dato) |
| UiState: estrategia de reintento tras Error | Hoy el operador `.catch` en el `Flow` combinado termina la recolección al capturar la excepción: si el usuario ve `UiState.Error`, no hay forma de "reintentar" sin recrear el ViewModel (recompilar/salir y volver a entrar a la pantalla). Falta definir un mecanismo explícito de reintento (relanzar la suscripción, botón "Reintentar", etc.) | `presentation/proveedor/ProveedoresViewModel.kt` (y cualquier pantalla que replique el patrón) | **Media** | Bajo-Medio (una vez se decida el mecanismo) |
| UiState: 9 pantallas excluidas de la replicación | No encajan en el patrón combine→lista y quedan fuera de los 4 lotes: **Dashboards por rol** — `PanelControlViewModel` (combine anidado de 5 repos en métricas heterogéneas), `ProductorHomeViewModel` (litros hoy/semana + 3 listas distintas en un solo estado), `PagosHomeViewModel` (combine de 5 flows con lógica de negocio pesada, liquidaciones en vivo), `AcopiadorHomeViewModel` (stats + ruta + últimas entregas + pendientes) — ninguno tiene una lista principal única, son paneles de métricas mixtas. **Híbrido formulario+lista** — `AsignarRutaViewModel`: el `combine` hace `_uiState.value.copy(...)` preservando campos de formulario (`nombreRuta`, `paradasOrdenadasProveedorIds`, `mensajeError`) entre emisiones; envolver esto en `UiState<T>` requiere rediseñar ese merge de estado primero, no es una migración directa. `SeleccionarProveedorViewModel` (mezcla `textoBusqueda` local con `proveedores` reactivo vía `_uiState.value.copy(...)`) y `ColaEnvioViewModel` (mezcla `enLinea`/`sincronizando`/`ultimoMensaje` locales con `outbox`/`proveedoresPendientes` reactivos, también vía `.copy(...)`) tienen el mismo problema — se excluyeron del lote 3 por el mismo motivo. **Formularios** — `LoginViewModel`, `RegistrarEntregaViewModel`, `RegistrarAnalisisViewModel`, `RegistrarConciliacionViewModel`: sin `combine()` de repositorios, el estado lo dirige el usuario (inputs), no una fuente de datos reactiva | `presentation/dashboard/admin/PanelControlViewModel.kt`, `presentation/dashboard/productor/ProductorHomeViewModel.kt`, `presentation/dashboard/pagos/PagosHomeViewModel.kt`, `presentation/dashboard/acopiador/AcopiadorHomeViewModel.kt`, `presentation/ruta/AsignarRutaViewModel.kt`, `presentation/entrega/SeleccionarProveedorViewModel.kt`, `presentation/cola/ColaEnvioViewModel.kt`, `presentation/login/LoginViewModel.kt`, `presentation/entrega/RegistrarEntregaViewModel.kt`, `presentation/analisis/RegistrarAnalisisViewModel.kt`, `presentation/conciliacion/RegistrarConciliacionViewModel.kt` | **Baja** (evaluar caso por caso, no es una réplica directa del patrón) | Alto (cada uno necesita diseño propio, no el patrón mecánico del piloto) |
| UiState: rediseñar híbridos formulario+lista | rediseñar híbridos formulario+lista (AsignarRuta, SeleccionarProveedor, ColaEnvio): estado local en `MutableStateFlow` propios combinados con los flujos del repo para producir `UiState<Payload>`; los mutadores no tocan `_uiState`. (`Reportes`, `LacteosHome` y `Liquidaciones` se evaluaron con esta misma sospecha y resultaron migrables sin este rediseño — ver fila "Robustez UI") | `presentation/ruta/AsignarRutaViewModel.kt`, `presentation/entrega/SeleccionarProveedorViewModel.kt`, `presentation/cola/ColaEnvioViewModel.kt` | **Media** | Medio (un diseño por ViewModel, no es el patrón mecánico del piloto) |
| Manejo de errores | 0 `try/catch` en 23 ViewModels; excepciones de BD no controladas | `presentation/**/*ViewModel.kt` | **Alta** | Medio |
| Seguridad | Hash sin *stretching*; backup habilitado; cleartext HTTP bloqueado por Android en release | `PasswordHasher.kt`, `AndroidManifest.xml`, `NetworkConfig.kt` | **Media** | Medio |
| Reglas de negocio no confirmadas | % de sanción RN-10 (SUPUESTO del equipo) y bonificación por grasa RN-14 (NO DEFINIDA) son valores sin confirmar, ya centralizados en `ReglasNegocio` pero corriendo en producción; además falta implementar el control de plazo de traslado de 4h (RF-10) — ver sección 9 | `domain/service/ReglasNegocio.kt`, `domain/service/CalculadoraLiquidacion.kt` | **Media** | Bajo (una vez el cliente confirme el valor) |
| RF-10 — Advertencia por plazo de traslado vencido (4h) | `ReglasNegocio.plazoMaximoTrasladoHoras` (RN-05, confirmado = 4) existe como dato, pero **no hay ningún control implementado** que compare la hora de traslado contra la hora de recepción y avise si se excedió — ver sección 9 | falta en `presentation/ruta/` o `domain/service/` | **Media** | Bajo-Medio (una vez decidido dónde debe vivir el aviso) |
| Calidad de campo | Rangos de `EvaluadorCalidad` son de ejemplo; OCR es simulado | `EvaluadorCalidad.kt`, `RegistrarAnalisisViewModel.kt` | **Media** | Alto si se integra OCR real; bajo si solo se confirman rangos |
| Historial de proveedor | No hay pantalla para que Admin/Acopiador vea historial de un proveedor puntual | falta en `ui/proveedor/` | **Media** | Bajo-Medio |
| Rotación de sectores (RN-15) | No hay automatización por temporada, todo manual | `presentation/ruta/AsignarRutaViewModel.kt` | **Baja** | Medio |
| Tests de ViewModel/repos SQL | 21/23 ViewModels y 14/17 repos SQL sin test directo | `commonTest/`, `desktopTest/` | **Media** | Alto (cobertura amplia) |
| Tests de UI Compose | 0 tests de renderizado/interacción de pantallas | `androidApp/src/test` | **Baja** | Medio |
| Control de versiones | El proyecto no está bajo git | raíz del proyecto | **Alta** (proceso, no código) | Bajo (`git init` + primer commit) |
| Desktop app | Es un stub de una sola pantalla, documentado como fuera de alcance | `desktopApp/src/main/kotlin/.../Main.kt` | **Baja** (si el alcance real es solo Android) | Alto si se requiere paridad completa |
| RF-36 (descuento queso) | Pendiente de confirmación con el cliente, no implementado | — | **Baja** hasta confirmar | — |

---

## 8. Próximos 5 pasos recomendados

1. **Inicializar control de versiones** (`git init` + commit inicial) antes de seguir tocando el código — es el riesgo más fácil de eliminar y el más costoso si se materializa (pérdida de historial/trabajo).
2. ~~**Corregir el volumen semanal hardcodeado** en `SqlEntregaRepository.observarVolumenUltimaSemana()`~~ — ✅ resuelto en `fix/grafico-volumen`.
3. **Agregar estados de carga/error a los `UiState` y manejo de excepciones en los `ViewModel`** — es el hueco de robustez más transversal (afecta las ~18 pantallas de lista) y probablemente el que más se nota en una demo con datos reales o falta de conexión.
4. **Confirmar con el interesado (Municipalidad de Huata) los valores de negocio marcados como TODO**: % de reducción RN-10, bonificación por grasa RN-14, rangos de calidad de `EvaluadorCalidad`, y el RF-36 pendiente — son decisiones de negocio, no técnicas, y ya están corriendo en el sistema con valores supuestos.
5. **Definir el alcance real de la gestión de usuarios y del segundo tramo de ruta (Centro de Sector → Planta Principal)** antes de seguir invirtiendo en otras áreas — ambos son huecos funcionales grandes (no solo de robustez) que probablemente bloqueen un piloto real con usuarios administradores reales dando de alta cuentas.

---

## 9. FASE F — Centralización de reglas de negocio (`ReglasNegocio`, rama `feature/reglas-negocio-config`)

**Qué cambió:** las constantes de negocio que antes estaban dispersas en varios servicios de dominio (`MotorSanciones`, `CalculadoraLiquidacion`, `PoliticaBloqueoLogin`, `EvaluadorCalidad`) se centralizaron en `domain/service/ReglasNegocio.kt`, una única `data class` inyectada vía `ServiceLocator.reglasNegocio` y sustituible en tests (todos los servicios de dominio reciben `reglas: ReglasNegocio` **sin valor por defecto** — cada call site y cada test la pasa explícitamente, normalmente `ReglasNegocio()`). El objetivo es que confirmar o corregir un valor con el cliente sea cambiar un solo lugar, no perseguir constantes repartidas por el código.

**Fuente de verdad:** el Excel del proyecto, hoja "Reglas de Negocio". El KDoc de cada campo CONFIRMADA de `ReglasNegocio` cita su RN-xx/RF-xx de ese Excel, no "según comentarios de código" — la clasificación de esta fase corrigió una lectura anterior basada solo en comentarios del código, que había etiquetado como "no encontrado" un valor (el plazo de traslado) que sí está confirmado en el Excel.

### Confirmadas (citan RN-xx/RF-xx del Excel)
- Umbral de adulteración 5% (RN-10/11/12).
- Multa fija S/5,000 (RN-11).
- 3 intentos de login / bloqueo 10 min (RF-01).
- Precio de referencia por litro S/1.70, "sujeto a variación" (RN-14).
- Ciclo semanal jueves→miércoles y pago los viernes (RN-06/RN-21).
- **Plazo máximo de traslado: 4 horas desde la recepción (RN-05, RF-10)** — el dato ya vive en `ReglasNegocio.plazoMaximoTrasladoHoras`, pero **el control en sí NO está implementado** (ver tabla de pendientes, sección 7): falta comparar la hora de traslado contra la hora de recepción y advertir si se excedió el plazo. No se implementó en esta fase porque el alcance de `feature/reglas-negocio-config` era centralizar datos ya existentes, no agregar lógica nueva de negocio.

### Supuestas (decisión del equipo, no confirmada por el cliente)
- Rangos de calidad de `EvaluadorCalidad` (densidad, grasa, proteína, etc.) — valores de ejemplo, no confirmados con laboratorio.
- `ReglasNegocio.porcentajeReduccionAdulteracionLeveProvisional` (0.15) — el Excel (RN-10) confirma que existe una reducción de precio por adulteración leve, pero no especifica el porcentaje; el nombre del campo y su KDoc dejan explícito que es provisional.

### No definida (el propio Excel lo marca como no confirmado)
- Bonificación por grasa alta (RN-14): el Excel indica explícitamente que este valor no está confirmado. No se agregó ningún campo con valor "de ejemplo" para esto — sigue sin implementarse en `CalculadoraLiquidacion`.

### Fuera de esta fase
- `CicloSemanal` (jueves de inicio, viernes de pago) queda **fuera** de este refactor a `ReglasNegocio`: aunque sus valores están confirmados, moverlos exigiría tocar la UI que ya los referencia directamente (`LiquidacionesViewModel`, `PagosHomeViewModel`, `VolumenSemanalChart.kt`) — se decidió no ampliar el alcance de esta fase para incluirlo.
- Los precios de temporada sembrados (S/1.60/S/1.90) siguen siendo datos de ejemplo, no confirmados por el cliente (sin cambios en esta fase).

### Preguntas concretas para el interesado (municipalidad de Huata)
1. **pH/acidez y capacitación correctiva**: `EvaluadorCalidad` prevé disparar una capacitación correctiva cuando el pH/acidez está fuera de rango, pero `acidez` llega hardcodeada en `0.0` desde `RegistrarAnalisisViewModel` (no hay campo de captura en el formulario) — hoy esa rama de la regla es **inalcanzable en la práctica**. ¿Debe agregarse el campo de captura, o la regla de acidez no aplica todavía?
2. **Segunda detección de adulteración (RN-11/12)**: ¿la "segunda vez" que dispara la multa fija cuenta contra todo el historial del proveedor, o solo dentro de una ventana de tiempo (p. ej. la misma temporada, los últimos N meses)? Hoy `MotorSanciones` cuenta contra el historial completo.
3. **% de reducción de precio por adulteración leve (RN-10)**: ¿cuál es el porcentaje real? Hoy `ReglasNegocio.porcentajeReduccionAdulteracionLeveProvisional = 0.15` es un supuesto del equipo.
4. **Bonificación por grasa alta (RN-14)**: el Excel la deja sin definir — ¿existe esta bonificación y, si sí, cuál es la fórmula/monto?
5. **Precios de temporada**: ¿S/1.60 (Ene-Jun) y S/1.90 (Jul-Dic) son los precios reales, o solo datos de ejemplo para la demo? Además, ¿quién define el calendario de temporadas (fechas de inicio/fin)?

---

## 10. FASE conexión-web — Sincronización real con el backend Laravel (rama `feature/conexion-web`)

**Qué cambió:** Proveedor y Entrega ya sincronizan de verdad contra el backend Laravel (antes solo Proveedor, y Entrega usaba un simulador local sin red — ver sección 6). Entrega sincroniza **solo en un sentido** (app → servidor, sin pull) vía `PUT /entregas/{id}` (upsert idempotente). `ColaEnvioViewModel` ya no tiene ningún caso especial: todo pasa por `SyncCoordinator`.

### Seguridad de la API — pendiente antes de exponerla en internet
La API (`/api/proveedores`, `/api/entregas`) sigue sin autenticación ni límite de peticiones — cualquiera que conozca la URL puede leer/escribir. `laravel/sanctum` ya está instalado en el backend (migración `personal_access_tokens`, `Usuario` ya usa `HasApiTokens`) pero **no está activado**: falta el guard `sanctum` en `config/auth.php` y envolver las rutas en `->middleware('auth:sanctum')` — el propio comentario de `routes/api.php` ya lo señala como el único cambio necesario. Falta además `throttle:api` (o un limiter propio): no hay ningún `RateLimiter::for` definido hoy. No se resolvió en esta rama porque activar Sanctum de verdad implica decidir qué identifica a un "dispositivo" (el login de la app sigue siendo 100% local, sin usuario remoto) — es una decisión de producto, no solo técnica.

### Sincronización de centros de acopio y acopiadores — bloqueante real para Entrega
`entregas` tiene FK obligatoria a `centros_acopio` (`restrictOnDelete`) y opcional a `acopiadores`. Hoy **ninguna de las dos sincroniza desde la app** — solo Proveedor. Verificado por lectura directa de `database.sqlite` del backend (sin migrar ni seedear nada): ambas tablas están **vacías**, y el propio `CentroAcopioSeeder.php` genera un UUID aleatorio por centro emparejado por `nombre` (no por id) — nunca coincidiría con los ids fijos (`CA-001`, `CA-002`, `CA-003`) que usa `SqlCentroAcopioRepository.seed()` en la app. En la práctica: **el `PUT /entregas/{id}` fallará por violación de FK hasta que se resuelva esto** — o replicando el patrón `*Api`/`*Mapper`/`*SyncManager` para ambas entidades, o sembrando en el backend los mismos ids fijos que ya usa la app (más simple, pero ata el backend a datos de ejemplo del cliente Kotlin). No se resolvió en esta rama.

### Aceptación de Entrega: sincronización vs. análisis de calidad
`RegistrarAnalisisViewModel` solo mueve una entrega a `Aceptada`/`Rechazada` cuando el análisis da `FueraDeRango` o `Adulterada`; cuando da `Normal` (el caso más común) **no hace nada** — la entrega se queda en `Pendiente`. Antes de esta rama, el único mecanismo que sacaba esas entregas del limbo era el simulador local de sincronización (`aceptarPendientes()`, bulk, sin mirar si hubo análisis). Esta rama preserva exactamente ese comportamiento —una entrega `Pendiente` pasa a `Aceptada` cuando el servidor confirma su sincronización con 2xx (`EntregaRepository.marcarSincronizada`)— solo cambiando el disparador de "simulado" a "confirmación real". **No se resolvió el acoplamiento de fondo**: si el negocio espera que "aceptada" dependa del resultado del análisis de calidad (no de si ya viajó al servidor), `RegistrarAnalisisViewModel` necesita manejar explícitamente el caso `Normal` en vez de dejarlo en `Unit`, y la sincronización dejaría de decidir el estado de negocio de la entrega.

### Zona horaria en Proveedor (bug corregido, con alcance acotado)
`SqlProveedorRepository.ahora()` usaba la zona horaria del dispositivo para marcar ediciones locales pendientes, mientras el backend siempre devuelve `actualizado_en` en UTC — la comparación de "el más reciente gana" podía darle la razón al lado equivocado en cualquier dispositivo fuera de UTC. Corregido (`TimeZone.UTC`) con tests que fijan el reloj de la JVM a `America/Lima` y fallan sin el fix. El mismo patrón (`Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())`) sigue sin tocar en `SqlRutaRepository.kt` y en varios `ViewModel` para timestamps de eventos de negocio (fecha de análisis, pago, cancelación) — no son parte de ninguna comparación de sincronización hoy, así que no se corrigieron.

### Android — release nunca usa cleartext ni el host de desarrollo
`androidApp/src/debug/` agrega `network_security_config.xml` (`cleartextTrafficPermitted="true"`) referenciado solo desde `src/debug/AndroidManifest.xml`. Verificado que release no lo hereda comparando los manifests fusionados:
```
./gradlew :androidApp:processDebugMainManifest :androidApp:processReleaseMainManifest
# debug:   androidApp/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml
#          → trae android:networkSecurityConfig="@xml/network_security_config"
# release: androidApp/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml
#          → no trae networkSecurityConfig ni usesCleartextTraffic
```
**El APK de debug no debe distribuirse como versión final** — solo el release usa HTTPS (`BuildConfig.RELEASE_API_BASE_URL`, exigida explícitamente HTTPS en `NetworkConfigAndroid.kt`; si falta o no es HTTPS, la app arranca igual pero la sincronización queda inhabilitada con un aviso claro en logs, nunca cae al host de desarrollo).

### Backend — plan para cuando se resuelva su control de versiones
`D:\acopio-web\acopio-webvj\acopio-web` no es un repositorio git (confirmado, sin `.git` en ningún nivel bajo `D:\acopio-web`) — no se le hizo ningún cambio en esta fase. Plan para el endpoint `POST/PUT /api/entregas` cuando se resuelva: `GuardarEntregaApiRequest` (FormRequest, validación por variante de `estado_tipo`), `Application/Entregas/GuardarEntrega` (caso de uso con `updateOrCreate` por id, mismo patrón que `GuardarProveedor`), `EntregaResource`, ruta, y `EntregaApiTest` (Feature test) cubriendo alta, reenvío idempotente del mismo id, validación por variante de estado, y el error de FK cuando `centro_acopio_id`/`proveedor_id` no existen. **Hacer una copia de respaldo del proyecto antes de tocarlo**, dado que no tiene control de versiones.

### Proveedor — un 4xx de datos ya no bloquea el resto de la cola (bug corregido, sin UI todavía)
`ProveedorSyncManager` no distinguía error de datos (422, id mal formado, etc.) de error transitorio: cualquier `ValidacionRemotaException` escapaba del `forEach` del push y abortaba también la fase de pull completa, ciclo tras ciclo, sin ninguna señal visible — no existía un `marcarErrorSincronizacion` para Proveedor como sí lo hay para Entrega. Corregido con el mismo patrón que `EntregaSyncManager`: `ProveedorEntity.errorSincronizacion` (migración `5.sqm`), `ProveedorRepository.marcarErrorSincronizacion`/`reintentarSincronizacion`/`observarConErrorDeSincronizacion`, y un `try/catch` por ítem en `ProveedorSyncManager` que solo corta el ciclo para los casos realmente transitorios (`ValidacionRemotaException.esErrorDeDatos == false`).

**Sin botón "Reintentar" en la UI** (alcance aprobado explícitamente sin esa parte): `ColaEnvioUiState.proveedoresPendientes` sigue siendo solo un contador (`Int`), no una lista por ítem como `outbox` de Entrega — un proveedor marcado con error queda invisible para quien usa la app, aunque ya no bloquee a los demás. Para tener paridad completa con Entrega (`EntregaRow` + `ColaEnvioViewModel.onReintentarClick`) hace falta: exponer `observarConErrorDeSincronizacion()` en `ColaEnvioUiState`, una fila de Proveedor en la Cola de envío con su motivo, y el botón correspondiente.

**Numeración de migraciones SQLDelight:** la próxima migración disponible es `6.sqm` (esta rama ya usó `5.sqm` para `errorSincronizacion` de Proveedor) — cualquier trabajo futuro que necesite alterar el esquema (por ejemplo, una bitácora de auditoría) debe partir de ahí, no de `5.sqm`.

## 11. Validaciones de dominio perdidas en el commit `ec35c08` — restaurar una por una

`ec35c08` ("Actualiza el proyecto a la versión actual (reemplaza versión anterior)") trajo una versión mucho más avanzada del proyecto sobre un checkpoint temprano (`ec35c08^`, solo modelo de dominio, sin persistencia/sync/UI). Al importarla, **8 `data class` del dominio perdieron su bloque `init { require(...) }`** — validación de invariantes que sí tenían en `ec35c08^` y que `docs/modelo-dominio.md` (en esa misma versión anterior) documentaba como decisión de diseño deliberada. Los 3 archivos de test que las cubrían (`ProveedorAcopiadorTest.kt`, `AnalisisCalidadTest.kt`, `ReunionAsistenciaTest.kt`) se borraron en el mismo commit, y `EntregaTest.kt` perdió el caso que probaba la suya — no quedó ningún test roto colgando: la remoción fue coordinada, código y test a la vez. No investigado por qué (podría ser que la versión importada vino de otro origen que nunca tuvo esas guardas). Detalle completo y evidencia del diff en el historial de conversación de esta rama.

**No restaurar todas de una vez.** Antes de agregar cada `init { require(...) }` de vuelta, verificar que ningún seed ni formulario de la app la violaría hoy (un `require` que hoy rompería el seed de arranque tumbaría la app al primer inicio). Restaurar de a una, con su test, empezando por la que tenga menor superficie de impacto:

| Clase | Invariante perdida |
|---|---|
| `Acopiador.kt` | nombre no vacío, ≥1 sector asignado |
| `AnalisisCalidad.kt` | entregaId/tecnicoId/fecha no vacíos |
| `Asistencia.kt` | reunionId/actorId no vacíos |
| `CentroAcopio.kt` | nombre no vacío, capacidad > 0 |
| `Entrega.kt` | proveedorId/centroAcopioId no vacíos, turno no vacío, volumen > 0 |
| `Notificacion.kt` | destinatarioId/mensaje no vacíos |
| `Proveedor.kt` | nombre/documento/sector no vacíos |
| `Reunion.kt` | tema no vacío, horas dentro de 0..1439 y fin > inicio |
