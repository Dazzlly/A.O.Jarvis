# Bump de versão — processo (DECIDIDO 7, Lucas, 2027-01-01)

## Por que a regra existe

A regra dos 7 arquivos nasceu porque o Lucas baixava o app para testar e não
sabia se estava testando a versão certa: a versão não atualizava em algum
lugar. O bump sincronizado garante que a versão baixada é rastreável e certa
em todo lugar: APK, changelog, histórico dentro do app, F-Droid (fastlane
pt-BR/en-US), página do GitHub Pages e workflow de release.

## Quando fazer bump

**Não é a cada commit.** O bump vale quando o Lucas fala para subir a versão
nova, depois da soma das modificações que ele pediu. Commit intermediário
não precisa de versão nova. Ao subir, os 7 lugares sincronizam de uma vez —
nunca um arquivo esquecido.

## Como escolher o número

Pela ordem e pelo grau de importância das alterações acumuladas:

| Mudanças acumuladas | Sobe | Exemplo |
| --- | --- | --- |
| Correção de bug, ajuste pequeno | patch | 1.15.0 → 1.15.1 |
| Função nova | minor | 1.15.0 → 1.16.0 |
| Mudança grande / quebra | major | 1.15.0 → 2.0.0 |
| Versão de teste | sufixo `b` | 1.16.0b (beta) |

Fluxo beta → estável (DECIDIDO 6): a versão de teste sai com `b` no final
pelo F-Droid/GitHub Releases para o Lucas baixar e testar; confirmado o
processo, a versão seguinte sai **sem o b**, como estável. O `versionCode`
sempre cresce (+1 a cada bump) e a chave de assinatura não muda, então
beta instala por cima da estável e vice-versa, e o F-Droid enxerga a versão
nova sem quebrar o fluxo de atualização e entrega.

## Como disparar

### Opção 1 — GitHub Actions (autônomo)

Action **Bump de versão** (`workflow_dispatch`): informe versão, tipo
(beta/estável), título e notas. Ela roda `scripts/bump-version.py`, commita,
cria a tag `v<versão>` e a GitHub Release (beta como prerelease).

> A integração da Sexta-feira não tem permissão de workflows (403), então a
> Action pronta fica em `docs/ci/version-bump.yml`. Para ativar, copie para
> `.github/workflows/version-bump.yml` ou libere a permissão da integração.

### Opção 2 — Pedir à Sexta-feira

Fale **"bump de versão"**: a gente escolhe o número juntos pelo grau das
alterações acumuladas, ela roda o mesmo script, publica na branch e entrega
o relatório. É o caminho enquanto a Action não estiver ativada.

### Manual (qualquer pessoa)

```bash
python3 scripts/bump-version.py 1.16.0b \
  --headline "Título curto da versão" \
  --notes "Notas da versão."
# conferir antes sem escrever:
python3 scripts/bump-version.py 1.16.0b --notes "..." --dry-run
```

O script valida o formato da versão, recusa repetir a versão atual, mostra
o que muda em cada um dos 7 lugares e só então escreve.
