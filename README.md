# Clean Fotos 1.1

App personal para revisar fotos guardadas en el celular, una por una. Funciona desde Android 11 (API 30). Cada instalación tiene su propio historial.

## Primer uso

1. Instalá el APK de debug en cada celular. Si Android pide permiso para instalar desde esa fuente, habilitalo para la instalación y después podés revocarlo.
2. Tocá **Dar acceso a mis fotos**. Desde Android 14 podés limitar el acceso a una selección. Para cambiarla, abrí el selector de álbumes en la parte superior.
3. Probá primero con un par de fotos descartables. Podés elegir el álbum y el orden de revisión.

| Gesto o control | Resultado |
| --- | --- |
| Derecha o **Conservar** | Deja la foto donde está y la registra como revisada. |
| Izquierda o **Marcar** | Agrega la foto a la selección. Todavía sigue en la galería. |
| **Deshacer** | Recupera la última foto revisada dentro del filtro actual. Se puede repetir. |
| Toque en la foto | Oculta o recupera los controles. |
| Dos dedos | Amplía la imagen. Un toque o Atrás restaura la vista. |
| Papelera superior | Muestra las marcadas de todos los álbumes visibles. La cruz quita una foto de la tanda y la devuelve a la cola. |
| **Volver a ver las conservadas** | Reinicia las decisiones de conservar de todos los álbumes. Mantiene las marcadas. |

## Limpiar el teléfono y Google Fotos

1. Revisá la grilla de marcadas. Tocá **Preparar para Google Fotos**, confirmá el traslado y autorizá la modificación en Android. Cancelar mantiene la selección.
2. Las fotos salen de sus álbumes locales y pasan a `Pictures/CleanFotos/` en el mismo almacenamiento. La app crea la carpeta al mover la primera foto si hace falta. No borra ninguna foto en este paso. Si cancelás la limpieza después del traslado, podés usar Files para devolverlas a su carpeta de origen.
3. Tocá **Abrir Google Fotos**. En la cuenta correcta, entrá a **Colecciones → En este dispositivo → CleanFotos**. Verificá la copia de seguridad de esa carpeta en cada teléfono. Si ya está activa, Google puede subir fotos que antes solo estaban en el celular.
4. Esperá a que termine la copia. Revisá que la carpeta no contenga otras fotos que quieras conservar. Seleccioná solo las que corresponden y elegí **Mover a la papelera**. La opción **Borrar del dispositivo** conserva la copia en la nube.
5. Al volver, Clean Fotos vuelve a leer la carpeta. El ícono de carpeta permite retomarla cuando ya no quedan marcadas. Si hay más marcadas, usá **Ver carpeta CleanFotos** en la grilla. El contador muestra archivos locales visibles. Con acceso parcial pueden faltar imágenes.

La app revalida la selección antes de pedir permiso y después de la autorización de escritura. Permite hasta 200 fotos por tanda. Si dos fotos tienen el mismo nombre o hay un archivo con ese nombre en destino, quitá la foto que genera el conflicto de la tanda o renombrala antes de volver a marcarla. En caso de resultados parciales, revisá la carpeta y las marcadas restantes.

Para conservar las copias de Google Fotos y solicitar solo el cambio local, elegí **Usar solo la papelera del celular**. El tamaño de la selección no implica que se libere espacio en el momento.

## Alcance y privacidad

- La app consulta las imágenes visibles en MediaStore, incluyendo las de una tarjeta SD. Los videos y las fotos que solo están en la nube quedan afuera.
- Las favoritas que Android identifica mediante `IS_FAVORITE` están protegidas. Una estrella exclusiva de Google Fotos podría no aparecer en MediaStore.
- La app no pide Internet ni accede a tu cuenta de Google. Guarda las decisiones en SQLite y el filtro en preferencias privadas. Desinstalarla borra ese historial.
- Para recuperar una foto, revisá la papelera del servicio donde la borraste. Si fue desde Google Fotos, revisá la papelera de la cuenta. Si usaste la acción local, consultá la galería del dispositivo.
- Clean Fotos no verifica si la copia de seguridad terminó ni elimina las copias de tu cuenta mediante la API de Google Fotos. En **Marcadas**, tocá una foto y elegí **Abrir en Google Fotos** para inspeccionarla en esa app. La sincronización depende de la configuración de cada celular. Comprobala con una imagen de prueba antes de procesar fotos importantes.

[Acceso a archivos multimedia en Android](https://developer.android.com/training/data-storage/shared/media) · [Permisos actuales de Google Fotos](https://developers.google.com/photos/overview/authorization?hl=es-419) · [Galerías vinculadas con Google Fotos](https://support.google.com/photos/answer/14216276?hl=es-419)

## Desarrollo

Abrí la raíz en Android Studio con SDK 37. El proyecto usa AGP 9.4.1, Gradle 9.8.1, Kotlin integrado, Compose y Coil. La primera sincronización puede requerir descargar dependencias.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Para instalar una actualización encima de la anterior usá la misma firma de debug. El proyecto no incluye claves.

Con un emulador o dispositivo de prueba conectado, usá `.\gradlew.bat :app:connectedDebugAndroidTest`. Las pruebas de Compose usan una imagen sintética privada.

### Chequeo manual recomendado

- Denegar el permiso, volver desde Ajustes y comprobar selección parcial en Android 14 o posterior.
- Hacer un arrastre corto y una pinza. Ninguno debería tomar una decisión.
- Marcar una foto, conservar otra, cerrar, reabrir, deshacer dos veces y comprobar el orden.
- Verificar que una favorita del dispositivo no se pueda marcar.
- Cancelar el diálogo de Android, verificar que se mantiene la selección y preparar un lote de dos fotos de prueba. Verificar que en la carpeta se pueden abrir ambas y que no reaparecen en la cola.
- En Google Fotos, confirmar la copia de la carpeta. Mover solo una foto de prueba a la papelera y comprobar desde la web que esa imagen salió de la biblioteca. La otra debe permanecer intacta en la carpeta al volver a la app.
