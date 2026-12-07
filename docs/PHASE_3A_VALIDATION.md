# Fase 3A — Preparación y validación de POC-01 y POC-03

Fecha de implementación: 2026-12-06 (America/Buenos_Aires).
Rama verificada: feature/phase-3, inicialmente limpia.
**Estado actualizado: el usuario informa pruebas puntuales satisfactorias de Fase 3A y autoriza Fase 3B.** Este registro se basa en su informe, no en observación directa del agente. No se proporcionaron dispositivo, Android/API, versiones de clientes, fecha de ejecución, tiempos ni resultados desglosados; permanecen desconocidos.

La Fase 2 fue aprobada documentalmente. Solo se autorizó Fase 3A. No se iniciaron 3B, 3C, 3D, editores, sonido ni otras POC. Las pruebas generales manuales, visuales e instrumentadas siguen aplazadas a Fase 6. Los procedimientos siguientes conservan el recorrido preparado en 3A; el usuario ya informó un resultado global satisfactorio. Los detalles no proporcionados no se deducen de ese informe.

## Alcance y separación

- Laboratorio de WhatsApp accesible desde la pantalla WhatsApp, exclusivamente en debug.
- POC-01: un paquete independiente de figuras geométricas propias, generación local, proveedor de lectura, alta/consulta separada por cliente y segunda versión.
- POC-03: dos accesos SAF independientes, comprobación de lectura/persistencia, desvinculación, escaneo manual, comparación por hashes e importación seleccionada con Fase 2.
- No se exportan paquetes del usuario. La biblioteca no conoce el proveedor experimental.
- No hay WorkManager, escaneo periódico, avisos, servicios, cuentas, servidores, bots, sesiones vinculadas ni acceso a DB privadas.

## Contratos oficiales y fuentes

