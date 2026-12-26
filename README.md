# YT_DOWNLOADER 4 para Android (Xiaomi 12)

Descarga video o audio de YouTube, TikTok, Instagram, Facebook, X y los demás sitios de yt-dlp.
Usa yt-dlp con Python 3.12, ffmpeg y QuickJS (el motor JavaScript que YouTube exige desde nov-2025).

- Lee el link antes de bajar: título, miniatura y las calidades que existen, con su peso.
- Cola de 1 a 3 descargas a la vez, con pausa, reanudar y reintento.
- Fragmentos, listas, subtítulos en español, idioma del audio, cookies.txt.
- Archivos: buscar, elegir varios, reproducir (ventana flotante y pantalla completa), compartir y borrar.
- Privados: los archivos bloqueados se cifran (AES-256) y se abren con contraseña o huella (`Boveda.kt`).
- Los archivos quedan en `Download/YT_DOWNLOADER`.
- El motor yt-dlp se actualiza solo cada semana; el APK trae el del día en que se compila.

`build.yml` compila y firma el APK en cada push a `yt-downloader-android` y lo publica en **Releases**.
`pruebas.yml` maneja la app en un emulador con descargas reales (`pruebas/probar.py`) en cada push a `yt-v4-dev`.

La firma (`firma/`) es fija para que cada versión se instale encima de la anterior sin desinstalar.
