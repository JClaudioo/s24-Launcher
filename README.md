# Launcher S24+

Launcher pessoal para o Galaxy S24+ (One UI 9): relógio e clima no topo, player de música transparente, baterias do celular/relógio/fones (só aparecem quando conectados), dock monocromático com detalhes em vermelho e gaveta de apps por categoria.

## Novidades: apps na página ao lado

- A gaveta virou uma **página**: na tela inicial, deslize da direita para a esquerda (ou para cima) e aparecem todos os apps, com as categorias e a pesquisa, ocupando a tela toda
- Deslize para a direita, toque nos pontinhos ou aperte voltar para retornar
- Ao apagar a tela, abrir um app ou apertar o botão de início, o launcher volta sempre para a tela inicial
- Gaveta › Mais opções › **Último erro**: se o launcher fechar com erro, o motivo fica guardado ali para copiar

## Novidades: controle da TV

- No painel Casa, o bloco **TV** mostra se a TV LG está ligada e em qual entrada; o botão liga/desliga. Tocar no bloco abre o **controle remoto**
- Funciona direto do celular pelo Wi-Fi de casa (não passa pelo Echo), mesmo com o Echo desligado
- **TV LG** (192.168.31.77): setas/OK, voltar, início, menu, volume e mudo, entradas (HDMI 1 Switch, HDMI 2 PS5, HDMI 3 TV box) e teclado. O painel mostra desligada na hora e acompanha o estado de energia da TV. Na primeira vez a TV pede para **aceitar** o celular. Ligar a TV desligada usa o "Ligar via Wi-Fi" da TV
- **TV box** (Mi Box, 192.168.31.94): setas/OK, voltar, início, volume, mídia (−10 s, tocar/pausar, +10 s), abrir YouTube, Netflix, Disney+, Globoplay e Stremio e Todos os apps (precisa do launcher da TV box 1.2 ou mais novo), e teclado. Na primeira vez toque em **Parear** e digite o código que aparece na TV
- **Desligar em…** 30 min, 1 h ou 2 h: o celular desliga a TV LG na hora marcada
- Os IPs estão no código (`LgTv.kt` e `AndroidTvRemote.kt`); vale reservar esses IPs no roteador

## Novidades: Modo Casa, papel de parede e aba Todos

- **Widget Casa** ao lado das baterias: ar, luz e música do Echo Show do quarto. Toque abre o **cartão Casa** (ar: liga/desliga, temperatura, modo, dormir, turbo; música do Echo: controles e volume; cenas Dormir e Desligar tudo)
- Precisa do launcher do Echo **3.1.1 ou mais novo** e do celular no **Wi-Fi de casa**. O Echo é achado sozinho na rede; se não achar, digite o IP em **Gaveta › Mais opções › Endereço do Echo**
- A música do celular continua no player da tela inicial; o cartão controla só a do Echo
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
