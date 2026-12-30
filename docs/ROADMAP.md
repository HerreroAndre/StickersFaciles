# Hoja de ruta por fases

## Plan vigente — Autorización exclusiva 7C

7A aprobada documentalmente. El usuario aplaza expresamente7B, copias ZIP; se conserva pendiente sin implementarla ni retirarla de esta planificación. Testing manual del usuario.

| Etapa | Estado y autorización |
| --- | --- |
| 7A | Papelera/restauración/eliminación segura implementadas; aprobación documental, recorridos físicos pendientes |
| 7B | Copias ZIP/restauración general: aplazada por decisión expresa del usuario |
| 7C | Implementada y cierre automático correcto:500JVM, debug/release/aislamiento, Lint0errores132advertencias; instrumentadas solo compiladas. Única autorizada, informe PHASE_7C_VALIDATION.md |
| 8A | Auditoría visual e identidad: no autorizada |
| 8B | Rediseño general: no autorizado |
| 9 | Correcciones/optimización/documentación final: no autorizada |

Mantener pendientes anteriores y protecciones de7A. No iniciar otra etapa sin autorización expresa. Detenerse al finalizar7C.

## Plan histórico — Autorización exclusiva 7A

6C.4 aprobada documentalmente:448JVM y cierre automático correcto; pendientes físicos conservados. 7A implementa papelera30d, restauración, eliminación segura y mantenimiento diferido, con Room7 y migración explícita. Informe PHASE_7A_VALIDATION.md y evidencia tools/phase-7a-verification.txt. Las pruebas manuales quedan a cargo del usuario.

| Etapa | Estado y autorización |
| --- | --- |
| 7A | Única autorizada: papelera, restauración y eliminación segura; cierre automatizado en informe7A |
| 7B y resto de7 | No autorizados; ZIP, restauración general y gestión adicional de almacenamiento pendientes |
| 8A | Auditoría visual e identidad; no autorizada |
| 8B | Rediseño general UX/UI; no autorizado |
| 9 | Correcciones, optimización y documentación final; no autorizada |

No ejecutar otra etapa sin aprobación expresa. Conservar pendientes de PHASE_6C_TEST_PLAN.md; no se declaran realizados por compilar. Detenerse al finalizar7A.

## Plan histórico — Autorización exclusiva 6C.4

Cierre automático de6C.3 comprobado antes de iniciar:415JVM, debug/release/aislamiento correctos, instrumentadas solo compiladas, Lint0errores/133advertencias. Correcciones del usuario conservadas; incidentes físicos de exportación y selector pendientes de evidencia.

6C.4 incorpora reutilización de accesos, MediaStore acotado/opcional, SAF recuperable y recepción compartida con revisión, asociación sonora explícita y Biblioteca/candidatos existentes. El testing manual lo realiza el usuario; no se ejecutan dispositivos ni se promete acceso a recursos privados. Informe PHASE_6C4_VALIDATION.md.

| Etapa | Alcance y autorización |
| --- | --- |
| 6C.3 | Cierre automatizado comprobado; pruebas físicas pendientes |
| 6C.4 | Única autorizada e implementada:448JVM/cierre automático correcto; pruebas físicas pendientes |
| 7 | Papelera, ZIP, restauración y almacenamiento; no iniciada |
| 8A | Auditoría visual e identidad; no iniciada |
| 8B | Rediseño general UX/UI; no iniciado |
| 9 | Correcciones, optimización y documentación final; no iniciada |

Conservar todos los recorridos de PHASE_6C_TEST_PLAN.md. Detenerse al finalizar6C.4. Los planes siguientes son históricos.

## Plan histórico — Autorización exclusiva 6C.3

6C.2 aprobada documentalmente a nivel de implementación; calidad/inferencia/rendimiento físicos pendientes y animado experimental. 6C.3 audita y corrige exportaciones. Al19/12 secuencia automática383JVM/debug/release/aislamiento/Lint0errores133advertencias correcta. Logcat del usuario confirma rechazoConsumer tras publicación y solicitud de sonido; causa física pendiente. No se declara resuelto por compilar ni se avanza a6C.4.

