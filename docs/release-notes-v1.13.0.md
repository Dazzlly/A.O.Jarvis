# A.O.Jarvis v1.13.0 (Build 34) — Notas de Release

## Identidade do Lucas: novo applicationId

O app agora usa **`com.dazzlly.aojarvis`**, substituindo o applicationId
legado do Google AI Studio (`com.aistudio.openjarvis.vkmqrx`). Decisão do
Lucas em 2026-12-31: o app com o nome/nickname dele.

### ⚠️ Aviso de migração (importante)

Para o Android, `com.dazzlly.aojarvis` é um **app novo**: ele instala ao
lado da versão antiga e **não** recebe atualização por cima dela.

Para trazer seus dados:

1. Na versão antiga, abra **Configurações → Importar dados da versão
   antiga → Exportar backup deste app** e salve o arquivo JSON.
   (Se a versão antiga ainda não tem essa tela, atualize-a primeiro ou
   use a leitura direta com root no passo 2.)
2. Na versão nova, abra **Configurações → Importar dados da versão
   antiga** e escolha **Importar backup (arquivo)** — ou, com root
   liberado, **Tentar ler direto do app antigo (root)**.
3. Feche e reabra o app. Confira histórico, memórias e configurações.
4. Só depois desinstale a versão antiga.

O que migra: conversas e mensagens, memórias, comandos de voz, traces,
configurações e preferências. O que **não** migra: tokens e segredos
cifrados com a chave do Keystore do app antigo (a chave não sai do
Keystore) — recadastre chaves/tokens nas configurações.

Firebase/F-Droid: cadastrar `com.dazzlly.aojarvis` com SHA-1/SHA-256 ao
publicar; o `google-services.json` precisa conter o novo pacote.

## Também nesta versão

- Exportar backup deste app em JSON (mesma tela), para guardar ou trocar
  de aparelho.
- Namespace Kotlin segue `com.example` por menor risco; a identidade do
  app é o applicationId.
