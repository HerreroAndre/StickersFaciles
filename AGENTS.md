# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 6B, autorizada tras aprobación documental de 6A: herramienta Sonido en editor compartido, grabación/importación/extracción, edición/preview conjunta, historial/borradores/Biblioteca y preparación de exportación oficial. Publicación sonora definitiva bloqueada centralmente hasta validación física de POC-04 y aprobación expresa. No avanzar a 6C/6D/7.
- Conservar API29, originales, borradores v1/v2/v3, snapshots históricos y exportaciones visuales. Extensión de borradores v4 y migración explícita Room5→6 solo si son necesarias para sonido. Grabador genérico y RECORD_AUDIO autorizados en producción, permiso solo al pulsar Grabar. POC-01/02/03/04 y U2NETP/LiteRT exclusivamente debug.
- No modificar SAF, WorkManager, U2NETP/LiteRT ni promover segmentación. No ZIP, papelera, purgas, limpieza general, nuevos source sets, servicios/cuentas/publicidad/permisos generales, versiones arbitrarias ni .gitignore. Sin commits, merges o push.
- 6A aprobada:239 JVM, Lint0 errores/130 advertencias, build/aislamiento correctos. Conservar evidencia anterior, incluido verification-evidence.txt. Codificación/decodificación host Opus no acreditan Android o clientes. Pendientes físicos3E/4B/5A/5B/6A para6C; rediseño para6D. Ejecutar secuencia Gradle completa/Lint/aislamiento; instrumentadas solo compiladas. No emuladores, instalaciones, exportaciones reales automáticas ni testing general. Detenerse al finalizar6B.
- Cierre automático 6B: 273 JVM (239 anteriores +34 nuevas), Lint 0 errores/136 advertencias, debug/release/aislamiento correctos; 10 nuevas instrumentadas solo compiladas. Room v6/migración explícita 5→6, esquemas anteriores conservados. Publicación sonora deshabilitada; evidencia física pendiente. Informes docs/PHASE_6B_VALIDATION.md y docs/PHASE_6C_TEST_PLAN.md. No iniciar 6C/6D/7 sin autorización expresa.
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