Revisión29/12 dentro de6C.3: intentos1/2 stickers autorizados con aceptación externa pendiente, paso1 por paquete de origen y diagnósticoOpus preciso; tope10 paquetes conservado tras aclaración. TrasEOS23:01, finalizaciónOgg nativo propio implementada y hostPCM idéntico; Android/clientes pendientes. Verificación407JVM/debug/release/aislamiento correcta, instrumentadas solo compiladas, Lint0errores/133advertencias. Rechazo sonoro aún pendiente; ninguna etapa posterior iniciada.

Revisión30/12 dentro6C.3: optimización de resolución de decode/pasadas deaudio y modal de progreso real por etapa; investigación de alternativasFPS, sin nueva política temporal ni benchmarkAndroid. 415JVM, debug/release/aislamiento correctos, instrumentadas solo compiladas, Lint0errores/133advertencias. No se inicia otra fase.

| Etapa | Alcance y estado |
| --- | --- |
| 6C.3 | Auditoría/corrección de exportaciones WhatsApp; única autorizada |
| 6C.4 | Detección, vinculación e importación WhatsApp; no autorizada |
| 7 | Papelera, ZIP, restauración y almacenamiento; no autorizada |
| 8A | Auditoría visual e identidad; no autorizada |
| 8B | Rediseño general UX/UI; no autorizada |
| 9 | Correcciones, optimización y documentación final; no autorizada |

Testing manual del usuario; verificaciones automatizadas y compilación de instrumentadas por el agente, sin ejecutarlas. Conservar inventario pendiente y evidencia anterior. No iniciar6C.4. Los planes siguientes son históricos y no sustituyen esta autorización.

## Plan histórico — Autorización exclusiva 6C.2

6C.1 revisada y aprobada documentalmente. 6C.2 implementa motor de fondo estático en producción y recorrido animado EXPERIMENTAL por fotograma, historial y borradoresv5; inferencia/calidad/rendimiento físicos pendientes. No se declara finalizada la calidad animada. Informe PHASE_6C2_VALIDATION.md. No avanzar a6C.3.

| Etapa | Estado vigente |
| --- | --- |
| 6C.1 | Exportación sonora habilitada; aprobación documental; compatibilidad física pendiente |
| 6C.2 | Única etapa autorizada; integración disponible para testing manual, animación experimental |
| 6C.3 | Vinculación/detección/importación; no autorizada |
| 7 | Papelera/ZIP/restauración/almacenamiento; no autorizada |
| 8A | Identidad gráfica; no autorizada |
| 8B | Rediseño UX/UI; no autorizada |
| 9 | Correcciones/optimización/documentación; no autorizada |

Testing manual a cargo del usuario durante todas las etapas. Inventario PHASE_6C_TEST_PLAN.md conservado y ampliado sin ejecutar. SAF/WorkManager/contratoWhatsApp/Roomv6 intactos. Los planes siguientes son históricos y quedan subordinados a este estado.

## Plan histórico — Autorización exclusiva 6C.1

6C.1 implementada y habilitada; cierre automatizado correcto: 306 JVM, debug/release/aislamiento, instrumentadas solo compiladas y Lint0 errores/138 advertencias. Compatibilidad física pendiente del usuario. Informe PHASE_6C1_VALIDATION.md. Detenido en6C.1.

6B revisada y aprobada documentalmente. El usuario autoriza habilitar exportación sonora para utilización y pruebas manuales; no equivale a compatibilidad física verificada. Se prioriza completar funcionalidades antes del rediseño. Testing manual a cargo del usuario durante todas las etapas; Codex ejecuta verificaciones automatizadas y compila instrumentadas sin ejecutarlas. PHASE_6C_TEST_PLAN.md conserva todos los recorridos pendientes.