Consulta puntual: **2026-12-06**, rama pública main de [WhatsApp/stickers](https://github.com/WhatsApp/stickers). Se reutilizó la investigación de Fase 0; se revisaron solo detalles necesarios para ambas POC. Las fuentes main son mutables; estos datos son evidencia documental, no certificación de clientes instalados.

| Fuente | Contrato aplicado |
| --- | --- |
| [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md) | WebP estático, 512 × 512, transparencia, 3–30 stickers, icono recomendado de 96 × 96 y cambio de image_data_version. |
| [StickerPackValidator](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerPackValidator.java) | 100 × 1024 bytes por estático, 50 × 1024 bytes por icono, 1–3 emojis; diferencias de permisividad respecto del README ya registradas en Fase 0. |
| [Manifest oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/AndroidManifest.xml) | Provider exported con readPermission **com.whatsapp.sticker.READ**, singular. Visibilidad específica de los dos paquetes. |
| [StickerContentProvider](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java) | metadata, metadata/ID, stickers/ID y stickers_asset/ID/archivo; columnas exactas, incluida sticker_accessibility_text. |
| [AddStickerPackActivity](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java) | ENABLE_STICKER_PACK, paquete explícito y extras sticker_pack_id, sticker_pack_authority y sticker_pack_name; validation_error en el retorno. |
| [WhitelistCheck](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/WhitelistCheck.java) | com.whatsapp y com.whatsapp.w4b; autoridad cliente + .provider.sticker_whitelist_check; is_whitelisted, parámetros authority/identifier, columna result. |
| [SAF](https://developer.android.com/training/data-storage/shared/documents-files), evidencia reutilizada de Fase 0 (2026-12-04) | Árbol elegido por el usuario, concesiones URI revocables, persistencia de lectura solo cuando se concede. |

Corrección relevante respecto de una mención histórica de investigación: el permiso es com.whatsapp.sticker.READ, no com.whatsapp.stickers.READ. El proveedor usa el valor literal del manifest oficial. No se declara ni se redefine ese permiso externo.

No se copió el código de la muestra. Se implementaron los contratos con Kotlin y APIs de plataforma; sin dependencias nuevas ni cambios de versiones.

## POC-01: implementación y seguridad

- Identificador fijo: sf_poc_static_01.
- Autoridad: com.dmc.stickersfaciles.poc.stickers.
- Nombre visible PRUEBA · Figuras de Stickers Faciles; editor identificado como laboratorio.
- Tres figuras originales con texto P1/P2/P3 y transparencia. La tercera cambia de forma en v2.
- La generación ocurre **al pulsar Preparar**, en el dispositivo; no se ejecutó el encoder durante la compilación. Se usa Bitmap/Canvas y compresión WebP de Android; icono PNG.
- Se construyen y validan ambos conjuntos antes de publicar. Se comprueban MIME real, dimensiones, bytes, ausencia de animación y transparencia en la esquina.
- Directorio exclusivo noBackupFilesDir/whatsapp-poc-package. No es el almacenamiento de biblioteca ni se registra en Room.
- Archivos de versión inmutables, por ejemplo poc_v1_1.webp y poc_v2_1.webp. Los anteriores se conservan y una URI vieja siempre sirve el mismo recurso.
- Un puntero AtomicFile publica 1 o 2 solo al terminar la validación; identificación de paquete constante e image_data_version cambia de 1 a 2.
- Cada query captura una versión. metadata fija el snapshot por UID llamante para la consulta posterior de stickers; una nueva consulta de metadata refresca esa sesión. Las lecturas de archivos usan una lista exacta de nombres, nunca rutas proporcionadas libremente.
- El proveedor no genera imágenes al crearse, no consulta Room ni tiene referencias a preferencias, originales o archivos personales.
- Validación de esquema content, autoridad, ruta codificada exacta y ausencia de query/fragment. Se rechazan traversal, nombres ajenos, variantes codificadas y rutas desconocidas.
- Modos de archivo distintos de r, insert, update y delete rechazados incluso dentro del propio UID.
- Manifest debug: readPermission oficial, permiso propio de escritura signature y grantUriPermissions=false. No hay concesiones amplias de URI ni autenticación basada en extras falsificables.
- Activity del laboratorio no exportada. Consultas limitadas a los paquetes y proveedores específicos; sin QUERY_ALL_PACKAGES.
- El retorno del intent es evidencia de retorno, nunca éxito. Se distinguen cancelación/sin confirmación, rechazo declarado, fallo de lanzamiento y paquete ya agregado. La consulta distingue agregado, no agregado, desconocido y cliente no disponible.
- Los errores se muestran como estados, sin registrar excepciones crudas ni datos privados.

### Límite de coherencia y actualización

El contrato externo no tiene un token de transacción para todas las llamadas del cliente. Los snapshots por UID cubren el recorrido metadata → stickers dentro del mismo proceso; no constituyen sesiones independientes para solicitudes paralelas del mismo UID ni sobreviven a la muerte del proceso. Los nombres inmutables conservan la coherencia de cada recurso incluso en ese caso.

La POC exige cerrar el cliente antes de publicar v2 y volver a abrirlo después. No se permite publicar con un intent pendiente en el laboratorio. No se garantiza refresco inmediato de caché ni que una consulta de agregado demuestre que se cargó la versión nueva. Comprobar los stickers visibles y enviables por separado.

## POC-03: implementación y límites

- ACTION_OPEN_DOCUMENT_TREE con flags de lectura y persistencia; sin solicitar escritura.
- Solo se usan URI concedidas por el selector. No se construyen rutas de disco hacia Android/media.
- URI por cliente en whatsapp-poc-folders.properties dentro de noBackupFilesDir, escrito con AtomicFile. No se incorporan URI reales al repositorio ni a logs.
- Se comprueba el documento raíz y la concesión real persistida al abrir el laboratorio, al comprobar acceso y antes de escanear. Se diferencia acceso temporal, persistido, ausente y no disponible/revocado.
- Cambiar o desvincular libera lectura persistida de la URI anterior cuando no la comparte el otro cliente. Si falla guardar una nueva configuración, se libera la concesión recién adquirida que no existía antes.
- Escaneo de archivos directos, no recursivo. Presupuesto experimental: **1000 archivos y 32 MiB por archivo**, también cuando el proveedor omite o falsea el tamaño. La UI informa truncamiento y archivos fuera de presupuesto.
- Enumeración con cursor; copia temporal privada, buffer de 64 KiB, SHA-256 y validación reutilizados de Fase 2. Operaciones en Dispatchers.IO; escaneos serializados entre instancias para no interferir con temporales.
- Se comparan tamaño/fecha antes y después de la copia. Un archivo cambiante o incompleto se deja para reintento; nunca se considera duplicado por nombre o fecha.
- Duplicados confirmados por hash contra biblioteca y dentro del escaneo. Los candidatos compatibles únicos son seleccionables; la importación vuelve a validar el contenido y deduplicar.
- La comparación de dos escaneos completos de la sesión distingue nuevo, contenido cambiado, idéntico, solo metadatos y reintento. Los informes no se persisten y se reinician al cambiar de carpeta.
- Cancelar un escaneo conserva el informe completo anterior; no presenta el parcial como baseline. Un error de acceso al árbol no se confunde con una carpeta vacía.
- Seleccionados enviados a LibraryViewModel.import y LibraryRepository existentes. No se duplica lógica de inserción, publicación o deduplicación. Lo confirmado aparece en la biblioteca real.
- El origen solo se consulta y lee. No se modifica, mueve ni elimina.

Limitaciones: un proveedor puede bloquear una llamada antes de permitir observar la cancelación; la clasificación depende de ImageDecoder y no valida perceptualmente todos los fotogramas. Un archivo puede cambiar entre escaneo e importación: Fase 2 valida la copia efectivamente importada y vuelve a calcular su hash. No hay garantía de snapshot remoto. Una cancelación no deshace importaciones ya confirmadas.

## Resultados automatizados

Primera comprobación completa por MCP Gradle del IDE:
:app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:verifyReleasePocIsolation --console=plain.

- Build correcto; **38 passed, 0 skipped, 0 failed**.
- 30 pruebas JVM previas conservadas y 8 casos nuevos de PocLogicTest.
- Límites 2/3/30/31, bytes máximos/+1, formato/dimensiones/alpha/animación, emojis, rutas exactas/traversal, nombres por versión, estado externo no inferido, comparación y duplicados.
- PocProviderTest preparado con 5 casos: generación/perfil/aislamiento de biblioteca, snapshots/archivos inmutables/v2, manifest/actividad privada, rutas/escritura y árbol inaccesible. **Compilado, no ejecutado.**
- verifyReleasePocIsolation construye release y examina AndroidManifest.xml, DEX y resources.arsc del APK: sin clases del paquete lab, autoridad/proveedor, permiso experimental, intent externo ni recurso lab_title. Solo existe un punto de composición vacío por variante release, sin UI ni capacidades experimentales.
- Sincronización Gradle correcta. git diff --check correcto.
- Un intento inicial detectó el nombre java ocultado por la DSL en el verificador; otro detectó una invocación incorrecta de una extensión Flow en la suite instrumentada. Se corrigieron antes del build correcto.
- Comprobación final de terminal después de ajustar aislamiento de temporales, recuperación de permisos y pruebas: **BUILD SUCCESSFUL in 5s; 124 tareas: 17 ejecutadas, 107 actualizadas; exit code 0**. El log confirma explícitamente: Release POC isolation verified: no laboratory classes, provider, permissions, action or resources.
- No se ejecutaron tests instrumentados, emuladores, previews, instalaciones, intents de WhatsApp ni escaneos reales.

## Instalación y preparación manual (usuario)

1. Usar un dispositivo físico con Android API 29 o superior. Registrar fabricante/modelo, Android/API, fecha y versión de cada cliente. No iniciar emuladores.
2. En Android Studio seleccionar la variante debug y el dispositivo físico. Compilar con:
   .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
3. Instalar/ejecutar debug desde Android Studio en ese dispositivo elegido. El APK se genera en app/build/outputs/apk/debug/app-debug.apk. Conservar los datos existentes; no desinstalar la app para hacer esta POC.
4. Abrir WhatsApp en la barra inferior → Laboratorio de WhatsApp.
5. Confirmar temas conservados y el aviso de experimental. Si el laboratorio no aparece, comprobar que se instaló debug.
6. Para verificar release estáticamente:
   .\gradlew.bat :app:verifyReleasePocIsolation
   No hace falta instalar release.

## Procedimiento exacto POC-01

Ejecutar el recorrido **por separado** para WhatsApp y WhatsApp Business.

1. Pulsar Preparar y publicar versión 1. Deben aparecer tres figuras y versión 1; si hay error, registrar el resultado negativo y detener el alta.
2. Registrar la versión instalada mostrada y pulsar Consultar estado. Si cliente no disponible, registrar no disponible. Si desconocido, registrar el error; no convertirlo en no agregado.
3. Pulsar Agregar al cliente elegido. Confirmar o cancelar dentro de ese cliente. Registrar el retorno sin considerarlo éxito.
4. Volver y consultar estado. Abrir el selector de stickers del cliente y comprobar las tres figuras.
5. En una conversación de prueba propia o consentida, enviar las tres figuras y comprobar que se envían como stickers, no imágenes. No adjuntar conversaciones ni nombres de contactos a este repositorio.
6. Probar cancelación del alta, intento repetido de un paquete agregado y cliente ausente/deshabilitado cuando sea posible. Registrar cada caso.
7. Cerrar el cliente, volver al laboratorio y pulsar Publicar versión 2. Debe conservar sf_poc_static_01 y mostrar versión 2; la tercera figura cambia de cuadrado redondeado a rombo.
8. Consultar estado nuevamente, reabrir el cliente y comprobar caché/refresco. Puede volver a solicitarse el intent aun cuando figure agregado; su retorno no confirma actualización.
9. Registrar cuánto tardó en verse la tercera figura nueva y comprobar que puede enviarse como sticker. Un estado agregado con figuras antiguas no valida actualización.
10. Repetir en el otro cliente; conservar resultados separados. No dar por validado Business a partir de Consumer.

## Procedimiento exacto POC-03

1. En Importación experimental elegir el cliente y pulsar Seleccionar carpeta autorizada.
2. Navegar únicamente con el selector del sistema a una carpeta visible y conceder lectura. Candidatas, sin garantía:
   Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers/
   Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Stickers/
3. Si el selector no expone la carpeta, registrar resultado negativo para ese equipo/proveedor. Como alternativa local sigue disponible la importación individual/múltiple de Biblioteca; una carpeta alternativa de fixtures no valida acceso a la carpeta real de WhatsApp.
4. Confirmar nombre mostrado y permiso temporal o persistido. Cerrar/reabrir la app y pulsar Comprobar acceso. Registrar si el acceso persiste.
5. Pulsar Escanear. Registrar cantidades, límites alcanzados y errores. Revisar que archivos corruptos o todavía escritos no se importan como válidos.
6. Seleccionar uno o varios compatibles e Importar seleccionados. Revisar resumen y confirmar su presencia en Biblioteca. Volver a escanear: deben aparecer como duplicados por hash, sin contenido físico adicional por repetirlos.
7. Añadir posteriormente un archivo propio desde el origen mediante una acción legítima del usuario o recibir un sticker propio/consentido. El laboratorio no escribe nada en esa carpeta.
8. Sin cambiar de carpeta ni reiniciar el laboratorio, escanear otra vez. Confirmar candidato nuevo/cambiado y contrastar contenido; repetir con mismos bytes y distinto nombre para comprobar duplicado.
9. Cancelar un lote/escaneo y confirmar conservación de lo ya importado y de los originales. Comparar hashes del origen antes/después con una herramienta autorizada si está disponible; no tomar solo el nombre como evidencia.
10. Revocar la concesión desde el proveedor o configuración del sistema cuando lo permita, o desvincular. Comprobar acceso no disponible y posibilidad de seleccionar de nuevo. Si ambos clientes comparten URI, desvincular uno debe conservar la lectura del otro hasta desvincular ambos.
11. Registrar por separado origen/proveedor, persistencia, revocación, descubrimiento, importación, duplicados e integridad. No registrar URI personales completas ni contenido de chats.

## Informe recibido y desglose pendiente

Registro: 2026-12-06. El usuario comunicó que las pruebas puntuales de Fase 3A fueron satisfactorias. Se conserva ese resultado global sin inferir un resultado independiente por cliente o procedimiento. El evento de build/run exitoso del IDE no proporciona modelos, versiones ni evidencia detallada adicional.

La tabla siguiente conserva los datos aún no proporcionados; no significa que el usuario no haya ejecutado las pruebas.

| Fecha | Dispositivo | Android/API | Cliente / versión | POC-01 alta/envío/estado | POC-01 actualización/latencia | POC-03 carpeta/proveedor/lectura | POC-03 nuevo/importación/duplicados | Persistencia/revocación/originales | Resultado |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| No proporcionada | No proporcionado | No proporcionado | WhatsApp / no proporcionada | Sin desglose | Sin desglose | Sin desglose | Sin desglose | Sin desglose | Sin conclusión individual documentada |
| No proporcionada | No proporcionado | No proporcionado | WhatsApp Business / no proporcionada | Sin desglose | Sin desglose | Sin desglose | Sin desglose | Sin desglose | Sin conclusión individual documentada |

Un resultado negativo es evidencia válida: registrar la acción, mensaje y versión, sin inventar capacidades o extrapolar a otros dispositivos.

## Riesgos y condiciones para Fase 3B

- La exposición de Android/media, los permisos persistibles y la disponibilidad de carpetas dependen del proveedor y del dispositivo.
- WhatsApp puede rechazar el paquete o cambiar su comportamiento; un intent abierto o una consulta booleana no prueban alta, envío ni actualización.
- Persisten limitaciones de caché y de coherencia entre múltiples llamadas externas. Los snapshots experimentales no son la arquitectura de exportación definitiva.
- El presupuesto del escáner deja fuera archivos grandes y carpetas extensas; no trasladar esos límites automáticamente a la biblioteca.
- La configuración y reportes son experimentales. No hay sincronización, historial persistente de candidatos ni reanudación de lotes tras muerte de proceso.
- El arte generado y su validación de Android requieren ejecución puntual en dispositivo; las pruebas JVM no ejecutan Bitmap/Canvas/ImageDecoder.
- La suite instrumentada puede publicar versiones del paquete experimental: ejecutarla antes del recorrido manual o registrar ese cambio. No modifica paquetes de biblioteca.
- Las pruebas generales de Fase 2, Room y accesibilidad siguen pendientes según PHASE_2_VALIDATION.md.

La Fase 3B fue autorizada expresamente por el usuario tras su informe satisfactorio. El desglose de la tabla sigue pendiente y no bloquea la autorización ya concedida. Conservarlo como información desconocida y completarlo solo cuando el usuario proporcione los datos. Una POC negativa puede motivar limitar el alcance o conservar solo importación manual. No iniciar WorkManager ni sincronización por haber compilado esta fase.

La exportación definitiva queda en 3C y la administración de integraciones en 3D, cada una con autorización propia.
