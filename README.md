<div align="center">

<img src="docs/portada.png" alt="AuroraLab, estudio de música libre para Android, Windows y Linux" width="100%">

# AuroraLab

**Un estudio de música completo para Android, Windows y Linux, con motor de audio propio y código abierto.**<br>
Gratis, sin cuentas, sin anuncios y sin conexión.

[![Android](https://img.shields.io/badge/⬇_Android-8_o_superior-2dd4bf?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-android)
[![Windows](https://img.shields.io/badge/⬇_Windows-10_u_11-818cf8?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-windows)
[![Linux](https://img.shields.io/badge/⬇_Linux-Debian_y_Ubuntu-e85fd9?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-linux)
[![Probar en el navegador](https://img.shields.io/badge/▶_Tocar_en_el_navegador-kadmiel.cl%2FAuroraLab-a855f7?style=for-the-badge)](https://kadmiel.cl/AuroraLab)

![Versión](https://img.shields.io/badge/versión-0.4.1_de_prueba-a855f7)
[![Licencia GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-2dd4bf)](LICENSE)
![C++17](https://img.shields.io/badge/motor-C++17-00599c?logo=cplusplus&logoColor=white)
![Kotlin](https://img.shields.io/badge/interfaz-Kotlin-7f52ff?logo=kotlin&logoColor=white)
[![Motor](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml)
[![App](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml)

[Características](#-características) · [Capturas](#-capturas) · [Guía de uso](#-guía-de-uso) · [Hoja de ruta](#-hoja-de-ruta) · [Desarrollo](#-desarrollo) · [Arquitectura](#-arquitectura) · [Licencia](#-licencia)

</div>

---

> **Versión de prueba.** Está completa, pero todavía necesita uso real en más teléfonos y computadores. Si algo falla, [cuéntalo aquí](https://github.com/gbrss/AuroraLab/issues).

## ✨ Características

| | |
| --- | --- |
| 📥 **Importar MIDI** | Un archivo `.mid` se convierte en canción: cada instrumento en su máquina y los compases repetidos en un mismo patrón |
| 🎛️ **Ácida** | Bajo de filtro resonante: cuatro ondas, acento, vaivén, saturación y deslizamiento |
| 🥁 **Pulso** | Caja de ritmos de ocho golpes sintetizados, con tono, golpe, caída y nivel |
| 🔺 **Prisma** | Sintetizador de ocho voces en estéreo, con dos osciladores, filtro y envolvente |
| 🌌 **Velo** | Pad armónico para acordes: dibujas con el dedo los 16 armónicos del sonido |
| 🔔 **Cobre** | Síntesis FM de cuatro operadores y ocho conexiones: pianos eléctricos, campanas y metales |
| 🎹 **Giro** | Órgano de ruedas con nueve barras, percusión y parlante giratorio |
| 🎸 **Fibra** | Cuerdas calculadas con su física: nailon, acero, arpa, clavecín y arco |
| 🌊 **Marea** | Siete sierras por voz para acordes y melodías enormes |
| 👾 **Píxel** | El sonido se escribe con fórmulas de 8 bits, y dos de ellas se mezclan |
| ✨ **Efectos** | 24 distintos, con hasta cuatro perillas: distorsión, compresor, coro, flanger, fases, retardo, sala, ecualizador, cabina, vinilo, puerta y más. Dos por máquina y dos en el máster |
| 📈 **Automatización** | Cualquier perilla se mueve sola: grábala en vivo o dibuja su curva |
| 📤 **Exportar** | Canción, zona o patrón a WAV en estéreo, y las notas a MIDI |
| 🎚️ **Mezcla y máster** | Hasta 14 máquinas con ecualizador, eco a tempo, reverberación, lado, silencio y solo |
| 🗂️ **Canción** | Línea de tiempo para poner, mover, alargar y repetir patrones, de hasta 999 compases |
| 🎼 **Patrones** | 64 patrones de 1 a 8 compases, con notas de cualquier largo y fuerza propia |
| ✏️ **Editor táctil** | Dibujar, elegir, copiar, pegar, imán, zoom y 80 pasos de deshacer |
| ⏺️ **Grabación en vivo** | Compensa la latencia de la salida de audio y ajusta las notas a la rejilla |
| 🎹 **Controlador USB** | Reconoce controladores MIDI al conectarlos y maneja cualquier perilla de la app |
| 💾 **Archivos** | Canciones y presets de cada máquina para guardar, importar, exportar y compartir |
| ⏱️ **Ritmo** | Tempo de 40 a 240 BPM, marcación por toques, metrónomo y shuffle |
| ⚡ **Baja latencia** | AAudio u OpenSL ES en Android, WASAPI en Windows, PulseAudio, ALSA o JACK en Linux |
| 🔄 **Se actualiza sola** | Avisa cuando hay una versión nueva y la instala desde el menú |
| 🌍 **Seis idiomas** | Español, inglés, francés, portugués, alemán y ruso |
| 🔒 **Privado** | No pide permisos ni usa internet |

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

### Efectos

<img src="docs/efectos.png" alt="Dos efectos por máquina" width="760">

### Automatización

<img src="docs/automatizacion.png" alt="Curva del filtro bajo las notas" width="760">

### Mezcla

<img src="docs/mezcla.png" alt="Un canal por máquina" width="760">

### Editor de patrones

<img src="docs/editor.png" alt="Editor de notas con herramientas y fuerza" width="760">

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
| **Z** a **M**, y **Q** a **I** | Tocar dos octavas, con las teclas negras en la fila de arriba |
| **Espacio** | Reproducir o detener |
| **Ctrl + Z** | Deshacer |

### 📈 Automatizar una perilla

- **En vivo**: con **Patrón** sonando, pulsa grabar y mueve la perilla. Queda con una marca ámbar.
- **A mano**: en **Editar**, toca **Fuerza**, elige la perilla y dibuja su curva bajo las notas.

### 📤 Exportar

Abre **Menú > Exportar o compartir**, elige WAV, MIDI o proyecto y qué parte quieres. El WAV se calcula más rápido que en vivo y sin cortes.

### 🔄 Actualizar

Al abrir, AuroraLab consulta el número de la última versión. Si hay una nueva, aparece un punto ámbar en **Menú**: entra, toca **Actualizar** y luego **Descargar e instalar**. Tus canciones y presets se conservan.

- La primera vez, **Android** pide permiso para que AuroraLab instale apps.
- En **Linux** con el `.deb`, el sistema pide tu clave.
- Cada archivo se comprueba con su huella SHA-256 antes de instalarlo.
- No se envía nada tuyo, y puedes apagar el aviso en la misma pantalla.

### 📥 Importar un MIDI

1. Abre **Menú > Importar MIDI o canción** y elige el archivo. También puedes abrirlo desde el explorador con AuroraLab.
2. Entra en **Canción** con todo en su lugar: toca un trozo dos veces para editar sus notas.
3. Cambia los sonidos con las flechas de cada máquina y equilibra todo en **Mezcla**.

Se respetan notas, fuerza, pedal, volumen y lado. Si el archivo cambia de tempo, queda el que más dura, y si tiene más de 14 pistas entran las que más tocan.

### 🎹 Conectar un controlador

1. Conéctalo por USB. Si el teléfono lo necesita, usa un adaptador OTG.
2. Abre **MIDI**: aparecerá solo.
3. Para usar sus perillas, pulsa **Asignar una perilla**, toca la que quieras y mueve la del controlador.

### 💾 Formato de los presets

Un archivo `.aurora` es texto JSON. Cada parámetro va de 0 a 1 y los que falten toman su valor inicial.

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
- [ ] Cinta, un sampler con tus grabaciones, y muestras propias en Pulso
- [ ] Verbo, un vocoder, y Trama, una máquina modular
- [ ] Ajustes según el uso real, y versión 1.0
- [ ] [Comunidad](docs/COMUNIDAD.md): compartir sonidos, skins y canciones, remixes y colaboraciones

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

En cada cambio, GitHub Actions prueba el motor en Linux y Windows, compila el APK y lo usa en Android 11, 14 y 15 emulados: cambia de idioma, pone efectos, exporta a WAV y MIDI, importa canciones y presets y conecta un controlador virtual. También instala el programa en Windows y Linux, lo hace sonar y exporta una canción.

**El sonido**, medido sin oírlo (con Python, numpy y scipy):

```bash
python3 herramientas/laboratorio/laboratorio.py               # todas las mediciones
python3 herramientas/laboratorio/laboratorio.py clics prisma  # una medición y una máquina
```

> `gradle/prueba.jks` es una clave **pública**, solo para que las versiones de prueba se actualicen entre sí. No firmes con ella nada que vayas a distribuir como definitivo.

## 🧩 Arquitectura

```text
engine/                 Motor en C++17, sin dependencias
  include/auroralab/    API pública
  src/                  Un archivo por máquina, efectos, secuenciador y mezcla
  web/                  El mismo motor en WebAssembly, para tocar Ácida en el navegador
  tests/                Afinación, aliasing, ritmo, MIDI e hilos
app/src/
  commonMain/           Estado e interfaz (Compose Multiplatform)
  nativoMain/           Puente JNI con el motor, común a los tres sistemas
  androidMain/          Oboe, MIDI USB y archivos
  desktopMain/          Programa para Windows y Linux, con miniaudio
herramientas/
  laboratorio/          Mide el sonido: clics, ruido digital, sonoridad y consumo
  prueba_android.py     Usa la app en un Android emulado
```

- El hilo de audio no reserva memoria ni espera a otros hilos: recibe órdenes por colas.
- Los osciladores usan PolyBLEP y el filtro trabaja al doble de frecuencia para reducir el aliasing.
- El secuenciador ubica cada nota en su muestra exacta, sin depender del tamaño del búfer.

## 📄 Licencia

Copyright © 2026 [Kadmiel Software](https://kadmiel.cl). AuroraLab es software libre bajo la [GPL-3.0](LICENSE): puedes usarlo, estudiarlo, modificarlo y compartirlo, manteniendo la misma licencia.

Usa [Oboe](https://github.com/google/oboe) y [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache 2.0), [miniaudio](https://github.com/mackron/miniaudio) (dominio público o MIT-0) y las tipografías [Saira](https://github.com/Omnibus-Type/Saira) ([OFL](docs/LICENCIA-Saira.txt)) y, en ruso, [Roboto Condensed](https://github.com/googlefonts/roboto-classic) ([OFL](docs/LICENCIA-Roboto.txt)).

AuroraLab es un proyecto independiente. Todo su código, sonidos y gráficos son propios.