| Etapa | Alcance | Autorización |
| --- | --- | --- |
| 6C.1 | Finalización y habilitación de exportación sonora oficial | Única etapa autorizada actualmente |
| 6C.2 | Finalización de eliminación automática del fondo | Pendiente de autorización |
| 6C.3 | Finalización de vinculación, detección e importación WhatsApp | Pendiente de autorización |
| 7 | Papelera, ZIP, restauración y gestión de almacenamiento | Pendiente de autorización |
| 8A | Auditoría visual e identidad gráfica | Pendiente de autorización |
| 8B | Rediseño UX/UI general | Pendiente de autorización |
| 9 | Correcciones del testing manual, optimización y documentación final | Pendiente de autorización |

No modificar segmentación, SAF, WorkManager ni avanzar a otras etapas en 6C.1. Los apartados siguientes son históricos: sus bloqueos de publicación y numeración 6C/6D quedan sustituidos por este plan.

## Estado vigente — Fase 6B autorizada e implementada
6A revisada y aprobada documentalmente. 6B integra Sonido en el editor compartido, borradoresv4 compatibles y Biblioteca, y prepara snapshotsRoom6/proveedor oficial. La publicación sonora permanece bloqueada centralmente hasta POC-04 física y aprobación expresa. Grabador genérico/RECORD_AUDIO autorizados enproducción; laboratorios/ML siguendebug. Verificación final correcta: 273 JVM, debug/release/aislamiento, instrumentadas solo compiladas y Lint 0 errores/136 advertencias. Detalle en PHASE_6B_VALIDATION.md. Detenido al finalizar 6B.

6C (testing general) no iniciada: inventario preparado en PHASE_6C_TEST_PLAN.md. 6D (rediseño) y7 (ZIP/papelera) no iniciadas ni autorizadas. No se promueve segmentación ni se modifican SAF/WorkManager. Los apartados siguientes conservan el estado histórico.

## Estado vigente 2026-12-13 — Cierre automático exclusivo 6A

5B revisada y aprobada documentalmente. Fase 6 dividida expresamente:
- **6A:** motor sonoro e investigación oficial/POC-04 debug implementados y recuperados; 239 JVM, debug/release/aislamiento correctos, instrumentadas solo compiladas, Lint 0 errores/130 advertencias. Evidencia Opus host real; codecs/reproducción Android y aceptación Consumer/Business pendientes. Informe PHASE_6A_VALIDATION.md. Detenido en este límite.
- **6B:** editor sonoro e integración definitiva; requiere autorización posterior.
- **6C:** testing funcional general y correcciones; pendiente, no ejecutado en6A.
- **6D:** rediseño visual y simplificación; pendiente, no iniciado.

La API sonora fue publicada oficialmente desde10/12/2026; reemplaza el bloqueo histórico, pero no acredita compatibilidad física de Consumer/Business. Mantener Room v5, proveedor/snapshots de producción y todos los motores anteriores. No promover segmentación ni modificar SAF/WorkManager. Pendientes acumulados 3E/4B/5A/5B/exportaciones se conservan para6C; UX para6D. Las secciones siguientes son registros históricos y no autorizan otras subfases.

## Estado actual 2026-12-10

Fase 5A aprobada documentalmente; Fase 5B autorizada e implementada: editor animado compartido, guía/línea temporal/reproducción/herramientas/capas/borradores v3, guardado en Biblioteca y exportación/administración animada mediante proveedor único. Room v5 con migración no destructiva 4→5 y esquemas anteriores conservados. Verificación completa correcta: 182 JVM aprobadas, Lint 0 errores/119 advertencias, instrumentadas solo compiladas y aislamiento release/ML/proveedor correcto. Sin dependencias nuevas ni cambios de SAF/segmentación. Informe PHASE_5B_VALIDATION.md.

Validación física, calidad/rendimiento/precisión MP4, aceptación/caché de clientes, incidente SAF 3E, adopción 4B y simplificación visual pendientes de Fase 6, que no se inicia sin autorización expresa. Eliminación de fondo animado y audio siguen fuera del alcance. Los registros siguientes conservan la cronología anterior.

