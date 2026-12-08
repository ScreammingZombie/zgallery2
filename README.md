# Zombie Gallery

Galería de fotos y videos para Android, con el estilo gráfico zombie (tema oscuro, verde zombie, fuente Scary_Zombie en los botones). Es solo para uso personal de P.V.M.

## Cómo compilarla en GitHub

1. Creá un repositorio en GitHub y subí **todo el contenido de esta carpeta** (incluido `.github`, `gradlew` y la carpeta `gradle`).
2. En GitHub andá a la pestaña **Actions**. El workflow "Compilar APK" corre solo con cada subida. También podés correrlo a mano con **Run workflow**.
3. Cuando termine, abrí la ejecución y bajá el archivo **ZombieGallery-APK** (queda en la sección *Artifacts*). Adentro está `app-debug.apk`.
4. Instalá el APK en el teléfono (hay que permitir "instalar apps de orígenes desconocidos").
5. La primera vez la app pide el permiso **Acceso a todos los archivos**: hay que activarlo para poder mover, copiar, renombrar y borrar.

## Fuentes (importante)

La app busca las fuentes en `app/src/main/assets/fonts/`. Copiá ahí:

- `Scary_Zombie.ttf` (se usa en todos los botones)
- `Dark_Zombie.ttf` (reservada; esta app no muestra título)

Si falta `Scary_Zombie.ttf`, la app funciona igual, pero los botones salen con la fuente normal del sistema en negrita. Con el archivo puesto, hay que volver a compilar.

## Qué hace

- Pestañas: **Carpetas**, **Fecha**, **Nombre** y **Todo** (botones al 80% del tamaño base). Fecha y Nombre (y Carpetas) tienen botón para invertir el orden. La fecha es la del archivo.
- Cada carpeta se muestra como su portada, con el **nombre arriba** y la **cantidad de archivos abajo** (sobre la imagen).
- **Carpetas enteras:** dejando apretada una carpeta se elige (se pueden elegir varias) y se puede **borrar** (las fotos y videos de adentro y la carpeta si queda vacía), **mover** o **copiar** (la carpeta entera, con todo su contenido, adentro de otra carpeta que se elige) y **proteger/desproteger** (ocultar con contraseña). También muestra la ruta.
- Solo lista fotos y videos. No soporta audio (wav, mp3, etc.).
- Reproduce imágenes animadas (GIF, WebP animado, etc.) y videos (play/pausa, barra, compartir y borrar; el volumen lo maneja el teléfono).
- Visor con zoom de pellizco, arrastre y deslizar para pasar de una a otra. Doble toque vuelve al tamaño original.
- Selección múltiple (mantené apretada una foto): compartir, mover, copiar, renombrar (de a una), info, borrar.
- Borrar es definitivo (sin papelera, con confirmación).
- Editar: recortar, girar izquierda/derecha, voltear horizontal y vertical. Guarda reemplazando el original o como copia.
- Info de la imagen (datos del archivo, resolución, EXIF).
- Duplicados y parecidos: busca archivos idénticos (mismo contenido) e imágenes que se ven casi iguales; permite marcar y borrar.
- Carpetas ocultas con contraseña: elegí la carpeta (dejala apretada) y tocá **Proteger**. Para ver las ocultas, **10 toques seguidos en cualquier parte de la pantalla** (cada toque a menos de 0,8 s del anterior) y poner la contraseña. La primera vez pide crear la contraseña. Al sacar la app a segundo plano se vuelven a ocultar.
- Sin splash, sin sonidos de inicio o cierre y sin cartel de título.

## Cosas a tener en cuenta

- Ocultar una carpeta solo la esconde dentro de esta app; los archivos siguen en el teléfono y otras apps los ven.
- Editar trabaja con imágenes de hasta 4096 px de lado largo (las más grandes se achican al editar). Al guardar se pierden los datos EXIF.
- Las imágenes animadas no se pueden editar (se aplanarían).
- La app pide `MANAGE_EXTERNAL_STORAGE`, por eso no se puede subir a Google Play. Para uso personal no hay problema.
- Android mínimo: 9 (API 28).

## Para seguir el proyecto en otra sesión (otra IA)

Todo el código está en `app/src/main/java/com/pvm/zombiegallery/`:

| Archivo | Para qué sirve |
|---|---|
| `App.kt` | Estado global: contraseña, carpetas ocultas, conteo de 10 toques, fuente, orden elegido |
| `BaseActivity.kt` | Cuenta los toques de todas las pantallas |
| `MainActivity.kt` | Pantalla principal: pestañas, selección múltiple y acciones |
| `GridAdapter.kt` | Cuadrícula de miniaturas, carpetas y encabezados |
| `ViewerActivity.kt` | Visor con paginado, zoom, videos y acciones |
| `ZoomImageView.kt` | Imagen con zoom/arrastre/doble toque |
| `EditActivity.kt`, `CropView.kt` | Edición (recortar, girar, voltear) |
| `DuplicatesActivity.kt` | Búsqueda de duplicados y parecidos |
| `FileOps.kt` | Borrar, renombrar, mover, copiar, compartir, guardar imagen editada |
| `Repo.kt`, `Model.kt` | Lectura de fotos/videos (MediaStore) y modelos |
| `Z.kt` | Diálogos, contraseña, info, carpeta destino |
| `Img.kt` | Decodificación y miniaturas |

Reglas del proyecto (pedidas por el usuario):

- Interfaz en español argentino (voseo).
- Aspecto zombie: fondo oscuro, verde zombie, fuente Scary_Zombie en botones.
- Sin splash, sin sonidos de inicio/fin y sin cartel de título.
- La imagen "Zombie Button" se crea pero no se usa hasta que el usuario lo pida.
- No empezar a compilar ni construir cambios grandes hasta que el usuario lo diga.
- La compilación se hace en GitHub Actions (`.github/workflows/build.yml`); localmente se puede probar con `./gradlew assembleDebug` si hay Android SDK.

Nota: este código se escribió sin poder compilarlo en la sesión donde se creó (no había Android SDK). Si GitHub Actions marca errores de compilación, hay que corregirlos a partir del log.
