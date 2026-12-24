# Velocidade da Internet 📶

Medidor leve de velocidade em tempo real para Android, estilo Internet
Speed Meter: download e upload atuais na **notificação fixa** (com a
velocidade desenhada no ícone da barra de status) e na tela principal,
com gráfico dos últimos 60 segundos.

Sem conta, sem coleta — e **sem permissão de internet**: o app só lê os
contadores de tráfego do sistema (`TrafficStats`), não acessa a rede.

## O que mostra

- **↓ Download / ↑ Upload** em tempo real (B/s, KB/s, MB/s e Mbps),
  atualizados a cada segundo, com suavização leve.
- **Notificação fixa** com as duas velocidades e o uso do dia; botão
  "Parar" direto na notificação. O ícone na barra de status mostra a
  velocidade de download (ex.: `1.2M`, `350K`).
- **Gráfico** dos últimos 60 segundos (download verde, upload azul) e
  pico da sessão.
- **Uso de hoje e do mês** (↓/↑), acumulado localmente no aparelho a
  partir das diferenças dos contadores — sem permissão pesada de
  estatísticas de uso.

## Permissões (mínimas, explicadas)

| Permissão | Para quê |
|---|---|
| `POST_NOTIFICATIONS` | Mostrar a velocidade na notificação (Android 13+ pede ao abrir) |
| `FOREGROUND_SERVICE` | Manter o monitoramento rodando com notificação fixa |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Declarar o tipo do serviço, exigência do Android 14 |

Nada de `INTERNET`, localização, contatos ou acesso a arquivos.

## Limites honestos

- Mede **Wi-Fi + dados móveis juntos** (contador total do aparelho);
  não separa por rede nem por app.
- O uso do dia/mês conta enquanto o monitoramento está ativo; ao
  religar, soma o tráfego desde a última leitura do mesmo dia/mês.
- Depois de **reiniciar o celular**, abra o app uma vez para retomar o
  monitoramento (sem inicialização automática, para manter as
  permissões mínimas).
- A velocidade é a média do último segundo — rajadas muito curtas
  aparecem suavizadas.

## Como compilar

Sem Gradle: `javac + d8 + aapt2 + zipalign + apksigner`.

```bash
# Requer JDK 17 e Android SDK (platform android-34 + build-tools 34)
export JAVA_HOME=/caminho/do/jdk17
export ANDROID_HOME=/caminho/do/android-sdk
./build.sh
# gera ./velocidade-internet-v1.apk
```

Alternativa: coloque `tools/jdk` e `tools/sdk` dentro do projeto que o
`build.sh` usa automaticamente.

- Pacote: `com.diego.velocidadeinternet`
- minSdk 26 (Android 8) · targetSdk 34 (Android 14)

## Licença

MIT — veja [LICENSE](LICENSE).
