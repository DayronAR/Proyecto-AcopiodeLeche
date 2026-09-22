package pe.edu.upeu.acopioleche.data.remote.v1

/**
 * Base URL de `/api/v1` (login + bajada, `docs/api-contrato.md`). Distinta de
 * [pe.edu.upeu.acopioleche.data.remote.NetworkConfig.baseUrl] a propósito: esta API convive con
 * el piloto sin versión (`/api/proveedores`), no lo reemplaza — ver la nota de "Convenciones
 * generales" en el contrato. Cada plataforma la fija en `ServiceLocator.init(...)`, igual que la
 * base URL del piloto.
 */
object NetworkConfigV1 {
    var baseUrl: String = "http://10.0.2.2:8000/api/v1"
}
