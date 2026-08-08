# LINZ Smart Gallery

Protótipo Android nativo do LINZ Smart Gallery.

## Estado atual

- Kotlin, Jetpack Compose e Material 3
- tema claro/escuro seguindo o sistema
- Android 10 (API 29) como versão mínima
- permissões de mídia compatíveis com Android 10–17
- acesso parcial a fotos e vídeos no Android 14+
- consulta somente leitura de imagens e vídeos no MediaStore
- estatísticas de contagem, tamanho e tempo de consulta
- nenhuma operação de escrita, thumbnail, grid ou banco local

## Build local

Requisitos: JDK 17+ e Android SDK Platform 37.0 com Build Tools 36.0.0.

```powershell
.\gradlew.bat clean assembleDebug testDebugUnitTest lintDebug
```

O APK é gerado em `app/build/outputs/apk/debug/app-debug.apk`.

