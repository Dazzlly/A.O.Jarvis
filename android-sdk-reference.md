# Referência Android SDK — base para programar o A.O.Jarvis

Resumo útil (não é cópia da documentação) do que importa para este projeto:
`minSdk 24`, `compileSdk/targetSdk 36`, Kotlin + Compose, AGP 9.1.1, Gradle 9.3.1.
Atualizado em 2027-01-01 a pedido do Lucas. Fontes oficiais ao final de cada seção.

## 1. Permissões — três famílias

- **Runtime (perigosas)**: diálogo do sistema; pedir no contexto de uso, explicar
  antes, tratar negação e "não perguntar de novo". Ex.: `CAMERA`, `RECORD_AUDIO`,
  `ACCESS_FINE_LOCATION`, `READ_SMS`, `POST_NOTIFICATIONS` (API 33+),
  `READ_MEDIA_IMAGES/VIDEO` (API 33+, com acesso parcial de fotos no Android 14+),
  Bluetooth `BLUETOOTH_CONNECT/SCAN` (API 31+), `BODY_SENSORS`/saúde.
- **Acesso especial (appop)**: sem diálogo; usuário liga em Configurações.
  Declarar no Manifest (senão a tela nem lista o app) e abrir a tela certa via
  `Settings.ACTION_*`, sempre conferindo o estado real ao voltar:
  `SYSTEM_ALERT_WINDOW` (`Settings.canDrawOverlays`), `MANAGE_EXTERNAL_STORAGE`
  (API 30+, `Environment.isExternalStorageManager`), `SCHEDULE_EXACT_ALARM`
  (API 31+, negado por padrão no Android 14+ para instalações novas;
  `AlarmManager.canScheduleExactAlarms`), `REQUEST_INSTALL_PACKAGES` (API 26+),
  `PACKAGE_USAGE_STATS` (via `AppOpsManager`), `WRITE_SETTINGS`
  (`Settings.System.canWrite`), acesso a notificações (NotificationListener),
  Não Perturbar (`NotificationManager.isNotificationPolicyAccessGranted`),
  ignorar otimização de bateria, `USE_FULL_SCREEN_INTENT` (API 34+: só chamada/
  alarme por padrão).
- **Assinatura/privilegiadas**: app comum não recebe (ex.: `WRITE_SECURE_SETTINGS`,
  superuser). Declarar/documentar sem travar instalação; função correspondente
  só ativa com root/ADB concedido.
- Fontes: https://developer.android.com/reference/kotlin/android/Manifest.permission ·
  https://developer.android.com/training/permissions/requesting ·
  https://developer.android.com/training/permissions/usage-notes

## 2. Foreground services (target 36)

- Android 14+ (API 34): todo FGS declara `android:foregroundServiceType` no
  Manifest **e** a permissão `FOREGROUND_SERVICE_<TIPO>` correspondente, além de
  `FOREGROUND_SERVICE`; faltar um dos dois = exceção em runtime. Tipos:
  camera, connectedDevice, dataSync, health, location, mediaPlayback,
  mediaProcessing (API 35), mediaProjection, microphone, phoneCall,
  remoteMessaging, shortService, specialUse, systemExempted.
- Pré-requisitos por tipo: ex. `microphone`/`camera` exigem a permissão runtime
  já concedida e FGS iniciado com app visível (restrições desde API 31 para
  iniciar FGS em background; exceções listadas na doc).
- Android 15 (API 35): `dataSync` e `mediaProcessing` têm timeout (6h/24h,
  `onTimeout`); `BOOT_COMPLETED` não pode iniciar vários tipos (camera,
  microphone, location etc.); overlay visível é condição para FGS de background
  com `SYSTEM_ALERT_WINDOW`.
- Android 16 (API 36): jobs iniciados a partir de FGS respeitam quotas de
  runtime; permissões de saúde mais granulares afetam o tipo `health`.
- Wake word/microfone contínuo: tipo `microphone` + indicador do sistema;
  alternativa de menor custo é `VoiceInteractionService`/assistente padrão.
- Fontes: https://DEVELOPER.ANDROID.COM/develop/background-work/services/fgs/changes ·
  https://developer.android.com/develop/background-work/services/fgs/declare ·
  https://developer.android.com/develop/background-work/services/fg-service-types

## 3. NotificationListener e DeviceAdmin

- `NotificationListenerService`: declarado com
  `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` e intent-filter
  `NotificationListenerService`; usuário concede em "Acesso a notificações".
  Ler `StatusBarNotification` é dado sensível: privacidade por padrão, nada sai
  do aparelho sem ação do usuário (regra do `.ai-crules`).
- DeviceAdmin: `DeviceAdminReceiver` + `res/xml/device_admin.xml` com policies
  mínimas (ex.: `force-lock`); ativação via `ACTION_ADD_DEVICE_ADMIN`, revogável
  pelo usuário; desinstalar exige desativar antes. Usar só o necessário.
- Fontes: https://developer.android.com/reference/android/service/notification/NotificationListenerService ·
  https://developer.android.com/work/device-admin