## Registro 5A — 2026-12-09

Fase 5A autorizada expresamente: motor GIF/MP4 compatible/WebP animado y POC-02 debug recuperados y completados después del corte. Secuencia completa correcta, 162 JVM aprobadas, Lint 0 errores/108 advertencias, instrumentadas solo compiladas y aislamiento release comprobado. WebP host real 3 frames/400 ms/alfa verificados; codecs, calidad y recursos Android pendientes de Fase 6. Room v4 y funciones previas conservadas. Fase 5B (editor animado e integración definitiva) no autorizada. Ver [PHASE_5A_VALIDATION.md](PHASE_5A_VALIDATION.md). Segmentación física 4B y SAF 3E siguen pendientes; no son prerrequisitos para continuar el motor local por decisión expresa del usuario.

Los apartados siguientes conservan la cronología anterior; sus afirmaciones sobre falta de autorización de Fase 5 quedaron sustituidas por esta autorización exclusiva de 5A.

Fase 4A manual aprobada; 4B continúa exclusivamente como experimento Android debug autorizado con U2NETP/LiteRT CPU empaquetados. Implementados preview/comparación/Aplicar/Cancelar, máscara base restaurable, historial y borradores v1/v2 compatibles. Build debug/release, 132 JVM (0 fallidas/omitidas), instrumentadas compiladas y aislamiento correctos; Lint 0 errores/102 advertencias. **Pendientes inferencia/calidad/recursos/offline en el teléfono y aprobación del usuario antes de habilitar ML en release o cerrar 4B.** La DLL ONNX Windows no es prerrequisito de este experimento. Fase 5 no iniciada ni autorizada. SAF 3E y pruebas generales Fase 6 siguen pendientes. Ver [PHASE_4B_VALIDATION.md](PHASE_4B_VALIDATION.md).

La planificación/cronología siguiente conserva el registro anterior; prevalece este estado para 4B.

Cada fase requiere aprobación expresa antes de iniciar la siguiente. Fases 0 y 1 revisadas documentalmente; Fase 2 autorizada e implementada el 2026-12-06, con build y 30 pruebas JVM correctas. La validación general manual, visual e instrumentada de las fases se acumula hasta Fase 6 por decisión del usuario; no se presenta como ejecutada. Fase 2 aprobada documentalmente. El usuario informa pruebas puntuales satisfactorias de 3A y autoriza exclusivamente 3B, ya implementada. Dispositivo, Android, versiones y desglose no proporcionados. La verificación general real de 3B sigue pendiente de Fase 6. Fase 3B revisada documentalmente y aprobada; Fase 3C autorizada expresamente e implementada el 2026-12-07, con build completo, Lint/aislamiento release y 68 pruebas JVM aprobados; instrumentadas solo compiladas. Fase 3C revisada y aprobada. Fase 3D autorizada e implementada; verificación de cierre correcta, 84 JVM aprobadas y suites instrumentadas solo compiladas. Fase 4A manual revisada y aprobada. Fase 4B autorizada: Lint corregido (0 errores/98 advertencias), 116 JVM y build completo correctos; segmentación no incorporada por validación host bloqueada antes de inferir. Ver PHASE_4B_VALIDATION.md. Fase 5 no iniciada.

