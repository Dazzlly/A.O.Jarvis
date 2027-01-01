# A.O.Jarvis v1.15.0b (Build 36) — BETA de teste

Versão beta (letra **b**) para o Lucas baixar e testar pelo F-Droid/GitHub.
Confirmado o teste, a estável sai como v1.15.0 sem o b.

## O que testar
- Botão **Reportar bug** em Configurações: revisão exata antes de enviar,
  issue direta no GitHub com print, texto e caminho da tela (com token) ou
  página pré-preenchida (sem token).
- Checklist completo: `docs/manual-test-checklist.md`.

## Mudanças
- Testes instrumentados liberados e criados em `androidTest` (permissões,
  Central de Permissões, catálogo offline) + job de emulador no CI
  (`docs/ci/android-ci.yml`, aguardando cópia para `.github/workflows/`).
- Fluxo beta F-Droid documentado em `docs/fdroid-beta-flow.md`.
- Regra DECIDIDO 6 registrada no `.ai-crules`.

Sem build local fingido: portão é o CI do GitHub (DECIDIDO 5).
