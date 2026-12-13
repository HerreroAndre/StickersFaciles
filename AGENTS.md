# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 6A, autorizada tras aprobación documental de 5B: motor sonoro local e investigación oficial, grabación/importación/extracción/procesamiento/validación y POC-04 exclusivamente debug. Fase 6 se divide en 6A motor/POC, 6B editor/integración definitiva, 6C testing general y 6D rediseño/simplificación. No avanzar a 6B/6C/6D. Mantener API 29, Room v5 sin migraciones, originales, borradores v1/v2/v3, snapshots y proveedor de producción sin publicar sonido. No modificar SAF, WorkManager, U2NETP/LiteRT ni promover segmentación. No ZIP, papelera, purgas, limpieza general, nuevos source sets, servicios/cuentas/publicidad/permisos generales ni .gitignore. Grabación, RECORD_AUDIO y exportación sonora experimental exclusivamente debug. Sin commits, merges o push.
- Fases 5A y 5B aprobadas documentalmente: 162 y 182 JVM respectivamente; build/Lint/aislamiento correctos, 119 advertencias de Lint en 5B. Room v5 y editor/exportación estática y animada conservados. Mantener evidencia anterior, incluido verification-evidence.txt; autorización CRLF/LF de PrepareDebugModel no permite otros cambios de segmentación.
- Mantener pendientes físicos 3E/4B/5A/exportaciones y UX para 6C/6D. Ejecutar secuencia Gradle completa con Lint y aislamiento; instrumentadas solo compiladas. Evaluación técnica host acotada autorizada; no emuladores, instalaciones, exportaciones reales automáticas ni testing general. Distinguir implementación, validación estructural, decodificación y reproducción física. Detenerse al finalizar 6A.
- Recuperación 6A verificada automáticamente el 2026-12-13: 239 JVM, debug/release/aislamiento correctos, instrumentadas solo compiladas y Lint 0 errores/130 advertencias. Evidencia host Opus real separada; codecs/grabación/reproducción Android y clientes pendientes. Room v5, proveedor y evidencia previa conservados. Informe docs/PHASE_6A_VALIDATION.md. Detenerse en 6A; este cierre no autoriza 6B/6C/6D.
- No avanzar a otra fase ni ejecutar sus pruebas de concepto sin aprobación expresa del usuario.
- Antes de modificar código, leer README.md, docs/PROGRESS.md y los documentos de requisitos, arquitectura e investigación relevantes.
- No modificar archivos ajenos al alcance. Preservar cambios y buffers del usuario.
- No realizar commits, push, publicación ni vinculación de cuentas sin autorización.
- No dar por comprobada una integración externa sin evidencia suficiente: registrar fuente, fecha, versión, dispositivo y resultado cuando corresponda.

## Implementación futura

- Evitar sobreingeniería y duplicaciones; crear abstracciones y subdivisiones solo cuando tengan una responsabilidad real.
- Mantener un único módulo Android inicialmente, MVVM y separación entre presentación, dominio y adaptadores de datos por funcionalidad.
- Aislar WhatsApp del editor y de la persistencia. No imponer restricciones de exportación a toda la biblioteca.
- Utilizar dependencias estables, gratuitas y compatibles con API 29 y la cadena de herramientas existente. Justificar cambios de versiones y verificar licencias.
- Mantener todos los textos de interfaz en recursos de Android, en español. No reintroducir textos de ejemplo ni mensajes de éxito para operaciones pendientes.
- Procesamiento y almacenamiento locales. No introducir servidores, credenciales, datos privados, sesiones de WhatsApp ni archivos personales en el repositorio.
- No eludir Scoped Storage ni acceder a bases de datos privadas de otras aplicaciones.
- No presentar funciones simuladas, propuestas o pruebas parciales como funcionalidades terminadas.
- No instalar dependencias anticipadamente ni crear clases vacías para completar una estructura.
- Ante APIs experimentales o limitaciones externas, documentar la incertidumbre y mantener una alternativa local.

## Verificación y cierre

- Usar las herramientas MCP de Android Studio para leer, buscar y editar archivos, respetando sus controles de concurrencia.
- Ejecutar las pruebas relevantes y la compilación que corresponda. Evitar compilaciones y pruebas repetitivas si no hubo cambios que las justifiquen.
- No iniciar emuladores automáticamente. Por decisión expresa del usuario, las pruebas generales manuales, visuales e instrumentadas quedan aplazadas hasta Fase 6. Compilar las pruebas instrumentadas no equivale a ejecutarlas.
- Mantener JUnit4 y pruebas deterministas de Coroutines para la lógica; verificar DataStore con archivos temporales y usar inyección por constructor. No añadir frameworks de pruebas o DI sin necesidad real.
- Actualizar docs/PROGRESS.md después de cada tarea con resultados reales, decisiones, pendientes y bloqueos.
- Al finalizar, informar archivos creados/modificados, verificaciones y problemas pendientes. Detenerse en el límite de fase.