| Fase | Objetivo y alcance | Dependencias | Criterios de aceptación |
| --- | --- | --- | --- |
| 0 — Investigación técnica | Inspeccionar base, compilar, investigar WhatsApp y almacenamiento, priorizar sonido, documentar decisiones y POC. | Proyecto y acceso a fuentes. | Siete documentos, fuentes fechadas, resultados reales, matriz de viabilidad y bloqueos explícitos. Ninguna integración presentada como probada. |
| 1 — Fundamentos del proyecto | Recursos en español, tema claro/oscuro/automático, navegación mínima, estructura necesaria, estado y DI proporcionales. Revisar Auto Backup para privacidad local. | Revisión y aprobación de Fase 0. | Base compilable, temas persistidos y pruebas relevantes; sin clases de relleno ni dependencias anticipadas. |
| 2 — Administrador de stickers | Room, medios privados deduplicados, importación manual, biblioteca, nombres, favoritos, etiquetas, búsqueda, selección y paquetes muchos a muchos. | Fase 1; resolver modelo y consistencia disco/DB. | Importar repetido no duplica bytes; borrar paquete conserva stickers; medios se reproducen solo al pulsar. Sin límites locales artificiales. |
| 3A — Pruebas de concepto | Laboratorio solo debug; POC-01 de paquete estático propio y POC-03 de acceso/importación SAF. | Fase 2 aprobada y autorización específica, ya concedidas. | Implementación preparada, build/tests e aislamiento release correctos; validación posterior por dispositivo/cliente, incluyendo negativos, sin asumir aprobación por compilar. |
| 3B — Importación y sincronización | Fuentes autorizadas, persistencia y revocación, candidatos, detección diferida y avisos según alcance acordado. | Evidencia de POC-03, revisión de limitaciones/alternativas y autorización expresa. | Implementada con Room v2, candidatos persistidos, lotes recuperables, WorkManager, avisos y selección explícita. Build y 55 pruebas JVM correctos; instrumentadas compiladas, no ejecutadas. Periodicidad/avisos reales pendientes de Fase 6, sin garantía de tiempo real. |
| 3C — Exportación definitiva | Conversión estática, validación, metadatos/división, snapshots privados y publicados, proveedor de producción y selección de cliente. | 3B aprobada y autorización expresa ya concedida; informe satisfactorio de POC-01. | Implementada con Room v3 y conservación de originales. Build completo y 68 pruebas JVM correctos, aislamiento release comprobado; alta/envío/calidad/IPC reales e instrumentadas aplazados a Fase 6. Sin actualización avanzada, reservada a 3D. |
| 3D — Administración de integraciones | Administrador/detalle, diferencias con origen, actualización versionada, historial/restauración, retiro/plazas, reparación y observaciones/reintentos propios. | 3C revisada y aprobada; autorización expresa concedida. | Implementada con Room v4, recursos históricos conservados y proveedor multiversión. 84 JVM aprobadas y comprobación final debug/release/Lint/aislamiento correcta. Instrumentadas solo compiladas; refresco/caché/IPC reales pendientes de Fase 6. |
| 3E — Corrección de acceso | P0/P1/P2: diagnóstico acotado, SAF guiado por cliente/volumen, concesiones reutilizables, recuperación e importación puntual. Sin MediaStore, recepción compartida ni limpieza. | Auditoría revisada y aprobada; implementación autorizada expresamente. | Implementada y verificada automáticamente: 97 JVM aprobadas, debug/release/Lint/aislamiento correctos e instrumentadas solo compiladas; el fallo original requiere prueba puntual del usuario. Mantener Room v4, proveedor/exportación y laboratorio. Fase 4A manual revisada y aprobada. Fase 4B autorizada: Lint corregido (0 errores/98 advertencias), 116 JVM y build completo correctos; segmentación no incorporada por validación host bloqueada antes de inferir. Ver PHASE_4B_VALIDATION.md. Fase 5 no iniciada. |
| 4A — Editor estático manual | Editor no destructivo, herramientas, máscaras manuales, capas/historial, borradores y guardado como copia. | Autorizada; revisión documental aprobada por el usuario. | Implementada con 116 JVM y build correcto; validación general/nativa acumulada hasta Fase 6. |
| 4B — Segmentación y corrección técnica | Modelo general offline empaquetado solo tras validar pesos, artefacto e inferencia; corrección NewApi concreta. | Autorización expresa de 4B; 4A conservada. | Lint corregido y secuencia completa correcta, 116 JVM, 0 errores/98 advertencias. Candidatos/corpus preparados; inferencia host bloqueada al inicializar DLL. Sin modelo ni máscara automáticos de producción: fase incompleta, requiere decisión; no Fase 5. |
| 5A — Motor animado y POC-02 | Inspección GIF/MP4/WebP, tiempos reales, lectores, transformaciones, WebP animado, optimización y capacidades/guía. Laboratorio debug. | Autorización exclusiva concedida; 4A aprobada y validación física 4B diferida por el usuario. | Implementación recuperada, evidencia host independiente y pruebas preparadas; cierre automático y físico diferenciados en PHASE_5A_VALIDATION.md. |
| 5B — Editor animado e integración | Línea temporal, reproducción editada, herramientas/capas, historial/borradores v3, Biblioteca y exportación/administración animada. | 5A aprobada; autorización expresa concedida. | Implementada con Room v5, 182 JVM aprobadas, build/Lint/aislamiento correctos e instrumentadas solo compiladas. Calidad, recursos y compatibilidad real con clientes pendientes de Fase 6. |
| 6 — Editor sonoro | POC-04 antes de prometer transporte; importar/grabar/extraer/editar audio y sincronizar composiciones locales. | Fase 5 para imagen animada; audio local independiente del soporte externo. | Sonido local y recuperación probados; exportación sonora solo si aparece contrato oficial y supera POC. Si no aparece, fase puede aprobarse como editor local con integración externa explícitamente pendiente. |
| 7 — Finalización, respaldos, papelera, optimización y documentación | ZIP completo, restauración combinada, papelera de 30 días, robustez, accesibilidad, rendimiento y preparación de portafolio. | Modelo estable de fases anteriores; resolver licencia propia. | Restauración idempotente con metadatos/relaciones, purga segura sin borrar medios referenciados, errores de espacio y ZIP manejados, documentación fiel y revisión de privacidad. |

