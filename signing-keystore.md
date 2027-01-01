# Assinatura do APK — chave própria do Lucas

Decisão do Lucas (2026-12-31, ponto 3 das regras em `.ai-crules`): o
A.O.Jarvis é assinado com uma **chave própria dele**, não com a chave legada
do fluxo do Google AI Studio. A chave e as senhas **nunca** entram no
repositório, em chat ou em código — quem gera e guarda é o Lucas.

## Como funciona hoje

- `app/build.gradle.kts` lê a assinatura release de variáveis de ambiente:
  `ANDROID_KEYSTORE_PATH` (arquivo `.jks`), `ANDROID_KEYSTORE_PASSWORD`,
  `ANDROID_KEY_ALIAS` (padrão `dazzlly`) e `ANDROID_KEY_PASSWORD`.
  Os nomes antigos (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`,
  alias `upload`) continuam aceitos como fallback de transição.
- Sem chave/senhas, o build release cai honestamente para a assinatura
  debug (com aviso no log): o build local continua funcionando, mas esse
  APK **não** é uma release publicável.
- No CI (`.github/workflows/release-fdroid.yml`), o keystore vem do
  GitHub Secrets em base64, é decodificado só no runner, validado com
  `keytool` e apagado na limpeza do job. Sem secrets válidos, o pipeline
  usa o fallback debug estável e avisa.

## Passo a passo (Lucas)

### 1. Gerar o keystore próprio (uma vez)

Num computador seu, com JDK instalado:

```bash
keytool -genkeypair -v \
  -keystore aojarvis-release.jks \
  -alias dazzlly \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Lucas Arruda Oliveira, O=Dazzlly, C=BR"
```

O `keytool` vai pedir a senha do keystore e a senha da chave — escolha
senhas fortes e **não** as compartilhe em chat, issue ou commit. Se usar a
mesma senha nos dois campos, simplifica; se forem diferentes, guarde as
duas.

### 2. Backup offline em 2 lugares (obrigatório)

Guarde o arquivo `aojarvis-release.jks` **e** as senhas em pelo menos
**dois lugares offline independentes** (ex.: pendrive guardado + HD
externo, ou cofre de senhas com o arquivo anexado). Sem essa chave, não
existe atualização por cima para quem já instalou: seria outra quebra,
com instalação lado a lado e migração de dados de novo.

### 3. Cadastrar no GitHub Secrets

Em **Settings → Secrets and variables → Actions → New repository secret**,
crie exatamente estes quatro:

| Secret | Valor |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | conteúdo do `.jks` em base64 (uma linha) |
| `ANDROID_KEYSTORE_PASSWORD` | senha do keystore |
| `ANDROID_KEY_ALIAS` | `dazzlly` |
| `ANDROID_KEY_PASSWORD` | senha da chave |

Para gerar o base64:

```bash
# Linux/macOS
base64 -w0 aojarvis-release.jks
# Windows (PowerShell)
[Convert]::ToBase64String([IO.File]::ReadAllBytes("aojarvis-release.jks"))
```

### 4. Quebra única (applicationId + chave)

A troca do `applicationId` para `com.dazzlly.aojarvis` (ponto 2) e a troca
da chave de assinatura são **uma quebra só**: para o Android é um app
novo. Instale ao lado do antigo, use **Configurações → Importar dados da
versão antiga**, confira histórico/configurações e só depois desinstale o
antigo. Cadastre o novo pacote + SHA-1/SHA-256 da chave nova no
Firebase/F-Droid ao publicar.

## Secrets do GitHub ≠ backup

O GitHub Secrets serve para o CI assinar sem a chave tocar o repositório.
Ele **não é backup recuperável**: secret cadastrado não pode ser lido de
volta pela interface (só substituído/apagado). Se você perder o arquivo
`.jks` e as senhas, o Secrets não devolve a chave. A fonte da verdade é o
seu backup offline (passo 2).

## Regras

- Nunca commitar `.jks`/`.keystore`, senha ou base64 da chave
  (o `.gitignore` já bloqueia `*.jks`/`*.keystore`).
- Nunca gerar chave com senha inventada por IA ou terceiro.
- Perdeu a senha? Não há recuperação — por isso o backup do passo 2.

## Pendência conhecida (2026-12-31)

A integração do GitHub usada pela IA não tem permissão de workflows
(403 ao publicar `.github/workflows/release-fdroid.yml`). A versão
atualizada do workflow, já lendo os secrets `ANDROID_*`, está pronta em
`docs/ci/release-fdroid.yml`: copie o conteúdo dela para
`.github/workflows/release-fdroid.yml` (ou libere a permissão de
workflows da integração) para o CI passar a usar os nomes novos. Até lá,
o workflow atual continua funcionando com os secrets antigos.
