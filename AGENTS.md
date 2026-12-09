# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 4, autorizada expresamente: editor estático no destructivo, geometría, máscaras manuales, texto/emojis, bordes, capas/historial, borradores recuperables y guardado como copia en Biblioteca con acceso a la exportación existente. Mantener API 29, módulo único, originales y datos anteriores. Investigar eliminación automática local/offline; no incorporarla ni declararla funcional sin validar modelo, licencia y funcionamiento. Las pruebas generales manuales, visuales e instrumentadas siguen aplazadas hasta Fase 6; no iniciar emuladores ni instalaciones/exportaciones reales automáticamente. Fase 3E revisada documentalmente con 97 JVM previas; incidente SAF pendiente de prueba puntual, sin modificar su integración en esta fase. No iniciar Fase 5, edición animada/sonora, POC-02/04, ZIP, papelera, purgas, limpieza general ni nuevos source sets. Actualizar documentación de Fase 4 y .gitignore según solicitud; sin commits, merges o push. Detenerse al finalizar Fase 4 y registrar criterios pendientes, incluida segmentación automática si no puede validarse.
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