## Cierre de Fase 2 y validación acumulada

Implementados Room v1 con esquema exportado, medios privados y SHA-256, importación SAF individual/múltiple cancelable, biblioteca y detalle, favoritos, etiquetas y paquetes muchos a muchos con reordenamiento. Eliminación de paquetes conserva biblioteca; la eliminación de stickers se mantiene pendiente hasta la papelera de Fase 7. ImageDecoder evita un motor multimedia adicional. Estado y límites en ARCHITECTURE.md.

Compiladas aplicación y suite instrumentada; ejecutadas 30 pruebas JVM, sin fallos. La suite de Room y los recorridos SAF/animación/accesibilidad/API 29/30 se ejecutarán en Fase 6 por decisión expresa del usuario, junto con las pruebas generales pendientes de Fase 1. Plan en PHASE_2_VALIDATION.md.

El usuario informó pruebas puntuales satisfactorias de 3A y autorizó 3B; el desglose por cliente/dispositivo sigue desconocido y queda registrado en PHASE_3A_VALIDATION.md. Fase 3B implementada con verificación automática; nuevos recorridos de dispositivo acumulados en PHASE_3B_VALIDATION.md. 3B revisada y aprobada; 3C autorizada e implementada. 3C revisada y aprobada; 3D implementada. Fase 4 autorizada por el usuario después de la revisión documental de 3E; no equivale a validar el incidente SAF en dispositivo. Antes de Fase 5: revisión y autorización expresa. Ninguna compilación demuestra comportamiento periódico, entrega de avisos ni compatibilidad de exportación.

## Puertas de decisión

- POC-01 valida el contrato de exportación antes de consolidar el proveedor de producción.
- POC-03 valida acceso real a Android/media antes de comprometer sincronización automática.
- POC-02 valida codificación WebP animada y presupuestos antes de elegir wrappers nativos.
- POC-04 se reevalúa al comienzo de Fase 6 o ante documentación oficial nueva. El resultado negativo es válido; no autoriza sustituirlo por bots o sesiones externas.
- El esquema de medios de Fase 2 reservará asociaciones visual/audio sin implementar un protocolo sonoro externo.

Los criterios que dependan de terceros se registrarán por versión de Android, cliente y dispositivo. No se sustituye evidencia real por pruebas unitarias ni por afirmaciones de proyectos de terceros.
