# Hoja de ruta por fases

Cada fase requiere aprobación expresa antes de iniciar la siguiente. Fases 0 y 1 revisadas documentalmente; Fase 2 autorizada e implementada el 2026-12-06, con build y 30 pruebas JVM correctas. La validación general manual, visual e instrumentada de las fases se acumula hasta Fase 6 por decisión del usuario; no se presenta como ejecutada. Fase 3 y las POC no están autorizadas ni se iniciaron.

| Fase | Objetivo y alcance | Dependencias | Criterios de aceptación |
| --- | --- | --- | --- |
| 0 — Investigación técnica | Inspeccionar base, compilar, investigar WhatsApp y almacenamiento, priorizar sonido, documentar decisiones y POC. | Proyecto y acceso a fuentes. | Siete documentos, fuentes fechadas, resultados reales, matriz de viabilidad y bloqueos explícitos. Ninguna integración presentada como probada. |
| 1 — Fundamentos del proyecto | Recursos en español, tema claro/oscuro/automático, navegación mínima, estructura necesaria, estado y DI proporcionales. Revisar Auto Backup para privacidad local. | Revisión y aprobación de Fase 0. | Base compilable, temas persistidos y pruebas relevantes; sin clases de relleno ni dependencias anticipadas. |
| 2 — Administrador de stickers | Room, medios privados deduplicados, importación manual, biblioteca, nombres, favoritos, etiquetas, búsqueda, selección y paquetes muchos a muchos. | Fase 1; resolver modelo y consistencia disco/DB. | Importar repetido no duplica bytes; borrar paquete conserva stickers; medios se reproducen solo al pulsar. Sin límites locales artificiales. |
| 3 — Integración con WhatsApp | POC-01 y POC-03 primero; después proveedor, validación, selección de cliente, exportaciones estáticas, estado y actualización de paquetes propios; escaneo autorizado y avisos. | Fase 2, permiso de revisión del alcance y POC aprobadas. | Paquete real agregado a ambos clientes; errores claros; sin escribir originales; acceso revocado recuperable; no prometer tiempo real ni favoritos internos. |
| 4 — Editor estático | Recorte/rotación/tamaño, texto/emojis/bordes; conservar fondo y borrado manual; seleccionar solución local para eliminación automática. Borradores recuperables y edición como copia. | Fase 2, integración estática validada, evaluar modelo de segmentación y licencia. | Original intacto; tres opciones de fondo independientes; derivado válido y calidad evaluada; recuperación tras interrupción. No declarar eliminación automática lista sin validar el modelo. |
| 5 — Editor animado | POC-02 primero; GIF/video a WebP animado, recorte temporal, vista previa y optimización. | Fase 4, codificador y extracción de frames validados antes de comprometer pipeline. | Salidas válidas en ambos clientes, sin mezcla en paquetes; límites de duración/tamaño y memoria comprobados en fixtures y dispositivo. |
| 6 — Editor sonoro | POC-04 antes de prometer transporte; importar/grabar/extraer/editar audio y sincronizar composiciones locales. | Fase 5 para imagen animada; audio local independiente del soporte externo. | Sonido local y recuperación probados; exportación sonora solo si aparece contrato oficial y supera POC. Si no aparece, fase puede aprobarse como editor local con integración externa explícitamente pendiente. |
| 7 — Finalización, respaldos, papelera, optimización y documentación | ZIP completo, restauración combinada, papelera de 30 días, robustez, accesibilidad, rendimiento y preparación de portafolio. | Modelo estable de fases anteriores; resolver licencia propia. | Restauración idempotente con metadatos/relaciones, purga segura sin borrar medios referenciados, errores de espacio y ZIP manejados, documentación fiel y revisión de privacidad. |

## Cierre de Fase 2 y validación acumulada

Implementados Room v1 con esquema exportado, medios privados y SHA-256, importación SAF individual/múltiple cancelable, biblioteca y detalle, favoritos, etiquetas y paquetes muchos a muchos con reordenamiento. Eliminación de paquetes conserva biblioteca; la eliminación de stickers se mantiene pendiente hasta la papelera de Fase 7. ImageDecoder evita un motor multimedia adicional. Estado y límites en ARCHITECTURE.md.

Compiladas aplicación y suite instrumentada; ejecutadas 30 pruebas JVM, sin fallos. La suite de Room y los recorridos SAF/animación/accesibilidad/API 30 se ejecutarán en Fase 6 por decisión expresa del usuario, junto con las pruebas generales pendientes de Fase 1. Plan en PHASE_2_VALIDATION.md.

Antes de Fase 3: revisión y autorización expresa del usuario, aprobación específica de las POC correspondientes y preservación de la separación entre paquetes locales y perfiles externos. No tratar la compilación de Fase 2 como evidencia de compatibilidad con WhatsApp.

## Puertas de decisión

- POC-01 valida el contrato de exportación antes de consolidar el proveedor de producción.
- POC-03 valida acceso real a Android/media antes de comprometer sincronización automática.
- POC-02 valida codificación WebP animada y presupuestos antes de elegir wrappers nativos.
- POC-04 se reevalúa al comienzo de Fase 6 o ante documentación oficial nueva. El resultado negativo es válido; no autoriza sustituirlo por bots o sesiones externas.
- El esquema de medios de Fase 2 reservará asociaciones visual/audio sin implementar un protocolo sonoro externo.

Los criterios que dependan de terceros se registrarán por versión de Android, cliente y dispositivo. No se sustituye evidencia real por pruebas unitarias ni por afirmaciones de proyectos de terceros.
