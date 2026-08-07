# LINZ Smart Gallery

Base Android nativa do LINZ Smart Gallery, criada para a Fase 0.1 do projeto.

## Estado atual

- Kotlin e Jetpack Compose
- Material 3
- tema claro/escuro seguindo o sistema
- Android 10 (API 29) como versão mínima
- tela inicial de validação “Technical Preview”
- nenhuma permissão ou operação de mídia

## Build local

Requisitos: JDK 17 e Android SDK Platform 37.0 com Build Tools 36.0.0.

```powershell
.\gradlew.bat assembleDebug
```

O APK é gerado em `app/build/outputs/apk/debug/app-debug.apk`.

