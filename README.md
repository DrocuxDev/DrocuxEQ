# DrocuxEQ

Ecualizador DSP avanzado de **31 bandas (`±12.0 dB`)** para Android (API 28+), inspirado en FxSound y construido con **Kotlin**, **Jetpack Compose (Material 3)** y `android.media.audiofx.DynamicsProcessing`.

---

## Descarga directa (APK)

Descarga la última versión lista para instalar desde **[GitHub Releases](https://github.com/DrocuxDev/DrocuxEQ/releases/latest)** (`DrocuxEQ-debug.apk`).

---

## Características principales

- **Ecualizador gráfico de 31 bandas (20 Hz – 20 kHz):**
  - Frecuencias estándar ISO de 1/3 de octava con rango profesional **`-12.0 dB` a `+12.0 dB`**.
  - Dibujo continuo deslizando el dedo sobre el `Canvas`, modo **Zoom** con desplazamiento horizontal y etiquetas de ganancia sobre cada banda.
  - Editor numérico de precisión (**`Valor ajustado`**) con botones `-` / `+`, entrada directa y atajos rápidos.
- **5 efectos DSP dedicados (escala `0.0` – `10.0`):**
  1. **Refuerzo de graves:** Low-Shelf progresivo en `PreEq` (`20–120 Hz`) con limpieza anti-barro.
  2. **Refuerzo dinámico:** Compresor multibanda (`MBC` de 4 bandas) + limitador *brickwall* final sin clipping.
  3. **Claridad:** Excitador de presencia y aire (`2–20 kHz`) combinado con control dinámico.
  4. **Ambiente:** `EnvironmentalReverb` / `PresetReverb` calibrado junto a *Spatial Bloom* en `DynamicsProcessing`.
  5. **Sonido envolvente:** `Virtualizer` con modo forzado **Binaural** (audífonos) / **Transaural** (altavoz) + descorrelación estéreo L/R en medios y agudos manteniendo los graves centrados.
- **Detección robusta de audio:**
  - **Modo Global (`sessionId = 0`)** para procesar todo el audio del sistema y **Modo por Sesión** vía `BroadcastReceiver` (`OPEN/CLOSE_AUDIO_EFFECT_CONTROL_SESSION`).
  - `ForegroundService` (`specialUse`) con notificación persistente y controles rápidos.
- **Visualizador de espectro FFT en tiempo real (60–120 FPS):**
  - Estilos: `LED con reflejo`, `Barras sólidas`, `Onda espectro` y `Desactivado`.
  - Paletas: `Arcoíris`, `Carmesí`, `Monocromo` y `Océano`.
  - Permiso `RECORD_AUDIO` 100% opcional bajo demanda y pausa automática en segundo plano.
- **Presets y cambio automático por dispositivo:**
  - 6 presets de fábrica (`Plano`, `FxSound General`, `Bass & Punch`, `Vocal / Claridad`, `Cine / Envolvente`, `Gaming / Pasos`) + presets personalizados.
  - Persistencia atómica con **Jetpack DataStore** y detección automática de salida (`AudioDeviceCallback`: Altavoz, Audífonos cableados, Bluetooth y USB DAC).
- **Interfaz oscuro mate minimalista:** Adaptable automáticamente a **Portrait** (pestañas) y **Landscape** (panel dividido estilo escritorio).

---

## Compilación desde código fuente

Requisitos: **JDK 17** y **Android SDK 35** (`minSdk = 28`, `targetSdk = 35`).

```bash
./gradlew testDebugUnitTest assembleDebug
```

El APK compilado se genera en `app/build/outputs/apk/debug/app-debug.apk`.
