# NotificaHub

App Android **só com o sistema de notificação** extraído do
[Financas_app](https://github.com/wagnerlrodrigues/Financas_app): ele escuta as
notificações de bancos/carteiras, interpreta valor/estabelecimento/categoria e
guarda tudo numa caixa de revisão (pendentes → revisadas) e **envia cada
captura ao SD.Value** como sugestão pendente, pelo Supabase
(`sd_value_pending_inbox`, o mesmo canal do SD.Value Capture). Sem telas de
finanças, sem Firebase, sem login.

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
"marcar como pago"), Firebase/Auth/Firestore, Gemini e backup.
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
6. No cartão **Comunicação com o SD.Value**, cole a mesma URL e anon key da
   aba Cloud do SD.Value e toque em **Salvar e testar**. A tabela
   `sd_value_pending_inbox` precisa existir (SQL na aba Cloud do SD.Value).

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
  → Supabase sd_value_pending_inbox (status=pending)
  → SD.Value web importa para a caixa "Para Confirmar" 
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
├── sync/                            # SupabaseConfig + SdValueSyncClient (SD.Value)
├── service/BankingNotificationListenerService.kt
└── ui/                              # tema + ViewModel
```

Pacote: `com.wagner.notificahub` · minSdk 24 · targetSdk 34 · Kotlin + Compose + Room.


## Comunicação com o SD.Value

- Envio automático (ligado por padrão) a cada captura nova; dá para desligar
  no cartão de configuração e enviar manualmente por item ou em lote
  (**Enviar pendentes**). Ao abrir o app, ele tenta reenviar o que ficou.
- Cada item mostra se já está no SD.Value ou o erro do último envio.
- A captura de **Simular** é só local, para não poluir o Para Confirmar.
- Payload igual ao do SD.Value Capture: `device_id`, `source_app`, `title`,
  `body`, `raw_text` (com categoria/método/final do cartão), `amount`
  (nulo quando o valor não foi interpretado), `kind` income/expense,
  `description`, `occurred_at`, `status='pending'`. Nada entra direto nas
  contas: o SD.Value importa para **Para Confirmar** e você confirma lá.
- URL e anon key ficam só no aparelho (SharedPreferences), nada no código.


## Parser v1.2 — identificação completa

O `BankNotificationParser` foi reescrito para não gerar captura genérica:

- **Banco**: mapa de pacotes ampliado (~60 apps, incl. RecargaPay, 99Pay,
  Banrisul, Agibank, Safra, Digio, carteiras) + assinatura no texto quando o
  pacote é desconhecido.
- **Valor**: escolhe o valor da transação e ignora saldo/limite que vem
  junto; aceita R$/BRL, milhar, valor sem centavos e parcelado.
- **Tipo de transação**: Pix enviado/recebido/agendado, compra crédito/débito,
  boleto pago/recebido, fatura fechada/paga, TED/DOC, saque, depósito,
  salário, estorno, cashback, rendimento, aplicação/resgate, empréstimo,
  parcela, tarifa, recarga, assinatura, cobrança/débito automático etc.
- **Tipo de conta**: corrente, poupança, salário, carteira digital, cartão
  de crédito/débito; final do cartão e parcelas (3x de R$ ...) quando houver.
- **Contraparte**: estabelecimento, remetente/destinatário, favorecido,
  beneficiário; categoria inferida; confiança 0–1 da identificação.
- Promoção sem movimentação continua ignorada; transacional sem valor é
  capturada para revisão. 18 testes unitários cobrem os cenários.
- No envio ao SD.Value, tipo/conta/categoria/método/parcelas/banco vão no
  texto bruto e o SD.Value usa isso para preencher categoria, método de
  pagamento e descrição no Para Confirmar.
