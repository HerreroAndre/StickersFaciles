# Instrucciones para agentes

## Alcance y autorizaciones

- Trabajar exclusivamente en Fase 4B experimental Android, autorizada el 2026-12-09: U2NETP con LiteRT CPU empaquetado únicamente en debug, procesamiento local/offline desde el primer uso, sin cuentas ni descargas tras instalar. Verificar procedencia/licencia/hash/contrato estático antes de empaquetar; inferencia, calidad y rendimiento físicos pendientes del usuario. No exigir resolver ONNX/Windows ni modificar ese entorno. Preservar Fase 4A aprobada y Lint corregido; integrar máscaras no destructivas, vista previa/comparación, Aplicar/Cancelar, retoques, historial y borradores compatibles. Mantener API 29, Room v4, originales, laboratorio y aislamiento release; ningún modelo/runtime/interfaz de segmentación experimental en release hasta aprobación expresa. No tocar WhatsApp/importación/vinculación/exportación/proveedor ni incidente SAF 3E. Ejecutar secuencia Gradle completa con Lint; no iniciar emuladores, instalar apps ni ejecutar pruebas físicas/visuales/instrumentadas. No iniciar Fase 5, animación/audio, POC-02/04, ZIP, papelera, purgas, limpieza general ni nuevos source sets; usar variantes Android existentes. Actualizar documentación y registrar evidencia real/limitaciones. Sin commits, merges o push. No declarar 4B completa hasta validación y aprobación física del usuario.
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
