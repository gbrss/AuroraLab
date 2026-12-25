<div align="center">

<img src="docs/portada.png" alt="AuroraLab, estudio de música libre para Android" width="100%">

# AuroraLab

**Un estudio de música completo en el teléfono, con motor de audio propio y código abierto.**<br>
Gratis, sin cuentas, sin anuncios y sin conexión.

[![Descargar el APK](https://img.shields.io/badge/⬇_Descargar_el_APK-Android_8_o_superior-2dd4bf?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-android)
[![Probar en el navegador](https://img.shields.io/badge/▶_Tocar_en_el_navegador-kadmiel.cl%2FAuroraLab-a855f7?style=for-the-badge)](https://kadmiel.cl/AuroraLab)

![Versión](https://img.shields.io/badge/versión-0.2.0_de_prueba-a855f7)
[![Licencia GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-2dd4bf)](LICENSE)
![C++17](https://img.shields.io/badge/motor-C++17-00599c?logo=cplusplus&logoColor=white)
![Kotlin](https://img.shields.io/badge/interfaz-Kotlin-7f52ff?logo=kotlin&logoColor=white)
[![Motor](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml)
[![App](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml)

[Características](#-características) · [Capturas](#-capturas) · [Guía de uso](#-guía-de-uso) · [Hoja de ruta](#-hoja-de-ruta) · [Desarrollo](#-desarrollo) · [Arquitectura](#-arquitectura) · [Licencia](#-licencia)

</div>

---

> **Versión de prueba.** Ya se puede hacer una canción completa. Lo que falta está en la [hoja de ruta](#-hoja-de-ruta).

## ✨ Características

| | |
| --- | --- |
| 📥 **Importar MIDI** | Un archivo `.mid` se convierte en canción: cada instrumento en su máquina y los compases repetidos en un mismo patrón |
| 🎛️ **Ácida** | Bajo de filtro resonante: cuatro ondas, acento, vaivén, saturación y deslizamiento |
| 🥁 **Pulso** | Caja de ritmos de ocho golpes sintetizados, con tono, golpe, caída y nivel |
| 🔺 **Prisma** | Sintetizador de ocho voces en estéreo, con dos osciladores, filtro y envolvente |
| 🎚️ **Mezcla y máster** | Hasta 14 máquinas con ecualizador, eco a tempo, reverberación, lado, silencio y solo |
| 🗂️ **Canción** | Línea de tiempo para poner, mover, alargar y repetir patrones, de hasta 999 compases |
| 🎼 **Patrones** | 64 patrones de 1 a 8 compases, con notas de cualquier largo y fuerza propia |
| ✏️ **Editor táctil** | Dibujar, elegir, copiar, pegar, imán, zoom y 80 pasos de deshacer |
| ⏺️ **Grabación en vivo** | Compensa la latencia de la salida de audio y ajusta las notas a la rejilla |
| 🎹 **Controlador USB** | Reconoce teclados MIDI al conectarlos y maneja cualquier perilla de la app |
| 💾 **Archivos** | Canciones y presets de cada máquina para guardar, importar, exportar y compartir |
| ⏱️ **Ritmo** | Tempo de 40 a 240 BPM, marcación por toques, metrónomo y shuffle |
| ⚡ **Baja latencia** | Oboe, con AAudio u OpenSL ES a elección |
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

### Mezcla

<img src="docs/mezcla.png" alt="Un canal por máquina" width="760">

### Editor de patrones

<img src="docs/editor.png" alt="Editor de notas con herramientas y fuerza" width="760">

</div>

## 🚀 Guía de uso

1. Descarga el APK desde [kadmiel.cl/AuroraLab](https://kadmiel.cl/AuroraLab) y ábrelo. Android pedirá permiso para instalar apps de ese origen.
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
- [ ] Exportar a WAV y a MIDI
- [ ] Velo (acordes) y efectos por máquina
- [ ] Automatización de perillas
- [ ] Versiones para Windows y Linux
- [ ] Inglés, francés, portugués, alemán y ruso

## 🛠️ Desarrollo

**El motor**, sin Android:

```bash
cmake -S engine -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build
ctest --test-dir build --output-on-failure
```

**La app**, con JDK 17 y el SDK de Android:

```bash
./gradlew :app:assemblePrueba     # APK en app/build/outputs/apk/prueba
./gradlew :app:desktopTest        # pruebas de la interfaz
./gradlew :app:capturas           # dibuja las pantallas en docs/
```

En cada cambio, GitHub Actions prueba el motor en Linux y Windows, compila el APK y lo usa en Android 11, 14 y 15 emulados: exporta e importa presets, importa una canción MIDI y conecta un controlador virtual.

> `gradle/prueba.jks` es una clave **pública**, solo para que las versiones de prueba se actualicen entre sí. No firmes con ella nada que vayas a distribuir como definitivo.

## 🧩 Arquitectura

```text
engine/                 Motor en C++17, sin dependencias
  include/auroralab/    API pública
  src/                  Ácida, Pulso, Prisma, efectos, secuenciador y mezcla
  web/                  El mismo motor en WebAssembly, para tocar Ácida en el navegador
  tests/                Afinación, aliasing, ritmo, MIDI e hilos
app/src/
  commonMain/           Estado e interfaz (Compose Multiplatform)
  androidMain/          Oboe, MIDI USB, archivos y puente JNI
  desktopMain/          Capturas de la interfaz
herramientas/           Prueba en Android y controlador virtual
```

- El hilo de audio no reserva memoria ni espera a otros hilos: recibe órdenes por colas.
- Los osciladores usan PolyBLEP y el filtro trabaja al doble de frecuencia para reducir el aliasing.
- El secuenciador ubica cada nota en su muestra exacta, sin depender del tamaño del búfer.

## 📄 Licencia

Copyright © 2026 [Kadmiel Software](https://kadmiel.cl). AuroraLab es software libre bajo la [GPL-3.0](LICENSE): puedes usarlo, estudiarlo, modificarlo y compartirlo, manteniendo la misma licencia.

Usa [Oboe](https://github.com/google/oboe) y [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache 2.0) y la tipografía [Saira](https://github.com/Omnibus-Type/Saira) ([OFL](docs/LICENCIA-Saira.txt)).

AuroraLab es un proyecto independiente. Todo su código, sonidos y gráficos son propios.
