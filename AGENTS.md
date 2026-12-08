# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en la fase autorizada. Las Fases 0, 1, 2, 3B y 3C fueron revisadas documentalmente y aprobadas. Las pruebas puntuales de Fase 3A fueron satisfactorias según informe del usuario. La Fase 3D quedó implementada y verificada automáticamente, pendiente de revisión documental y de las pruebas generales aplazadas. La autorización vigente sigue limitada exclusivamente a Fase 3D: administración de integraciones, actualizaciones versionadas, historial, recuperación, retiro local y republicación conservadora. No iniciar Fase 4 ni fases posteriores ni ejecutar otras POC sin aprobación expresa. Las pruebas generales manuales, visuales e instrumentadas siguen aplazadas hasta Fase 6; no realizar exportaciones reales automáticamente.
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
