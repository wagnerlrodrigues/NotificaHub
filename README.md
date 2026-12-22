# NotificaHub

App Android **só com o sistema de notificação** extraído do
[Financas_app](https://github.com/wagnerlrodrigues/Financas_app): ele escuta as
notificações de bancos/carteiras, interpreta valor/estabelecimento/categoria e
guarda tudo numa caixa de revisão (pendentes → revisadas). Sem telas de
finanças, sem Firebase, sem login, sem nuvem — tudo local no aparelho.

## O que foi extraído (e de onde)

| Neste projeto | Origem no Financas_app |
|---|---|
| `service/BankingNotificationListenerService.kt` | idem — listener, debounce de duplicadas, alerta "compra detectada", reconexão, simulação |
| `notification/BankNotificationParser.kt` | idem — mapa de ~35 bancos/carteiras, valor, estabelecimento, categoria, método, final do cartão, entrada × saída |
| `data/CapturedNotification.kt` + `CapturedNotificationDao.kt` | `data/model` + `data/db` — entidade e DAO Room, sem mudanças de campos |
| `data/AppDatabase.kt` | versão mínima: só a tabela `captured_notifications` (o original tinha 8 entidades) |
| `data/NotificationRepository.kt` | só os métodos de notificação do `FinanceRepository` |
| `MainActivity.kt` (Hub) | substitui o `BankNotificationHubSheet` (1.580 linhas acopladas ao app de finanças) por uma tela própria: status da permissão, pendentes/revisadas, marcar revisada, excluir, limpar, simular |

**Ficou de fora de propósito:** transações/contas/cartões/metas, lembretes de
vencimento (`PaymentAlarmScheduler`, `NotificationHelper`, receiver de
"marcar como pago"), Firebase/Auth/Firestore, Gemini, backup e sincronização.
Se um dia quiser os lembretes de conta, eles dependem das entidades de
finanças — é outro recorte.

## Abrir e buildar no Android Studio

1. **File → Open** e escolha esta pasta (ou clone o repositório e abra).
2. Aguarde o Gradle Sync baixar as dependências (Compose, Room, coroutines).
3. Conecte o celular (depuração USB) ou use um emulador e clique em **Run ▶**.
   - Emulador não recebe notificação de banco de verdade; para testar o fluxo
     use o botão **Simular captura** ou um aparelho físico.
4. No app, toque em **Conceder acesso** e ative o **NotificaHub** em
   *Acesso a notificações*. Sem isso o Android não entrega as notificações.
5. Aceite a permissão de notificações (para o alerta "compra detectada").

Build por linha de comando (com JDK 17 e Android SDK). Obs.: o
`gradle-wrapper.jar` não vai pelo envio automático ao GitHub; ele está no
zip do projeto. Se o `./gradlew` reclamar ao clonar, rode `gradle wrapper`
uma vez ou abra no Android Studio, que ele regenera o wrapper.

```bash
./gradlew assembleDebug
# APK em app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest   # testes do parser
```

## Como funciona

```
Notificação do banco
  → BankingNotificationListenerService (filtra app financeiro, ignora o próprio app,
    extrai título/texto/bigText/linhas, debounce de 15s)
  → BankNotificationParser (banco, valor, estabelecimento, categoria, método, final)
  → Room (captured_notifications, isProcessed = 0)
  → alerta "💳 Compra detectada" + Hub (pendentes → revisadas)
```

Notificação de banco sem valor interpretável (ex.: "Compra detectada no
Banco / Carteira") também é guardada, com valor 0 / "valor a confirmar",
para revisão manual — mesmo comportamento do Financas_app.

## Estrutura

```
app/src/main/java/com/wagner/notificahub/
├── MainActivity.kt                  # Hub (Compose)
├── NotificaHubApplication.kt
├── data/                            # entidade, DAO, banco, repositório
├── notification/BankNotificationParser.kt
├── service/BankingNotificationListenerService.kt
└── ui/                              # tema + ViewModel
```

Pacote: `com.wagner.notificahub` · minSdk 24 · targetSdk 34 · Kotlin + Compose + Room.
