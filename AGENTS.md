# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 6C.1, autorizada tras aprobación documental de 6B: finalizar y habilitar exportación sonora oficial en flujos existentes, conversión/validación, proveedor/snapshots/administración y alternativa explícita sin sonido. El usuario autoriza habilitar para uso y testing manual sin exigir POC-04 física previa; disponibilidad no acredita compatibilidad física. No avanzar a 6C.2/6C.3/7/8A/8B/9.
- Conservar API29, originales, borradores v1/v2/v3, snapshots históricos y exportaciones visuales. Extensión de borradores v4 y migración explícita Room5→6 solo si son necesarias para sonido. Grabador genérico y RECORD_AUDIO autorizados en producción, permiso solo al pulsar Grabar. POC-01/02/03/04 y U2NETP/LiteRT exclusivamente debug.
- No modificar SAF, WorkManager, U2NETP/LiteRT ni promover segmentación. No ZIP, papelera, purgas, limpieza general, nuevos source sets, servicios/cuentas/publicidad/permisos generales, versiones arbitrarias ni .gitignore. Sin commits, merges o push.
- 6A aprobada:239 JVM, Lint0 errores/130 advertencias, build/aislamiento correctos. Conservar evidencia anterior, incluido verification-evidence.txt. Codificación/decodificación host Opus no acreditan Android o clientes. Testing manual a cargo del usuario durante todas las etapas; conservar PHASE_6C_TEST_PLAN.md como inventario pendiente. Roadmap: 6C.1 sonido, 6C.2 fondo, 6C.3 vinculación/importación, 7 ZIP/papelera/almacenamiento, 8A identidad, 8B UX/UI, 9 correcciones/optimización/documentación. Ejecutar secuencia Gradle completa/Lint/aislamiento; instrumentadas solo compiladas. No emuladores, instalaciones, ejecución instrumentada ni exportaciones reales automáticas. Detenerse al finalizar 6C.1.
- Cierre automático 6B: 273 JVM (239 anteriores +34 nuevas), Lint 0 errores/136 advertencias, debug/release/aislamiento correctos; 10 nuevas instrumentadas solo compiladas. Room v6/migración explícita 5→6, esquemas anteriores conservados. Bloqueo sonoro histórico de 6B sustituido por autorización expresa 6C.1; evidencia física sigue pendiente. Conservar las 285 JVM aprobadas tras correcciones EOS/tiempo AAC y toda su implementación, además de las 273 del cierre original. Informes docs/PHASE_6B_VALIDATION.md y docs/PHASE_6C_TEST_PLAN.md.
- Cierre 6C.1: exportación sonora habilitada, physicalCompatibilityVerified=false; 306 JVM aprobadas, debug/release/aislamiento correctos, Lint0 errores/138 advertencias, instrumentadas solo compiladas. Informe docs/PHASE_6C1_VALIDATION.md; evidencia tools/audio/phase-6c1-verification.txt. Sin migración, dependencias o permisos nuevos. Testing físico a cargo del usuario, no comprobado; detenido en6C.1.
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
- No iniciar emuladores, instalar apps, ejecutar instrumentadas o enviar stickers automáticamente. Testing manual a cargo del usuario durante todas las etapas. Compilar instrumentadas no equivale a ejecutarlas.
- Mantener JUnit4 y pruebas deterministas de Coroutines para la lógica; verificar DataStore con archivos temporales y usar inyección por constructor. No añadir frameworks de pruebas o DI sin necesidad real.
- Actualizar docs/PROGRESS.md después de cada tarea con resultados reales, decisiones, pendientes y bloqueos.
- Al finalizar, informar archivos creados/modificados, verificaciones y problemas pendientes. Detenerse en el límite de fase.
