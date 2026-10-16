# Launcher S24+

Launcher pessoal para o Galaxy S24+ (One UI 9): relógio e clima no topo, player de música transparente, baterias do celular/relógio/fones (só aparecem quando conectados), dock monocromático com detalhes em vermelho e gaveta de apps por categoria.

## Como o APK é gerado

Cada `push` na branch `main` dispara o GitHub Actions (`.github/workflows/build.yml`), que:

1. baixa as fontes (Archivo, Manrope, Chakra Petch) do repositório oficial do Google Fonts;
2. assina o APK com a chave guardada nos *secrets* `KEYSTORE_BASE64` e `KEYSTORE_PASSWORD`;
3. publica o APK em **Actions › (execução) › Artifacts** e em **Releases**.

> Sem os secrets, o APK sai assinado com uma chave de depuração temporária. Funciona, mas cada versão nova vai exigir desinstalar a anterior.

## Instalação (via ADB, sem espera de 24 h)

```bash
sudo apt install adb          # no Zorin, uma vez só
adb devices                   # aceite a depuração no celular
adb install -r Launcher-S24-v1.0.X.apk
```

Depois, no celular: **Configurações › Aplicativos › Escolher apps padrão › App da tela inicial › Launcher S24**.

## Permissões

| Permissão | Para quê |
|---|---|
| Dispositivos próximos (Bluetooth) | bateria do relógio e dos fones |
| Acesso a notificações | mostrar e controlar a música (só a parte de mídia é usada) |
| Internet | previsão do tempo (Open-Meteo, cidade fixa: Ceres-GO) |

## Gestos

- Deslizar para **cima**: abre a gaveta de apps
- Deslizar para **baixo**: abre as notificações
- Na gaveta, deslizar para baixo ou voltar: fecha
- Segurar um app na gaveta: mover de categoria, informações, desinstalar
