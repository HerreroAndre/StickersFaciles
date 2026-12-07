# Hoja de ruta por fases

Cada fase requiere aprobación expresa antes de iniciar la siguiente. Fases 0 y 1 revisadas documentalmente; Fase 2 autorizada e implementada el 2026-12-06, con build y 30 pruebas JVM correctas. La validación general manual, visual e instrumentada de las fases se acumula hasta Fase 6 por decisión del usuario; no se presenta como ejecutada. Fase 2 aprobada documentalmente. El usuario informa pruebas puntuales satisfactorias de 3A y autoriza exclusivamente 3B, ya implementada. Dispositivo, Android, versiones y desglose no proporcionados. La verificación general real de 3B sigue pendiente de Fase 6. 3C y 3D no están autorizadas.

| Fase | Objetivo y alcance | Dependencias | Criterios de aceptación |
| --- | --- | --- | --- |
| 0 — Investigación técnica | Inspeccionar base, compilar, investigar WhatsApp y almacenamiento, priorizar sonido, documentar decisiones y POC. | Proyecto y acceso a fuentes. | Siete documentos, fuentes fechadas, resultados reales, matriz de viabilidad y bloqueos explícitos. Ninguna integración presentada como probada. |
| 1 — Fundamentos del proyecto | Recursos en español, tema claro/oscuro/automático, navegación mínima, estructura necesaria, estado y DI proporcionales. Revisar Auto Backup para privacidad local. | Revisión y aprobación de Fase 0. | Base compilable, temas persistidos y pruebas relevantes; sin clases de relleno ni dependencias anticipadas. |
| 2 — Administrador de stickers | Room, medios privados deduplicados, importación manual, biblioteca, nombres, favoritos, etiquetas, búsqueda, selección y paquetes muchos a muchos. | Fase 1; resolver modelo y consistencia disco/DB. | Importar repetido no duplica bytes; borrar paquete conserva stickers; medios se reproducen solo al pulsar. Sin límites locales artificiales. |
| 3A — Pruebas de concepto | Laboratorio solo debug; POC-01 de paquete estático propio y POC-03 de acceso/importación SAF. | Fase 2 aprobada y autorización específica, ya concedidas. | Implementación preparada, build/tests e aislamiento release correctos; validación posterior por dispositivo/cliente, incluyendo negativos, sin asumir aprobación por compilar. |
| 3B — Importación y sincronización | Fuentes autorizadas, persistencia y revocación, candidatos, detección diferida y avisos según alcance acordado. | Evidencia de POC-03, revisión de limitaciones/alternativas y autorización expresa. | Implementada con Room v2, candidatos persistidos, lotes recuperables, WorkManager, avisos y selección explícita. Build y 55 pruebas JVM correctos; instrumentadas compiladas, no ejecutadas. Periodicidad/avisos reales pendientes de Fase 6, sin garantía de tiempo real. |
| 3C — Exportación definitiva | Snapshots de paquetes propios, proveedor, perfiles, selección de cliente y actualizaciones verificables. | Evidencia de POC-01 y autorización expresa. | Alta/envío/estado/actualización reales por cliente; independencia de biblioteca y límites externos. No iniciada. |
| 3D — Administración de integraciones | Gestión de accesos, estados, fuentes y paquetes externos propios. | Integraciones anteriores revisadas y autorización expresa. | Estado desconocido explícito, desvinculación segura y administración sin acceso a DB ajenas. No iniciada. |
| 4 — Editor estático | Recorte/rotación/tamaño, texto/emojis/bordes; conservar fondo y borrado manual; seleccionar solución local para eliminación automática. Borradores recuperables y edición como copia. | Fase 2, integración estática validada, evaluar modelo de segmentación y licencia. | Original intacto; tres opciones de fondo independientes; derivado válido y calidad evaluada; recuperación tras interrupción. No declarar eliminación automática lista sin validar el modelo. |
| 5 — Editor animado | POC-02 primero; GIF/video a WebP animado, recorte temporal, vista previa y optimización. | Fase 4, codificador y extracción de frames validados antes de comprometer pipeline. | Salidas válidas en ambos clientes, sin mezcla en paquetes; límites de duración/tamaño y memoria comprobados en fixtures y dispositivo. |
| 6 — Editor sonoro | POC-04 antes de prometer transporte; importar/grabar/extraer/editar audio y sincronizar composiciones locales. | Fase 5 para imagen animada; audio local independiente del soporte externo. | Sonido local y recuperación probados; exportación sonora solo si aparece contrato oficial y supera POC. Si no aparece, fase puede aprobarse como editor local con integración externa explícitamente pendiente. |
| 7 — Finalización, respaldos, papelera, optimización y documentación | ZIP completo, restauración combinada, papelera de 30 días, robustez, accesibilidad, rendimiento y preparación de portafolio. | Modelo estable de fases anteriores; resolver licencia propia. | Restauración idempotente con metadatos/relaciones, purga segura sin borrar medios referenciados, errores de espacio y ZIP manejados, documentación fiel y revisión de privacidad. |

## Cierre de Fase 2 y validación acumulada

Implementados Room v1 con esquema exportado, medios privados y SHA-256, importación SAF individual/múltiple cancelable, biblioteca y detalle, favoritos, etiquetas y paquetes muchos a muchos con reordenamiento. Eliminación de paquetes conserva biblioteca; la eliminación de stickers se mantiene pendiente hasta la papelera de Fase 7. ImageDecoder evita un motor multimedia adicional. Estado y límites en ARCHITECTURE.md.

Compiladas aplicación y suite instrumentada; ejecutadas 30 pruebas JVM, sin fallos. La suite de Room y los recorridos SAF/animación/accesibilidad/API 29/30 se ejecutarán en Fase 6 por decisión expresa del usuario, junto con las pruebas generales pendientes de Fase 1. Plan en PHASE_2_VALIDATION.md.

El usuario informó pruebas puntuales satisfactorias de 3A y autorizó 3B; el desglose por cliente/dispositivo sigue desconocido y queda registrado en PHASE_3A_VALIDATION.md. Fase 3B implementada con verificación automática; nuevos recorridos de dispositivo acumulados en PHASE_3B_VALIDATION.md. Antes de 3C: revisión y autorización expresa. Ninguna compilación demuestra comportamiento periódico, entrega de avisos ni compatibilidad de exportación.

## Puertas de decisión

- POC-01 valida el contrato de exportación antes de consolidar el proveedor de producción.
- POC-03 valida acceso real a Android/media antes de comprometer sincronización automática.
- POC-02 valida codificación WebP animada y presupuestos antes de elegir wrappers nativos.
- POC-04 se reevalúa al comienzo de Fase 6 o ante documentación oficial nueva. El resultado negativo es válido; no autoriza sustituirlo por bots o sesiones externas.
- El esquema de medios de Fase 2 reservará asociaciones visual/audio sin implementar un protocolo sonoro externo.

Los criterios que dependan de terceros se registrarán por versión de Android, cliente y dispositivo. No se sustituye evidencia real por pruebas unitarias ni por afirmaciones de proyectos de terceros.
