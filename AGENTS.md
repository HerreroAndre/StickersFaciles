# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 5B, autorizada expresamente tras aprobación documental de 5A: editor animado local, guía previa, línea temporal/reproducción, herramientas/capas/bordes/historial, borradores recuperables, Biblioteca y exportación/administración oficial de paquetes animados. Reutilizar el motor 5A y gifdecoder 5.0.9, sin reconstruirlo ni añadir motores/dependencias sin necesidad demostrada. Conservar API 29, funciones anteriores, originales, borradores estáticos v1/v2, snapshots publicados y aislamiento de laboratorios/ML. Migraciones Room explícitas si son necesarias, sin destrucción. No modificar SAF 3E ni experimento U2NETP/LiteRT 4B ni promoverlo a release. Mantener pendientes físicos 3E/4B/5A/exportaciones para Fase 6; no avanzar a Fase 6, audio/POC-04, eliminación de fondo animado, ZIP, papelera, purgas, limpieza general, nuevos source sets, servicios/cuentas/permisos generales ni .gitignore. Ejecutar secuencia Gradle completa con Lint y aislamiento; no emuladores, instalaciones ni pruebas generales/manuales/visuales/instrumentadas. Actualizar documentación y separar implementación de evidencia física. Sin commits, merges o push.
- Fase 5A aprobada documentalmente: 162 JVM, build/Lint/aislamiento correctos; Android físico pendiente. Conservar evidencia previa, incluido verification-evidence.txt modificado externamente. La comparación CRLF/LF de PrepareDebugModel ya autorizada no permite otros cambios de segmentación. Detenerse al finalizar 5B.
- Implementación 5B completada: Room v5/migración 4→5, borradores animados v3 compatibles con estáticos v1/v2, editor/Biblioteca y proveedor único multiformato. 182 JVM y build/Lint/aislamiento correctos; instrumentadas solo compiladas. Compatibilidad/rendimiento/UX físicos y adopción 4B siguen pendientes. No iniciar Fase 6 sin autorización expresa.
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
