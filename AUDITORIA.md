# Auditoría nocturna autónoma — AcopioLeche

- Fecha de inicio: 2026-09-22
- Rama: `auditoria/2026-09-22`
- Commit base (develop): `5eaf0703221e4298509f65704cc47fdb90cafd8e`
- Alcance: solo `D:\acopio\acopio-repo`. No se tocó `D:\acopio\acopio` ni `D:\acopio\acopio-webvj`.

## Hallazgos

| # | Área | Hallazgo | Severidad | Estado | Commit | Evidencia |
|---|------|----------|-----------|--------|--------|-----------|
| 1 | Fase 1 - build | Línea base: `:shared:allTests :androidApp:assembleDebug :androidApp:lintDebug` → BUILD SUCCESSFUL, 0 tests fallidos, 0 errores de lint. | baja | omitido (nada que corregir) | - | `.baseline-build.log` (borrado al cierre) |
| 2 | Fase 1 - lint | 13 warnings de lint, todos cosméticos: `IconLauncherShape`(5)/`IconLocation`(1) sobre el ícono adaptativo, `UseTomlInstead`(7) sugiriendo mover versiones a `libs.versions.toml`. Sin riesgo real (no son de API level, recursos faltantes ni ciclo de vida). | baja | omitido (cosmético, regla explícita de no perseguir estos warnings) | - | `androidApp/build/reports/lint-results-debug.sarif` |
| 3 | Fase 1 - estático | Barrido de `!!`, `catch{}` vacío, `runBlocking` fuera de tests, `println`/logs con datos sensibles, credenciales/URLs hardcodeadas: sin hallazgos. El único `!!` (ProveedoresScreen.kt:209) está justo después de un `filter { latitud != null && longitud != null }`, es seguro. | - | omitido (no hay defecto) | - | grep sobre `androidApp/src`, `shared/src` |
| 4 | Fase 6 (detectado en Fase 1) - seguridad | `androidApp/src/main/AndroidManifest.xml:12` tiene `android:allowBackup="true"`, permitiendo `adb backup`/backup en la nube de la base local (proveedores, entregas, usuarios con hash). El cleartext HTTP ya está correctamente aislado a `src/debug` (`network_security_config.xml`), no aplica a release. | media | pendiente (se corrige en Fase 6) | - | `androidApp/src/main/AndroidManifest.xml:12`, `androidApp/build/reports/lint-results-debug.sarif` (`InsecureBaseConfiguration` es debug-only, no es hallazgo) |
