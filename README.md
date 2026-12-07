# YT_DOWNLOADER para Android (Xiaomi 12)

Versión Android de YT_DOWNLOADER v3.1. Usa yt-dlp con Python 3.12, ffmpeg y QuickJS
(motor JavaScript que YouTube exige desde nov-2025; sin él aparece el error 403).

- Compila solo con GitHub Actions en cada push: el APK queda en **Releases**.
- Comparte un video desde la app de YouTube → **YT_DOWNLOADER** y se llena el link.
- Los archivos se guardan en `Download/YT_DOWNLOADER`.
- Si YouTube vuelve a dar 403: botón **ACTUALIZAR MOTOR** (canal nightly si estable no basta).

La firma (`firma/`) es fija para que cada build se instale encima de la anterior sin desinstalar.
