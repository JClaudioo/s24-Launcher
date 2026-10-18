# Launcher S24+

Launcher pessoal para o Galaxy S24+ (One UI 9): relógio e clima no topo, player de música transparente, baterias do celular/relógio/fones (só aparecem quando conectados), dock monocromático com detalhes em vermelho e gaveta de apps por categoria.

## Novidades: Modo Casa, papel de parede e aba Todos

- **Widget Casa** ao lado das baterias: ar, luz e música do Echo Show do quarto. Toque abre o **cartão Casa** (ar: liga/desliga, temperatura, modo, dormir, turbo; música: controles, "Tocar em" Echo Show ou Este celular, volume; cenas Dormir e Desligar tudo)
- Precisa do launcher do Echo **3.1.1 ou mais novo** e do celular no **Wi-Fi de casa**. O Echo é achado sozinho na rede; se não achar, digite o IP em **Gaveta › Mais opções › Endereço do Echo**
- Passar a música: do celular para o Echo, o Echo procura a mesma música; do Echo para o celular, abre a música no YouTube Music
- **Papel de parede novo**: monte ao entardecer, sol vermelho, cerejeiras vermelhas e torii (aplique pela Gaveta › Mais opções › Aplicar papel de parede)
- **Gaveta**: nova primeira aba **Todos**, com todos os apps em ordem alfabética e a contagem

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
