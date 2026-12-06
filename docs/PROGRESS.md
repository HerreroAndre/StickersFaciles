# Progreso del proyecto

Actualizado: 2026-12-04 (America/Buenos_Aires).

## Estado

**Fase actual: 0 — Investigación técnica, finalizada para revisión.**
Únicamente Fase 0 autorizada. Fase 1 y ejecución de POC pendientes de aprobación expresa.

## Tareas completadas y evidencia

| Tarea | Resultado |
| --- | --- |
| Inspección del proyecto | Un módulo :app declarado; plantilla Compose; package/namespace correctos; mínimo API 29, compile/target API 37. |
| Herramientas | AGP 9.5.3, Gradle 9.6.0, Kotlin/Compose compiler 2.2.10, BOM 2026.02.01, JBR 25.0.4.1; SDK y Build Tools compatibles. |
| Compatibilidad | Tabla oficial AGP contrastada y compilación base exitosa. Versiones conservadas. |
| Git | Comprobado que la carpeta no es un repositorio. No inicializado; sin commits ni push. |
| Investigación convencional | Formatos, límites, validador, proveedor, intent, estado, actualización y Business documentados con fuentes. |
| Almacenamiento | SAF, Scoped Storage, permisos URI, detección diferida, alternativas manuales y rutas candidatas con incertidumbre explícita. |
| Investigación sonora | API oficial para terceros aún pendiente según colaborador del repositorio; experimentos identificados y separados del soporte oficial. |
| Tecnologías | Recomendaciones, licencias, necesidad y fase de incorporación; sin nuevas dependencias de producto. |
| Arquitectura y requisitos | Todos los objetivos registrados; responsabilidades, modelo conceptual y límite WhatsApp propuestos. |
| Planificación | Fases 0–7 y POC-01 a POC-04 con puertas de validación, riesgos y pruebas. |
| Higiene | .gitignore ampliado y depurado para configuración local, builds, firmas, secretos y carpetas personales de trabajo. |

## Validación ejecutada

- Primer diagnóstico: java no estaba en PATH y JAVA_HOME no estaba definido; Gradle no arrancaba.
- Se usó JAVA_HOME del JBR de Android Studio solo en el subshell de los comandos. Sin cambios globales ni archivos de configuración modificados.
- gradlew --version: Gradle 9.6.0, launcher Java 25.0.4.1, daemon compatible con Java 25.
- Comando de validación: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`.
- Resultado: **BUILD SUCCESSFUL in 30s; 43 actionable tasks: 43 executed; exit code 0**.
- Prueba local existente: addition_isCorrect de la plantilla. No hay pruebas funcionales de stickers.
- Lectura del reporte XML bajo app/build no disponible: el IDE bloqueó su búsqueda por política de exclusión. No se eludió la política; no se afirma un conteo inspeccionado del XML.
- Documentación revisada por coherencia de alcance y referencias. No se repitió el build después de editar únicamente documentación y .gitignore.
- No se iniciaron emuladores, instrumentadas, instalaciones en dispositivos ni POC.

## Decisiones técnicas

1. Mantener herramientas y código de plantilla funcionales; ninguna migración arbitraria.
2. Un módulo, MVVM y Clean Architecture por funcionalidades, creando subdivisiones cuando aporten responsabilidad real.
3. Biblioteca local independiente de los límites de exportación; relación muchos a muchos y medios deduplicados por hash.
4. Exportación mediante derivados y snapshots aislados del editor; estado externo puede ser desconocido.
5. SAF de lectura para origen WhatsApp; detección al abrir y trabajo periódico diferible, con importación manual siempre disponible.
6. Audio local separado del soporte externo. No adoptar bots, protocolo reconstruido ni sesiones vinculadas.
7. Elegir codificación animada y segmentación solo después de su evidencia técnica y evaluación de licencias.

## Archivos creados/modificados

Creados: AGENTS.md, README.md, docs/REQUIREMENTS.md, docs/ROADMAP.md, docs/PROGRESS.md, docs/ARCHITECTURE.md y docs/TECHNICAL_RESEARCH.md.
Modificado: .gitignore.
Sin cambios de implementación, manifest, build scripts ni dependencias. El build generó salidas y cachés locales que quedan fuera del código fuente.

## Pendientes y bloqueos

- Revisar y aprobar Fase 0; no existe autorización para Fase 1.
- API de stickers sonoros para terceros no publicada: bloquea transporte oficial, no el futuro editor sonoro local.
- POC-01: alta, consulta y actualización real en Consumer y Business, incluyendo caché y límites de paquetes por app.
- POC-02: extracción/codificación WebP animada, compatibilidad y presupuestos de memoria/calidad.
- POC-03: árboles SAF y carpetas Android/media realmente accesibles en distintos Android/OEM.
- POC-04: reconsultar API sonora y examinar solo medios que el usuario pueda conceder/compartir.
- Elegir modelo de segmentación general redistribuible y local; ML Kit evaluado presenta límites de beta o descarga.
- Revisar allowBackup y reglas de extracción de la plantilla en Fase 1 para cumplir privacidad local.
- Configuración Java persistente del equipo, si el usuario la desea; el build se resolvió con configuración temporal.
- Inicialización y destino GitHub, licencia del código propio y revisión de contenido antes de publicar; sin publicación autorizada.
- Sin Git no existe diff verificable ni historial de partida.

## Próximo paso propuesto

Revisión del informe y documentación por el usuario. Tras aprobación expresa, iniciar exclusivamente Fase 1 según ROADMAP.md. Las POC permanecen planificadas y no ejecutadas.
