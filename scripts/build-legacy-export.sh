#!/usr/bin/env bash
# Gera a ÚLTIMA versão do pacote antigo (com.aistudio.openjarvis.vkmqrx)
# com o exportador de backup em destaque, a partir do código atual.
# Ver docs/legacy-export-migration.md (plano completo, assinatura e passo
# a passo no aparelho).
#
# Uso:
#   scripts/build-legacy-export.sh            # APK debug (teste local)
#   scripts/build-legacy-export.sh release    # APK release (assinatura
#                                             # via env, como no CI)
#
# ATENÇÃO assinatura: para instalar POR CIMA do app antigo já instalado,
# o APK precisa ser assinado com a MESMA chave do app antigo. Com chave
# diferente o Android recusa a atualização (só instala desinstalando o
# antigo — e desinstalar apaga os dados que queremos exportar).
set -euo pipefail
cd "$(dirname "$0")/.."

MODE="${1:-debug}"
case "$MODE" in
  debug)   TASK="assembleDebug" ;;
  release) TASK="assembleRelease" ;;
  *) echo "Uso: $0 [debug|release]" >&2; exit 1 ;;
esac

./gradlew ":app:$TASK" -PlegacyExport=true

echo
echo "APK do pacote antigo gerado em:"
find app/build/outputs/apk -name "*.apk" -newer app/build.gradle.kts -print 2>/dev/null || \
  find app/build/outputs/apk -name "*.apk" -print
echo "Confira o pacote antes de instalar: com.aistudio.openjarvis.vkmqrx"
