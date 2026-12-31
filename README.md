<div align="center">

<img src="docs/portada.png" alt="AuroraLab, estudio de música libre para Android, Windows y Linux" width="100%">

# AuroraLab

**Un estudio de música completo para Android, Windows y Linux, con motor de audio propio y código abierto.**<br>
Gratis, sin cuentas, sin anuncios y sin conexión.

[![Android](https://img.shields.io/badge/⬇_Android-9_o_superior-2dd4bf?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-android)
[![Windows](https://img.shields.io/badge/⬇_Windows-10_u_11-818cf8?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-windows)
[![Linux](https://img.shields.io/badge/⬇_Linux-Debian_y_Ubuntu-e85fd9?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-linux)
[![Probar en el navegador](https://img.shields.io/badge/▶_Tocar_en_el_navegador-kadmiel.cl%2FAuroraLab-a855f7?style=for-the-badge)](https://kadmiel.cl/AuroraLab)

![Versión](https://img.shields.io/badge/versión-0.10.0-a855f7)
[![Licencia GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-2dd4bf)](LICENSE)
![C++17](https://img.shields.io/badge/motor-C++17-00599c?logo=cplusplus&logoColor=white)
![Kotlin](https://img.shields.io/badge/interfaz-Kotlin-7f52ff?logo=kotlin&logoColor=white)
[![Motor](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml)
[![App](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml)

[Características](#-características) · [Capturas](#-capturas) · [Guía de uso](#-guía-de-uso) · [Hoja de ruta](#-hoja-de-ruta) · [Desarrollo](#-desarrollo) · [Arquitectura](#-arquitectura) · [Licencia](#-licencia)

</div>

---

> Si algo falla o se te ocurre una mejora, [cuéntalo aquí](https://github.com/gbrss/AuroraLab/issues).

## ✨ Características

| | |
| --- | --- |
| 📥 **Importar MIDI** | Un archivo `.mid` se convierte en canción: cada parte con su instrumento grabado y los compases repetidos en un mismo patrón |
| 🎛️ **Ácida** | Bajo de filtro resonante: cuatro ondas, acento, vaivén, saturación y deslizamiento |
| 🥁 **Pulso** | Caja de ritmos de ocho golpes, sintetizados o con grabaciones, con tono, golpe, caída y nivel |
| 🔺 **Prisma** | Sintetizador de ocho voces en estéreo, con dos osciladores, filtro y envolvente |
| 🌌 **Velo** | Pad armónico para acordes: dibujas con el dedo los 16 armónicos del sonido |
| 🔔 **Cobre** | Síntesis FM de cuatro operadores y ocho conexiones: pianos eléctricos, campanas y metales |
| 🎹 **Giro** | Órgano de ruedas con nueve barras, percusión y parlante giratorio |
| 🎸 **Fibra** | Cuerdas calculadas con su física: nailon, acero, arpa, clavecín y arco |
| 🌊 **Marea** | Siete sierras por voz para acordes y melodías enormes |
| 👾 **Píxel** | El sonido se escribe con fórmulas de 8 bits, y dos de ellas se mezclan |
| 📼 **Cinta** | Sampler con 36 instrumentos grabados de verdad: piano, guitarras, cuerdas, vientos, percusión y batería. También toca tus propios sonidos |
| 🎤 **Verbo** | Canta la letra que escribas, en español: mujer, hombre, niño, robot, coro, gigante o susurro. También es un vocoder que canta con tu voz grabada o con otra máquina |
| 🔌 **Trama** | Sintetizador modular: doce lugares, 27 módulos y cables que se tiran con el dedo. Trae 25 montajes listos, diez de ellos arpegios |
| 🎙️ **Tus sonidos** | Impórtalos en WAV, FLAC, MP3, OGG, AIFF o SFZ, o grábalos con el micrófono. AuroraLab reconoce la nota, busca el bucle y los corta en golpes |
| ✨ **Efectos** | 24 distintos, con hasta cuatro perillas: distorsión, compresor, coro, flanger, fases, retardo, sala, ecualizador, cabina, vinilo, puerta y más. Dos por máquina y dos en el máster |
| 📈 **Automatización** | Cualquier perilla se mueve sola: grábala en vivo o dibuja su curva |
| 📤 **Exportar** | Canción, zona o patrón a WAV u OGG, todo junto o cada máquina en su archivo, y las notas a MIDI |
| 🎚️ **Mezcla y máster** | Hasta 14 máquinas con ecualizador, eco a tempo, reverberación, lado, anchura, silencio, solo en grupo y bombeo con el bombo. En el máster, ecualizador y limitador siempre a mano |
| 🗂️ **Canción** | Línea de tiempo para poner, mover, alargar y repetir patrones, de hasta 999 compases, e insertar o quitar compases en medio |
| 🎼 **Patrones** | 64 patrones de 1 a 8 compases, con notas de cualquier largo y fuerza propia |
| ✏️ **Editor táctil** | Dibujar, elegir por zona o por tiempo, transponer, copiar, pegar, imán, zoom, y 80 pasos de deshacer y rehacer |
| 🥁 **Estilos** | 18 géneros, de rock y metal a cumbia, salsa y reggaetón, con ritmos para Pulso y bajos y acordes para las demás. Cada uno con base, variación y remate |
| 🎹 **Acordes con un dedo** | Los siete que calzan con la escala, en una fila sobre el teclado |
| 🧱 **Secciones** | Intro, verso, coro y las que quieras, para duplicarlas o moverlas enteras |
| 💾 **Respaldo** | Canciones, presets, grabaciones y temas en un solo archivo |
| 🎶 **Escalas** | Fija el teclado a una de doce escalas y no hay nota fuera de lugar, tampoco desde tu controlador |
| ⏺️ **Grabación en vivo** | Compensa la latencia de la salida de audio y ajusta las notas a la rejilla |
| 🎹 **Controlador USB** | Reconoce controladores MIDI al conectarlos y maneja cualquier perilla de la app, y también reproducir, detener y grabar |
| 💾 **Archivos** | Canciones y presets de cada máquina para guardar, importar, exportar y compartir |
| ⏱️ **Ritmo** | Compases de 3/4 a 7/4, tempo de 40 a 240 BPM, marcación por toques, metrónomo y shuffle |
| ⚡ **Baja latencia** | AAudio u OpenSL ES en Android, WASAPI en Windows, PulseAudio, ALSA o JACK en Linux |
| 🔄 **Se actualiza sola** | Avisa cuando hay una versión nueva y la instala desde el menú |
| 🎨 **Temas** | Nueve listos, claros y oscuros, y un editor para hacer el tuyo: colores, estilo de perillas y foto de fondo |
| 🌍 **Seis idiomas** | Español, inglés, francés, portugués, alemán y ruso |
| 🔒 **Privado** | Nada tuyo sale del equipo. El micrófono se pide recién si quieres grabar |

## 📸 Capturas

<div align="center">

### Una canción importada de un MIDI

<img src="docs/importada.png" alt="Línea de tiempo con seis instrumentos" width="760">

### Ácida

<img src="docs/acida.png" alt="Panel de Ácida con perillas, patrones y teclado" width="760">

### Pulso

<img src="docs/pulso.png" alt="Caja de ritmos con ocho golpes" width="760">

### Prisma

<img src="docs/prisma.png" alt="Sintetizador con osciladores, filtro y envolvente" width="760">

### Velo

<img src="docs/velo.png" alt="Pad armónico con 16 barras para dibujar" width="760">

### Cobre

<img src="docs/cobre.png" alt="Cuatro operadores FM y su diagrama de conexiones" width="760">

### Giro

<img src="docs/giro.png" alt="Órgano con nueve barras" width="760">

### Fibra

<img src="docs/fibra.png" alt="Cuerdas físicas" width="760">

### Marea

<img src="docs/marea.png" alt="Siete sierras con filtro y envolvente" width="760">

### Píxel

<img src="docs/formulas.png" alt="Editor de fórmulas de 8 bits" width="760">

### Cinta

<img src="docs/cinta.png" alt="Sampler con la onda del sonido, tono, filtro, forma y vaivén" width="760">

### Editor de grabaciones

<img src="docs/cinta-editor.png" alt="La onda con su comienzo, final y bucle, y el mapa de teclas" width="760">

### Verbo

<img src="docs/verbo.png" alt="Una boca que canta la letra, con las perillas de la voz" width="760">

### La letra sobre las notas

<img src="docs/verbo-notas.png" alt="Cada nota con la sílaba que canta" width="760">

### Trama

<img src="docs/trama-cables.png" alt="Módulos unidos con cables de colores" width="760">

### Tus sonidos

<img src="docs/grabaciones.png" alt="Grabaciones propias, con botones para importar y grabar" width="760">

### Efectos

<img src="docs/efectos.png" alt="Dos efectos por máquina" width="760">

### Automatización

<img src="docs/automatizacion.png" alt="Curva del filtro bajo las notas" width="760">

### Mezcla

<img src="docs/mezcla-llena.png" alt="Siete canales a la vista y el Máster, con dos máquinas en Solo" width="760">

<img src="docs/bombeo.png" alt="Las máquinas que bajan con cada bombo" width="760">

### Acordes y secciones

<img src="docs/acordes.png" alt="Una fila de acordes sobre el teclado" width="760">

<img src="docs/secciones.png" alt="Intro, verso y coro sobre la línea de tiempo" width="760">

### Máster

<img src="docs/master.png" alt="Eco, espacio, ecualizador, limitador y volumen de la salida" width="760">

### Escalas

<img src="docs/escala.png" alt="Doce escalas para el teclado" width="760">

### Editor de patrones

<img src="docs/editor.png" alt="Editor de notas con herramientas y fuerza" width="760">

### Temas

<img src="docs/skins.png" alt="Temas de fábrica" width="760">

<img src="docs/skin-editor.png" alt="Editor de temas, con cinco colores y una foto de fondo" width="760">

<img src="docs/skin-foto.png" alt="Prisma con un tema propio" width="760">

</div>

## 🚀 Guía de uso

1. Descarga AuroraLab para tu sistema desde [kadmiel.cl/AuroraLab](https://kadmiel.cl/AuroraLab) y ábrelo.
   - **Android** pedirá permiso para instalar apps de ese origen.
   - **Windows** mostrará un aviso porque el instalador no está firmado: **Más información > Ejecutar de todas formas**. También hay un `.zip` que no se instala.
   - **Linux**: `sudo apt install ./AuroraLab-Linux.deb`, o descomprime el `.tar.gz` y abre `AuroraLab/bin/AuroraLab`.
2. Pulsa **Reproducir**, mueve las perillas y elige otros presets con las flechas.
3. Entra en **Editar** para cambiar las notas.

| Gesto | Acción |
| --- | --- |
| Arrastrar una perilla | Cambiar su valor |
| Doble toque en una perilla | Volver al valor inicial |
| Deslizar el nombre del preset | Preset anterior o siguiente |
| Tocar la rejilla | Crear una nota |
| Arrastrar una nota, o su borde derecho | Moverla, o cambiar su largo |
| Doble toque en una nota | Borrarla |
| Arrastrar la columna de notas | Subir o bajar la vista |

### ⌨️ Teclado del computador

| Tecla | Acción |
| --- | --- |
| **A** a **Ñ** | Tocar las teclas blancas |
| **W E T Y U O P** | Tocar las negras |
| **Z** y **X** | Bajar y subir la octava |
| **1** a **0** | Elegir la fuerza |
| **Shift** | Sostener las notas mientras está abajo |
| **Espacio** | Reproducir o detener |
| **Ctrl + Z** | Deshacer |
| **Ctrl + Y** | Rehacer |

### 📈 Automatizar una perilla

- **En vivo**: con **Patrón** sonando, pulsa grabar y mueve la perilla. Queda con una marca ámbar.
- **A mano**: en **Editar**, toca **Fuerza**, elige la perilla y dibuja su curva bajo las notas.

### 📤 Exportar

Abre **Menú > Exportar o compartir**, elige WAV, OGG, MIDI o proyecto y qué parte quieres. El audio se calcula más rápido que en vivo y sin cortes.

Con **Por máquina** sale un ZIP con un archivo de audio para cada una, todos del mismo largo, para mezclarlos en otro programa. Llevan su canal, sus efectos, el eco y el espacio, pero no los efectos, el ecualizador ni el limitador del máster.

### 🎼 Compás y estructura

- Toca **4/4**, a la derecha, para cambiar el compás de toda la canción.
- En **Canción**, abre **Compases**, elige un tramo en la regla y pulsa **Insertar** o **Quitar**: lo que sigue se corre solo, y los patrones cortados continúan donde iban.
- Los golpes de **Pulso** responden a dónde los tocas: arriba suenan suave y, mientras más abajo, más fuerte. Al grabar queda esa fuerza.
- En **Pulso**, abre **Estilos** y toca uno para oírlo en el patrón. Trae su batería y, si quieres, su tempo.
- Toca dos veces el título de una máquina para cambiarle el nombre.
- En **Rack** también puedes cambiarle el nombre, duplicarla con sus patrones o reemplazarla por otra sin perder los patrones, la canción ni la mezcla.

### 🎨 Hacer un tema

En **Menú**, entra a **Temas** y toca uno para usarlo. Con **Crear el mío** partes del que tengas puesto:

- Son cinco colores: fondo, paneles, dos acentos y texto. Los demás tonos salen de ellos, y cada máquina conserva uno propio.
- Las perillas tienen cuatro estilos: luces, aguja, anillo y plano.
- Puedes poner una foto de fondo, oscurecerla, desenfocarla y tomar los colores de ella.
- Si algo cuesta leerlo, aparece un aviso, y **Corregir** ajusta la luz lo justo.
- Mientras lo haces puedes recorrer toda la app para verlo. Al guardarlo, queda junto a los demás.

Un tema se exporta como archivo `.auroraskin`, con su foto adentro. La foto se achica y se le quitan los datos de la cámara, como el lugar y la fecha.

### 🔄 Actualizar

Al abrir, AuroraLab consulta el número de la última versión. Si hay una nueva, aparece un punto ámbar en **Menú**: entra, toca **Actualizar** y luego **Descargar e instalar**. Tus canciones y presets se conservan.

- La primera vez, **Android** pide permiso para que AuroraLab instale apps.
- En **Linux** con el `.deb`, el sistema pide tu clave.
- Cada archivo se comprueba con su huella SHA-256 antes de instalarlo.
- No se envía nada tuyo, y puedes apagar el aviso en la misma pantalla.

### 🎙️ Tocar tus propios sonidos

1. En **Cinta**, pulsa **+** y luego **Importar sonidos** o **Grabar con el micrófono**. Desde Android también puedes compartir un audio de otra app con AuroraLab.
2. AuroraLab se salta el silencio, reconoce la nota y deja el sonido repartido en el teclado. Con varios archivos, cada uno va a su nota.
3. Toca la onda para abrir el editor. Arrastra el comienzo, el final y el bucle, y acércate con dos dedos o la rueda.

| Herramienta | Qué hace |
| --- | --- |
| **Buscar bucle** | Encuentra un tramo que se puede repetir sin que se note la unión |
| **Afinar** | Escucha la nota y ajusta la raíz |
| **Cortar en golpes** | Separa un ritmo y deja un golpe por tecla |
| **Repartir por nota** | Ordena todas las grabaciones en el teclado |
| **El mapa** | Mueve o estira cada grabación por teclas y por fuerza |

- En **Pulso**, toca el nombre de un golpe para reemplazarlo por un sonido tuyo.
- Los instrumentos **SFZ** se importan junto con sus sonidos, o en un ZIP.
- Una canción o un preset con grabaciones propias se exporta con ellas dentro: en otro equipo suena igual.

### 🎤 Hacer cantar a Verbo

1. Toca la boca, escribe la letra y pulsa **Listo**. Puede ser una para todos los patrones o distinta en cada uno.
2. Toca el teclado o pon notas en **Editar**: cada una canta la sílaba que sigue, y las que suenan juntas dicen la misma.
3. Elige una voz con las flechas y ajústala con **Boca**, **Timbre**, **Humano** y **Aire**.

| Escribes | Qué pasa |
| --- | --- |
| `lu_na` | La sílaba *lu* dura una nota más |
| `can-ción` | El guion corta la sílaba donde tú digas |
| `te'amo` | El apóstrofo une dos palabras en una nota |

- **Modo Frase**: cada nota dice una línea completa de la letra.
- **Canta: Tu voz**: graba o importa una frase, y Verbo la lleva a las notas que toques.
- **Canta: Máquina**: Verbo toma el sonido de otra máquina de la canción, como un vocoder clásico.
- La pronunciación es la del español. Se entiende mejor en notas graves y medias que en las muy agudas.

### 🔌 Conectar módulos en Trama

1. Abre **Cables**. Toca un lugar vacío para poner un módulo.
2. Arrastra desde una salida, a la derecha de un módulo, hasta una entrada, a la izquierda de otro. También puedes tocar primero uno y después el otro.
3. Para sacar un cable, arrástralo desde su entrada hacia afuera, o toca la entrada y luego **Sacar el cable**.

| Grupo | Módulos |
| --- | --- |
| **Fuentes** | Oscilador, Enjambre, Operador, Ruido, Cuerda |
| **Forma** | Filtro, Escalera, Vocal, Anillo, Pliegue, Bits |
| **Control** | Envolvente, Golpe, Vaivén, Azar, Control, Comparar |
| **Ritmo** | Arpegio, Reloj, Secuencia, Escala |
| **Mezcla** | Nivel, Mezcla, Cruce |
| **Espacio** | Eco, Coro, Lados |

- Sin cable, las fuentes siguen la tecla y las envolventes, la puerta: con un oscilador unido a la salida ya suena.
- Lo que entra por **Nota** se suma a la tecla, así una secuencia se toca en cualquier tono.
- **Arpegio** no necesita cables: ponlo en un lugar, mantén un acorde y lo toca nota por nota, al tempo de la canción. Puede subir, bajar, ir y volver, ir al azar, seguir el orden en que tocas o repetir el acorde.
- Un cable puede volver hacia atrás. Lo que se descontrola satura, pero no revienta.
- Arrastra un módulo desde su centro para cambiarlo de lugar: sus cables lo siguen.

### 📥 Importar un MIDI

1. Abre **Menú > Importar un archivo** y elige el archivo. También puedes abrirlo desde el explorador con AuroraLab.
2. Entra en **Canción** con todo en su lugar: toca un trozo dos veces para editar sus notas.
3. Cambia los sonidos con las flechas de cada máquina y equilibra todo en **Mezcla**.

Se respetan notas, fuerza, pedal, volumen y lado. Si el archivo cambia de tempo, queda el que más dura, y si tiene más de 14 pistas entran las que más tocan.

### 🎹 Conectar un controlador

1. Conéctalo por USB. Si el teléfono lo necesita, usa un adaptador OTG.
2. Abre **MIDI**: aparecerá solo.
3. Para usar sus perillas, pulsa **Asignar una perilla**, toca la que quieras y mueve la del controlador.
4. Para sus botones, toca **Reproducir**, **Detener** o **Grabar** en esa misma pantalla y aprieta el del controlador. Los que mandan mensajes de transporte MIDI o MMC funcionan sin asignarlos.

### 💾 Formato de los presets

Un archivo `.aurora` es texto JSON. Cada parámetro va de 0 a 1 y los que falten toman su valor inicial. Si usa grabaciones propias es un ZIP, con ese texto y los sonidos dentro.

```json
{
  "formato": "auroralab-preset",
  "version": 1,
  "maquina": "acida",
  "nombre": "Mi bajo",
  "parametros": { "corte": 0.34, "resonancia": 0.68, "onda": 0 }
}
```

## 🗺️ Hoja de ruta

- [x] Motor de audio, Ácida, patrones, controlador USB y presets
- [x] Pulso, Prisma, mezcla, máster y canciones
- [x] Importar canciones desde archivos MIDI
- [x] Exportar a WAV y a MIDI
- [x] Velo y efectos por máquina
- [x] Automatización de perillas
- [x] Versiones para Windows y Linux
- [x] Inglés, francés, portugués, alemán y ruso
- [x] Cobre, Giro, Fibra, Marea, Píxel y 24 efectos
- [x] Cinta, un sampler con instrumentos grabados y tus propios sonidos, también en Pulso
- [x] Verbo, una voz que canta tu letra, y vocoder
- [x] Trama, un sintetizador modular con cables
- [x] Compases de 3/4 a 7/4, escalas, máster fijo, exportar por máquina y en OGG
- [x] Temas, y un editor para hacer los propios
- [x] Mezclador nuevo, solo en grupo, bombeo, estilos para bajos y acordes, secciones y respaldo
- [ ] Humanizar, probabilidad por nota, primeros pasos y canciones de ejemplo
- [ ] Ajustes según el uso real, y versión 1.0
- [ ] [Comunidad](docs/COMUNIDAD.md): compartir sonidos, temas y canciones, remixes y colaboraciones

## 🛠️ Desarrollo

**El motor**, sin Android:

```bash
cmake -S engine -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build
ctest --test-dir build --output-on-failure
```

**El programa para Windows o Linux**, con JDK 17:

```bash
cmake -S app/src/desktopMain/cpp -B build/motor -DCMAKE_BUILD_TYPE=Release
cmake --build build/motor --config Release
mkdir -p app/src/desktopMain/resources/nativo
cp build/motor/libauroralab.so app/src/desktopMain/resources/nativo/    # auroralab.dll en Windows
./gradlew :app:run
```

**La app de Android**, con JDK 17 y el SDK de Android:

```bash
./gradlew :app:assemblePrueba     # APK en app/build/outputs/apk/prueba
./gradlew :app:desktopTest        # pruebas de la interfaz
./gradlew :app:capturas           # dibuja las pantallas en docs/
```

En cada cambio, GitHub Actions compila la app, corre las pruebas de la lógica y dibuja las pantallas, en unos cinco minutos. Si cambia el motor, también lo prueba en Linux y Windows. Al publicar, instala y usa la app en esos dos sistemas. Con `[completa]` en el mensaje la recorre además en Android 11, 14 y 15 emulados, y con `[corta]`, unos minutos en el 15: cambia de idioma, pone efectos, exporta a WAV y MIDI, importa sonidos, canciones y presets, graba con el micrófono y conecta un controlador virtual. También instala el programa en Windows y Linux, lo hace sonar, importa un sonido y exporta canciones.

**Los instrumentos de Cinta**, desde las grabaciones originales (con Python, numpy, scipy y soundfile):

```bash
python3 herramientas/instrumentos.py traer          # baja solo las que se usan, unos 3 GB
python3 herramientas/instrumentos.py armar piano    # recorta, afina, busca bucles e iguala el volumen
python3 herramientas/instrumentos.py medir piano    # lo toca con el motor y mide el resultado
```

**El sonido**, medido sin oírlo (con Python, numpy y scipy):

```bash
python3 herramientas/laboratorio/laboratorio.py               # todas las mediciones
python3 herramientas/laboratorio/laboratorio.py clics prisma  # una medición y una máquina
```

> `gradle/prueba.jks` es una clave **pública**: con ella se firma por ahora el APK, para que las versiones se actualicen entre sí. Descárgalo solo de este repositorio o de kadmiel.cl. Antes de la 1.0 pasará a una clave privada.

## 🧩 Arquitectura

```text
engine/                 Motor en C++17, sin dependencias
  include/auroralab/    API pública
  src/                  Un archivo por máquina, efectos, secuenciador y mezcla
  web/                  El mismo motor en WebAssembly, para tocar Ácida en el navegador
  tests/                Afinación, aliasing, ritmo, MIDI e hilos
app/src/
  commonMain/           Estado e interfaz (Compose Multiplatform)
  nativoMain/           Puente JNI con el motor y lectura de archivos de audio, común a los tres sistemas
  androidMain/          Oboe, MIDI USB y archivos
  desktopMain/          Programa para Windows y Linux, con miniaudio
herramientas/
  laboratorio/          Mide el sonido: clics, ruido digital, sonoridad y consumo
  instrumentos.py       Arma los instrumentos de Cinta con grabaciones de dominio público
  golpes.py             Sintetiza las baterías Perreo y Dembow de Pulso
  prueba_android.py     Usa la app en un Android emulado
  estado.sh             Cómo terminaron las pruebas de un cambio
```

- El hilo de audio no reserva memoria ni espera a otros hilos: recibe órdenes por colas.
- Los osciladores usan PolyBLEP y el filtro trabaja al doble de frecuencia para reducir el aliasing.
- Las grabaciones se leen con 16 puntos por muestra y copias a media velocidad, para subir varias octavas sin ruido digital.
- El secuenciador ubica cada nota en su muestra exacta, sin depender del tamaño del búfer.

## 📄 Licencia

Copyright © 2026 [Kadmiel Software](https://kadmiel.cl). AuroraLab es software libre bajo la [GPL-3.0](LICENSE): puedes usarlo, estudiarlo, modificarlo y compartirlo, manteniendo la misma licencia.

Usa [Oboe](https://github.com/google/oboe) y [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache 2.0), [miniaudio](https://github.com/mackron/miniaudio) (dominio público o MIT-0) y las tipografías [Saira](https://github.com/Omnibus-Type/Saira) ([OFL](docs/LICENCIA-Saira.txt)) y, en ruso, [Roboto Condensed](https://github.com/googlefonts/roboto-classic) ([OFL](docs/LICENCIA-Roboto.txt)).

Los archivos de audio se abren con [dr_libs](https://github.com/mackron/dr_libs) y [stb_vorbis](https://github.com/nothings/stb), ambas de dominio público o MIT. Los OGG se escriben con [libogg](https://github.com/xiph/ogg) y [libvorbis](https://github.com/xiph/vorbis), de Xiph.Org ([BSD](docs/LICENCIA-Xiph.txt)).

### 🎻 Instrumentos grabados

Las baterías Perreo y Dembow de Pulso se sintetizaron para AuroraLab. Los instrumentos de Cinta y las demás baterías grabadas de Pulso parten de colecciones que sus autores dejaron en el dominio público ([CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/deed.es)). Gracias a quienes las grabaron:

| Colección | Autores | Qué aporta |
| --- | --- | --- |
| [Versilian Community Sample Library](https://github.com/sgossner/VCSL) | Versilian Studios y su comunidad | Piano, órgano, clavecín, arpa, saxofón, armónica, flauta dulce, ocarina, láminas, campanas, kalimba, copas y timbales |
| [VSCO 2 Community Edition](https://github.com/sgossner/VSCO-2-CE) | Sam Gossner, de Versilian Studios, y Simon Dalzell, de Ivy Audio | Cuerdas, maderas y bronces |
| [Virtuosity Drums](https://github.com/sfzinstruments/virtuosity_drums) | Versilian Studios, con Austin McMahon en la batería y percusión de Karoryfer | Batería y percusión latina |
| [Fashionbass](https://github.com/sfzinstruments/karoryfer.fashionbass), [Meatbass](https://github.com/sfzinstruments/karoryfer.meatbass) y [Emilyguitar](https://github.com/sfzinstruments/karoryfer.emilyguitar) | D. Smolken, de Karoryfer Samples | Bajo, contrabajo y guitarra limpia |
| [Discord SFZ GM Bank](https://github.com/sfzinstruments/Discord-SFZ-GM-Bank) | Jeff Learman y Versilian Studios | Piano eléctrico, guitarra acústica, pizzicato y trémolo |

AuroraLab es un proyecto independiente. Su código, sus gráficos y sus sonidos sintetizados son propios.