## 4. Armazenamento: SAF, Photo Picker, escopo

- Padrão sem permissão: Storage Access Framework (`ACTION_OPEN_DOCUMENT`,
  `ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT_TREE`) com permissão persistida
  via `takePersistableUriPermission`; Photo Picker para fotos/vídeos.
- `MANAGE_EXTERNAL_STORAGE` só quando o recurso central exige (decisão do Lucas:
  manter todas as permissões; justificativas em
  `docs/play-store-permission-justifications.md`).
- Modelo offline e backups do app: armazenamento interno (`filesDir`) não pede
  permissão nenhuma; exportar/importar via SAF.
- Fontes: https://developer.android.com/training/data-storage ·
  https://developer.android.com/training/data-storage/shared/documents-files ·
  https://developer.android.com/training/data-storage/shared/photopicker

## 5. WorkManager e tarefas em background

- Trabalho adiável/garantido: WorkManager (`OneTimeWorkRequest`,
  `PeriodicWorkRequest` mínimo 15 min, constraints de rede/carga, backoff).
  Download de modelo grande: foreground service `dataSync` com notificação de
  progresso ou `setForeground` do WorkManager; retomada com arquivo `.part`.
- Alarmes exatos: só com `SCHEDULE_EXACT_ALARM` concedido; senão, janela
  inexata/WorkManager. Conferir `canScheduleExactAlarms()` antes de agendar.
- Fontes: https://developer.android.com/develop/background-work/background-tasks/persistent ·
  https://developer.android.com/develop/background-work/services/alarms

## 6. MediaPipe LLM Inference (offline no aparelho)

- Dependência: `com.google.mediapipe:tasks-genai` (projeto usa 0.10.24; conferir
  versão atual ao atualizar). Biblioteca empacotada no APK — nada de `.so`
  baixado (regra do projeto).
- Modelo `.task` (ou `.litertlm`) baixado para `filesDir`, caminho absoluto em
  `LlmInference.LlmInferenceOptions.setModelPath`; `LlmInference.createFromOptions`
  é caro (criar uma vez), conversa em `LlmInferenceSession` com temperatura/topK;
  streaming via listener/`generateResponseAsync`. Backend CPU/GPU conforme aparelho.
- Modelos pré-convertidos: Gemma 3 1B, Gemma 3n, Gemma 2 2B, Phi-2 etc. (Hugging
  Face; alguns gated exigem aceitar licença + token — nunca salvar token).
- Emulador não é suportado para LLM Inference: testar em aparelho físico.
- Google vem recomendando LiteRT-LM como caminho novo; MediaPipe segue mantido.
  Reavaliar ao trocar de modelo (ponto 9 das regras).
- Fontes: https://ai.google.dev/edge/mediapipe/solutions/genai/llm_inference/android ·
  https://github.com/google-ai-edge/mediapipe-samples

## 7. Compose e UI

- Material 3, estado com `StateFlow`/ViewModel, `collectAsStateWithLifecycle`.
- Edge-to-edge é padrão no target 35+: tratar insets (`WindowInsets`) em todas
  as telas. Alvos de toque ≥ 48dp (regra do projeto).
- Permissões em Compose: `rememberLauncherForActivityResult` com
  `RequestMultiplePermissions`; acesso especial via intent + rechecar em `ON_RESUME`.
- Fontes: https://developer.android.com/develop/ui/compose ·
  https://developer.android.com/develop/ui/views/layout/edge-to-edge

## 8. Build, assinatura e CI

- AGP 9.x exige JDK 17+ (projeto usa 21 no CI); Gradle wrapper 9.3.1.
  `compileSdk 36` pede platform android-36 + build-tools 36 no runner.
- Assinatura release via variáveis de ambiente/secrets (ver
  `docs/signing-keystore.md`); sem chave, fallback debug honesto e APK não
  publicável. Keystore PKCS12 é aceito pelo AGP.
- Portão oficial de build/testes: CI do GitHub Actions (decisão ponto 5,
  2027-01-01). Workflow pronto em `docs/ci/android-ci.yml` (copiar para
  `.github/workflows/`); pipeline de release/F-Droid em `docs/ci/release-fdroid.yml`.
- 16 KB page size: bibliotecas nativas (MediaPipe) precisam estar alinhadas para
  aparelhos novos; conferir ao atualizar dependências nativas.
- Fontes: https://developer.android.com/build ·
  https://developer.android.com/tools/releases/gradle-plugin ·
  https://developer.android.com/guide/practices/page-sizes

## Decisões aplicáveis (resumo)

1. Todas as permissões mantidas (ponto 1); conceder pela Central de Permissões,
   conferir estado real antes de cada ferramenta da IA.
2. Offline primeiro no aparelho (MediaPipe); LAN/PC como modo opcional (missão 3/4).
3. Firebase opcional e desligado por padrão; catálogo de modelos dinâmico (ponto 4).
4. CI do GitHub é o portão de build; nunca fingir `BUILD SUCCESSFUL` (ponto 5).
