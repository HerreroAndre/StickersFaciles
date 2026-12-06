# Stickers Faciles

Proyecto Android personal y de portafolio para crear y organizar una biblioteca local de stickers. La propuesta contempla imágenes, animaciones y composiciones con audio, con integración con WhatsApp y WhatsApp Business donde exista soporte técnico verificable.

**Estado: Fase 0 documentada; pendiente de revisión del usuario.** Actualmente existe la plantilla de Android Studio con Jetpack Compose. La biblioteca, los editores, los respaldos y las exportaciones todavía no están implementados.

## Enfoque

Kotlin, Jetpack Compose y Material 3, Android 10 o superior (API 29), un módulo Android y arquitectura propuesta MVVM + Clean Architecture por funcionalidades. Almacenamiento y procesamiento locales, sin publicidad, cuentas ni servidores propios.

La integración convencional se basará en paquetes. La exportación sonora está pendiente: el [repositorio oficial de WhatsApp](https://github.com/WhatsApp/stickers/issues/1163) indica que su API para terceros aún no está disponible (consulta: 2026-12-04). La reproducción sonora local se planifica independientemente.

## Compilación en Windows

Se necesita Android SDK compatible con compileSdk 37 y un JDK compatible con Gradle 9.6.0. El proyecto solicita Java 25 para el daemon; local.properties configura el SDK de cada equipo y no debe publicarse.

```powershell
# Si Java no está configurado, ajustar esta ruta al JDK local:
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

Validación inicial: BUILD SUCCESSFUL, 43 tareas ejecutadas, 30 segundos. La prueba local disponible es el ejemplo aritmético de la plantilla; no verifica funciones de stickers. No se ejecutaron pruebas instrumentadas ni emuladores.

## Documentación

- [Requisitos](docs/REQUIREMENTS.md)
- [Arquitectura propuesta](docs/ARCHITECTURE.md)
- [Investigación y pruebas de concepto](docs/TECHNICAL_RESEARCH.md)
- [Fases y criterios de aceptación](docs/ROADMAP.md)
- [Avance, entorno y pendientes](docs/PROGRESS.md)
- [Instrucciones para agentes](AGENTS.md)

El destino previsto es un repositorio GitHub público; la carpeta inspeccionada todavía no tiene repositorio Git. No se realizaron commits ni publicaciones. La licencia del código propio queda pendiente de elección antes de distribuirlo; las dependencias y los recursos ajenos conservarán sus avisos correspondientes.
