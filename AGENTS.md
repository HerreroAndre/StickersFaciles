# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 5A, autorizada expresamente: motor animado local e independiente de UI/proveedor y POC-02 solo debug; investigar/validar GIF, MP4 compatible y WebP animado, tiempos variables, extracción secuencial, transformaciones, codificación/optimización/perfil separado y capacidades centralizadas para guía sencilla. División: 5A motor/POC; 5B editor animado e integración definitiva WhatsApp, no autorizada todavía. Mantener API 29, Room v4, versiones existentes, originales, borradores v1/v2, biblioteca, exportación estática, SAF 3E y segmentación 4B debug sin modificaciones ni promoción a release. Fase 4A aprobada; 4B física y SAF 3E pendientes por decisión del usuario. Justificar dependencias/licencias/ABI/recursos antes de adoptar; no incorporar motores sin evidencia. Evaluación técnica local acotada autorizada, sin emuladores, instalaciones ni testing general/manual/visual/instrumentado hasta Fase 6. Ejecutar secuencia Gradle completa con Lint e aislamiento de laboratorios/ML. No avanzar a 5B, audio/POC-04, ZIP/papelera/purgas/limpieza general, nuevos source sets, servicios/cuentas/permisos generales ni cambios .gitignore. Actualizar documentación y separar evidencia ejecutada de pruebas físicas pendientes. Sin commits, merges o push.
- Implementación de Fase 5A recuperada y completada en feature/phase-5, con 162 JVM, build/Lint/aislamiento correctos e instrumentadas solo compiladas: conservar motor/POC y cambios existentes; no reiniciar el desarrollo. El usuario autorizó puntualmente normalizar CRLF/LF solo en la comparación de evidencia de PrepareDebugModel; no autoriza cambios al modelo, runtime o segmentación. Compilaciones y evidencia host no validan ejecución Android; mantener recorridos físicos para Fase 6 y detenerse antes de 5B.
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
