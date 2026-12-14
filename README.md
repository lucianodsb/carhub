# CarHub

Projeto para aproveitar de verdade a central multimídia Android do carro (tela do passageiro, 9", com película de privacidade): vídeo (YouTube, Netflix e outros) e mapa (Waze ou Google Maps) lado a lado, com a liberdade de qualquer app Android.

## Módulos

| Pasta | O que é | Status |
|---|---|---|
| `diagnostico/` | App de teste: descobre o que a central realmente suporta e salva um log | pronto |
| `celular/` | CarHub para o celular: mapa + YouTube/Netflix/Spotify em tela dividida, espelhado na central pelo ZLink | novo |
| `app/` | O launcher do CarHub (perfis de vídeo + mapa em tela dividida) | fase 0: launcher + testes |

## Downloads

O GitHub Actions compila todos os módulos a cada push na `main` e publica os APKs em **Releases**:

- Launcher: `https://github.com/lucianodsb/carhub/releases/latest/download/carhub-app.apk`
- Diagnóstico: `https://github.com/lucianodsb/carhub/releases/latest/download/carhub-diagnostico.apk`

## Diagnóstico

**Coleta automática:** hardware real (modelo, Android, CPU, RAM, telas), apps instalados, suporte a tela dividida e janelas livres, decodificadores de vídeo, nível Widevine (Netflix), GPS, rede e propriedades do sistema (`getprop`, com dados pessoais ocultados).

**Testes guiados** (o usuário marca Funcionou / Parcial / Não funcionou):

1. YouTube ao lado do app (`FLAG_ACTIVITY_LAUNCH_ADJACENT`)
2. Tela dividida manual pelos recentes (detecção automática de `isInMultiWindowMode`)
3. Já dividida: Waze/Maps/YouTube na outra metade
4. Tela dividida automática via serviço de acessibilidade (`GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN`)
5. YouTube em janela (`setLaunchBounds`)
6. YouTube em janela livre forçada (`setLaunchWindowingMode` por reflexão)
7. Player do YouTube embutido (WebView + iframe)
8. Site m.youtube.com no WebView
9. App do YouTube em 1080p
10. Netflix
11. GPS (tempo até o fix, satélites, velocidade)
12. Abrir sozinho ao ligar (`BOOT_COMPLETED`; o log mostra se a central reinicia ou só "dorme")

**Log:** `diagnostico_central.txt`, salvo sozinho na pasta do app em cada armazenamento, na pasta Download e na raiz do pendrive quando o sistema deixa. Também tem "Salvar no pendrive" (seletor de arquivos), "Compartilhar" e "Copiar".

## Técnico

Java puro, sem AndroidX. minSdk 21; targetSdk 28 de propósito no diagnóstico (app instalado por fora da loja, que precisa enxergar todos os apps e gravar em Download).
Compilação local: `./gradlew assembleDebug` (JDK 17 + Android SDK).
