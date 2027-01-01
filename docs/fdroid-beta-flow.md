# Fluxo beta F-Droid — A.O.Jarvis (DECIDIDO 6)

## Convenção
- **Beta (teste do Lucas):** `versionName` com a letra **b** no final —
  ex.: `1.15.0b`, tag `v1.15.0b`. Sai para ele baixar e testar.
- **Estável:** mesma linha sem o b — ex.: `1.15.0`, tag `v1.15.0`, só
  depois que ele confirmar o teste da beta.
- `versionCode` sempre crescente (beta 36 → estável 37, por exemplo),
  mesma chave de assinatura: beta instala por cima da estável e a
  estável seguinte instala por cima da beta, sem perder dados.

## Como o F-Droid trata beta
- O F-Droid não tem canal beta separado por padrão: a versão sugerida
  (`CurrentVersion`/`SuggestedVersionCode` nos metadados) é a que o app
  oferece como atualização. Para a beta não virar atualização automática
  de todo mundo, a prática é: publicar a beta como release normal, mas
  manter a **versão sugerida** apontando para a última estável até o
  Lucas confirmar; quem quiser a beta instala manualmente pela lista de
  versões do app no F-Droid. Confirmado o teste, publica a estável sem
  "b" e a versão sugerida avança.
- Alternativa: repositório F-Droid próprio com canal de teste — só se um
  dia houver mais testadores; hoje, um testador (Lucas) não justifica.
- Metadados fastlane: changelog da beta em
  `fastlane/metadata/android/{pt-BR,en-US}/changelogs/<versionCode>.txt`
  começando com "BETA (teste)" e o que testar.

## Passo a passo de cada ciclo
1. Fechar a missão → bump para `X.Y.Zb` (versionCode+1), changelog
   fastlane marcado BETA, notas de release, tag `vX.Y.Zb`.
2. CI assina com a chave do Lucas (Secrets) e publica a release; F-Droid
   pega a tag (build reproduzível ou APK da release, conforme o repo).
3. Lucas baixa a beta, testa pelo checklist
   (`docs/manual-test-checklist.md`) e reporta bug pelo botão no app
   (issue direta no GitHub com print + tela).
4. Confirmado: bump para `X.Y.Z` sem b (versionCode+1), changelog
   estável, tag `vX.Y.Z`, versão sugerida do F-Droid avança.

## Depende de configuração externa (Lucas)
- Repositório/metadados F-Droid apontando para as tags `v*` deste repo e
  `SuggestedVersionCode` controlado manualmente a cada ciclo (ou
  AutoUpdateMode sem avançar a sugerida na beta).
- Workflow em `.github/workflows/` (hoje pronto em `docs/ci/`, 403 da
  integração) e Secrets de assinatura cadastrados.
