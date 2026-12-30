# Requisitos de Stickers Faciles

Fecha de registro: 2026-12-04. Fuente del alcance: solicitud del usuario para la Fase 0. Este documento describe objetivos futuros, no funcionalidades implementadas.

## Producto y restricciones generales

- Nombre: Stickers Faciles. applicationId y namespace: com.dmc.stickersfaciles.
- Android, mínimo API 29 (Android 10), Kotlin, Compose y Material 3, Gradle Kotlin DSL.
- MVVM + Clean Architecture por funcionalidades, inicialmente un módulo Android.
- Interfaz en español, temas claro, oscuro y automático; colores Material You dinámicos con paleta alternativa en versiones no compatibles.
- Datos y procesamiento completamente locales. Sin publicidad, cuentas, servidores propios, root ni servicios externos de procesamiento multimedia.
- Uso personal y portafolio; destino GitHub público, sin secretos ni datos privados.
- Priorizar tecnologías gratuitas, mantenidas, estables y compatibles con Android 10+. Evaluar licencias y necesidad antes de agregar dependencias.
- Conservar las versiones funcionales actuales salvo necesidad demostrada.

## Biblioteca y paquetes

| ID | Requisito |
| --- | --- |
| LIB-01 | Administrar stickers estáticos, animados y sonoros y paquetes personalizados. |
| LIB-02 | Favoritos y múltiples etiquetas por sticker. |
| LIB-03 | Relación muchos a muchos entre stickers y paquetes, sin duplicar el archivo multimedia. |
| LIB-04 | Buscar por nombre, etiquetas, tipo y paquete. |
| LIB-05 | Selección individual y múltiple. |
| LIB-06 | Nombre opcional; generar uno automáticamente si está vacío. |
| LIB-07 | Detectar duplicados por SHA-256 de contenido. No confundir con similitud visual. |
| LIB-08 | Sin límites artificiales de cantidad en biblioteca ni paquetes locales; sujetos al espacio y recursos físicos. |
| LIB-09 | Reproducir animaciones y sonidos únicamente al pulsar, incluidas vistas previas. |
| LIB-10 | Papelera con conservación de 30 días y restauración durante ese período. Mantenimiento persistente diferido por Android, sin garantía de un instante exacto; recursos compartidos/inciertos se conservan. Si faltan o están corruptos, preservar metadatos para reparación o eliminación explícita. Reimportación ofrece recuperación explícita, sin restaurar silenciosamente. |
| LIB-11 | Eliminar un paquete elimina sus relaciones, no sus stickers de la biblioteca. |

## Editor

| ID | Requisito |
| --- | --- |
| EDT-01 | Importar uno o múltiples archivos: imágenes, GIF, WebP, videos y formatos de audio compatibles con el dispositivo/pipeline. No prometer todos los codecs. |
| EDT-02 | Recortar, rotar, redimensionar, añadir texto, emojis y bordes. |
| EDT-03 | Tres opciones independientes: conservar íntegra la imagen y fondo; eliminar fondo automáticamente; eliminar fondo manualmente. La eliminación automática no será obligatoria. |
| EDT-04 | Convertir GIF y videos a animaciones; recortar y ajustar duración. |
| EDT-05 | Importar y grabar audio, extraerlo de videos, recortar, ajustar volumen y sincronizarlo. |
| EDT-06 | Vista previa iniciada por el usuario. |
| EDT-07 | Guardar borradores automáticamente y recuperar ediciones interrumpidas. |
| EDT-08 | Editar un sticker existente conserva el original y crea una copia; los medios pueden compartirse si no cambiaron sus bytes. |
| EDT-09 | Priorizar máxima calidad dentro de los límites reales de exportación. Conservar el original local separado del derivado exportable. |
| EDT-10 | Editor inicial sencillo y ampliable, con errores y cancelación comprensibles. |

## WhatsApp y WhatsApp Business

| ID | Requisito |
| --- | --- |
| WA-01 | Compatibilidad con ambos clientes dentro de sus capacidades técnicas verificadas. |
| WA-02 | Importación manual de stickers existentes mediante acceso autorizado. |
| WA-03 | Detectar archivos nuevos en ubicaciones autorizadas; notificar y permitir elegir qué importar. |
| WA-04 | Revisar al abrir la app y periódicamente cuando Android y el proveedor de archivos lo permitan. Sin garantía de tiempo real. |
| WA-05 | No modificar ni eliminar originales de WhatsApp. |
| WA-06 | Exportar mediante paquetes y validar automáticamente las restricciones oficiales. |
| WA-07 | Entrada individual con selección de paquete y alternativas automáticas solo cuando sean viables. No prometer añadir un único sticker directamente al selector de WhatsApp. |
| WA-08 | Consultar estado de paquetes propios exportados cuando el cliente lo permita; distinguir desconocido de no agregado. |
| WA-09 | Actualizar paquetes propios cuando exista compatibilidad; no prometer actualización instantánea. |
| WA-10 | Investigar stickers sonoros desde el inicio, separando soporte oficial, experimental, hipótesis y funciones no soportadas. |
| WA-11 | No asumir acceso a favoritos, paquetes internos ni bases de datos privadas de WhatsApp. |
| WA-12 | No usar integraciones no oficiales ni vincular cuentas durante la Fase 0. |

## Persistencia y respaldos

- Base de datos local y medios en almacenamiento privado de la app.
- ZIP completo exportado a un destino elegido por el usuario.
- Restauración por combinación con biblioteca existente, sin duplicar contenido.
- Conservar metadatos, etiquetas, favoritos y relaciones entre paquetes.
- Detectar errores de espacio, permisos revocados, archivos corruptos e interrupciones; no perder originales.
- Validar archivos y rutas del ZIP, versiones del manifiesto y hashes antes de incorporarlos.
- Los permisos URI externos son revocables y no se consideran restaurados por el ZIP.

## Calidad y verificación

Separación de responsabilidades, operaciones multimedia y de disco fuera del hilo principal, uso acotado de memoria y archivos temporales, liberación de reproductores y procesos cancelables. Integraciones externas solo se considerarán verificadas con evidencia de pruebas reales. No publicar material ajeno sin autorización.

## Entregable y límites de la Fase 0

Inspeccionar estructura, package, SDK mínimo, Kotlin/Gradle/AGP, Compose, JDK, SDK instalado, compatibilidad y Git; compilar debug y ejecutar pruebas unitarias existentes. Investigar formatos, paquetes, proveedor, intents, actualizaciones, almacenamiento y sonido con fuentes y fecha. Definir POC-01 a POC-04 sin ejecutarlas. Crear los siete documentos solicitados y verificar .gitignore.

No implementar pantallas definitivas, Room, editores, exportaciones ni servidores; no agregar dependencias innecesarias, clases vacías ni permisos especiales. No iniciar emuladores, pruebas instrumentadas, commits, push ni Fase 1. Cada fase requiere revisión y aprobación expresa antes de continuar.
