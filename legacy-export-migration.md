# Migração do pacote antigo — última versão com exportar backup

Decisão do Lucas (2027-01-01), opção 2: publicar uma última versão do
pacote antigo (`com.aistudio.openjarvis.vkmqrx`) com a função de exportar
backup, porque o app antigo instalado no aparelho não tem exportador e,
sem root, o Android não deixa o app novo (`com.dazzlly.aojarvis`) ler a
pasta privada dele.

## Como é gerada

O mesmo código atual compila nos dois pacotes. Com a propriedade
`legacyExport`, só mudam `applicationId`, `versionCode` (10000 + o atual,
para ser maior que qualquer versão já publicada do pacote antigo — último
conhecido: build 32) e a flag `BuildConfig.LEGACY_EXPORT_MODE`, que põe o
card **"Exportar backup para o app novo"** em destaque em
Configurações/Motores. Sem a propriedade, nada muda: CI e F-Droid seguem
gerando `com.dazzlly.aojarvis` com as mesmas tasks (`assembleDebug` etc.).
Propriedade em vez de flavor justamente para não renomear as tasks do CI.

```bash
scripts/build-legacy-export.sh           # debug, teste local
scripts/build-legacy-export.sh release   # release, assinatura via env
# equivalente manual:
./gradlew :app:assembleRelease -PlegacyExport=true
```

O backup exportado é o JSON que o importador do app novo já lê
(`LegacyDataMigration.buildBackupJson` / `importBackupFromUri`): tabelas
do Room (conversas, mensagens, memórias, comandos de voz, traces, logs),
configurações do DataStore e SharedPreferences. Tokens/segredos cifrados
com a chave do Keystore do app antigo **não migram** — recadastrar no app
novo.

## Assinatura — o ponto que decide se funciona

Para instalar **por cima** do app antigo já instalado (mantendo os dados),
o APK precisa de:

1. mesmo `applicationId` (`com.aistudio.openjarvis.vkmqrx`) — ok, é o que
   a propriedade faz;
2. `versionCode` maior — ok (10000 + atual);
3. **mesma chave de assinatura** do app antigo instalado.

Sem a chave antiga, o Android recusa a atualização por cima. E desinstalar
o antigo para instalar com outra chave **apaga os dados** que queremos
exportar — não serve. Alternativas se a chave antiga não existir mais:

- **F-Droid do pacote antigo**: se o app antigo foi instalado pelo
  F-Droid (repo próprio ou oficial), quem assina é o F-Droid/repo. Nesse
  caso a última versão precisa entrar pelo mesmo canal: submeter o build
  `legacyExport` ao repo que publicava o pacote antigo, com a mesma
  assinatura de lá.
- **Chave do Google AI Studio / upload key**: se o APK antigo saiu do
  fluxo do Google AI Studio ou de uma chave de upload guardada, assinar o
  build `legacyExport` com ela (env `ANDROID_KEYSTORE_PATH` etc., como no
  CI — ver `docs/signing-keystore.md`).
- Se nenhuma das duas existir: restam a leitura direta com root (já na
  ferramenta do app novo) ou começar limpo recadastrando o essencial.

A chave nova do Lucas (`dazzlly`, secrets do GitHub) assina o app **novo**;
ela não instala por cima do antigo.

## Distribuição

- **GitHub Release separada** (ex.: `v1.15.3b-legacy-export`, prerelease)
  com o APK do pacote antigo anexado — serve se a assinatura bater com a
  do app instalado.
- **F-Droid do pacote antigo**, se era por lá que ele atualizava: mesma
  receita de build com `-PlegacyExport=true` no repo/metadados antigos,
  `SuggestedVersionCode` apontando para o versionCode legado.
- Não publicar o APK legado como se fosse o app novo: nome do arquivo e
  notas devem dizer "pacote antigo — só para exportar backup".

## Passo a passo no aparelho (Lucas)

1. **Não desinstale o app antigo** antes de exportar.
2. Instale a atualização do pacote antigo (pelo canal que assina igual:
   F-Droid antigo ou APK da release separada). Se o Android recusar por
   assinatura diferente, pare — é o sinal de que a chave não bate; não
   desinstale.
3. Abra o app antigo → Configurações/Motores → card **"Exportar backup
   para o app novo"** → **Exportar backup para o app novo** → salve o
   `aojarvis-backup-antigo.json` onde achar fácil (Downloads/Drive).
4. Abra o app novo (`com.dazzlly.aojarvis`) → **Importar dados da versão
   antiga** → **Importar backup (arquivo)** → escolha o JSON.
5. Confira o relatório da importação e abra conversas/memórias para
   validar. Recadastre chaves/tokens (não migram).
6. Só depois de conferir, desinstale o app antigo.

## Estado

- [x] Código pronto: `-PlegacyExport=true`, card em destaque, script.
- [ ] Confirmar como o app antigo foi instalado/assinado no aparelho
      (F-Droid? APK do Google AI Studio? chave guardada?) — depende do
      Lucas.
- [ ] Gerar e publicar o APK legado pelo canal certo.
- [ ] Exportar no antigo, importar no novo, conferir, desinstalar o
      antigo.
