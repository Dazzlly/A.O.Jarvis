package com.example.core

/**
 * Histórico estruturado de versões e builds do A.O.Jarvis exibido dentro do aplicativo
 * ("Sobre o App -> O que mudou") e validado em testes unitários para garantir que toda
 * versão compilada possua descrição clara do que foi adicionado ou alterado.
 */
data class AppReleaseEntry(
    val versionName: String,
    val versionCode: Int,
    val headline: String,
    val changes: List<String>
)

object AppReleaseHistory {

    val entries: List<AppReleaseEntry> = listOf(
        AppReleaseEntry(
            versionName = "1.15.4b",
            versionCode = 40,
            headline = "Correção do Pipeline F-Droid (dois pacotes no mesmo canal)",
            changes = listOf(
                "Pipeline Unificado volta a gerar o repositório F-Droid: applicationId atual declarado primeiro no build.gradle.kts (a condicional do modo legado fazia o pipeline esperar o pacote antigo e rejeitar o APK novo). Workflow em docs/ci/ com extração robusta e sanitização aceitando os dois pacotes: histórico do antigo preservado e APK legado de exportação publicado quando gerado."
            )
        ),
        AppReleaseEntry(
            versionName = "1.15.3b",
            versionCode = 39,
            headline = "Ultima versao do pacote antigo com exportar backup",
            changes = listOf(
                "Migracao opcao 2: build legacyExport gera o pacote antigo com.aistudio.openjarvis.vkmqrx com exportador de backup em destaque para importar no app novo; plano em docs/legacy-export-migration.md."
            )
        ),
        AppReleaseEntry(
            versionName = "1.15.2b",
            versionCode = 38,
            headline = "Central de Permissões sem erro",
            changes = listOf(
                "Correção da Central de Permissões: permissão não concedível neste aparelho mostra explicação sem botão que dá erro; Saúde abre o Health Connect; WireGuard e Tasker abrem o app dono para liberar lá dentro; shell declarado e ativo sem concessão."
            )
        ),
        AppReleaseEntry(
            versionName = "1.15.1b",
            versionCode = 37,
            headline = "Beta: regras fechadas e privacidade configurável",
            changes = listOf(
                "Beta de teste com os pontos 7 a 12 das regras: bump de versão só sob comando, plano de comunicação e canais PC/celular, código dinâmico ajustado para não travar função, chave Gemini própria com seletor de via (minha chave ou Firebase), padrões de interface em teste e Privacidade e Segurança com confirmação configurável por ação, histórico auditável e lista de apps individual ou tudo de uma vez."
            )
        ),
        AppReleaseEntry(
            versionName = "1.15.0b",
            versionCode = 36,
            headline = "BETA: testes instrumentados, report de bug no GitHub e fluxo beta F-Droid",
            changes = listOf(
                "Versão beta de teste (letra b): baixar, testar pelo checklist manual e reportar; confirmada, a estável sai sem o b.",
                "Botão Reportar bug em Configurações: print da tela, seu texto e caminho da tela caem direto como issue no GitHub, sempre com revisão e confirmação antes de enviar.",
                "Testes instrumentados liberados e criados (permissões, Central de Permissões, modelo offline), com job de emulador no CI."
            )
        ),
        AppReleaseEntry(
            versionName = "1.14.0",
            versionCode = 35,
            headline = "Catálogo dinâmico de modelos: nomes reais puxados das APIs",
            changes = listOf(
                "Como Copilot/VS Code: o app puxa os nomes reais dos modelos das APIs com as suas chaves (Gemini, Anthropic, OpenAI, DeepSeek, OpenRouter, Groq e compatíveis) ao abrir o app e ao abrir o seletor de modelo, com cache local.",
                "Nomes inventados legados (ex.: Gemini 4 Hydrogen) removidos: modelo só é chamado pelo nome retornado pela API do provedor; sem chave ou offline, fallback mínimo de modelos reais."
            )
        ),
        AppReleaseEntry(
            versionName = "1.13.0",
            versionCode = 34,
            headline = "Identidade do Lucas: novo applicationId com.dazzlly.aojarvis e migração da versão antiga",
            changes = listOf(
                "O app agora usa o applicationId com.dazzlly.aojarvis (nickname do Lucas), substituindo o legado do Google AI Studio (com.aistudio.openjarvis.vkmqrx). É um app novo para o Android: instale ao lado do antigo e migre os dados.",
                "Configurações ganhou \"Importar dados da versão antiga\": importa histórico, memórias e configurações por arquivo de backup (exportar na versão antiga e importar aqui, sem root) ou leitura direta do pacote antigo com root. Segredos do Keystore antigo precisam ser recadastrados.",
                "Exportar backup deste app em JSON (histórico, memórias, configurações e preferências) para guardar ou migrar de aparelho."
            )
        ),
        AppReleaseEntry(
            versionName = "1.12.0",
            versionCode = 33,
            headline = "Upd-Friday: Permissões completas, Firebase opcional, LLM offline no aparelho e ponte PC",
            changes = listOf(
                "Central de Permissões com as 3 listas do Android (acesso especial, runtime em lote e outras) e ferramentas reais para a IA: SMS, ligação, notificações, localização, contatos, Tasker, shell/root e bloqueio de tela.",
                "Firebase opcional com toggle manual em Configurações: desligado, nada do Firebase inicializa e o app funciona 100% local. Padrão desligado; ativação manual pelo usuário.",
                "Modelo LLM offline rodando no próprio aparelho via MediaPipe: baixar com progresso, carregar e conversar sem rede e sem depender de Ollama/PC; no modo Somente Offline o Jarvis usa esse modelo.",
                "Ponte com a futura versão PC preparada (protocolo v3, negociação de capacidades e sincronização) e arquivo de regras de IA renomeado para .ai-crules."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.10",
            versionCode = 32,
            headline = "Globo 3D Neural-Atômico ⚛, Pontos Saltando como Linhas, Mixer de Camadas & Novos Motores",
            changes = listOf(
                "Novo Estilo 5 (Rede Neural & Átomo 3D ⚛) e Reação 4 (Impulsos Neurais + Pontos Saltando como Linhas): filamentos sinápticos com impulsos elétricos luminosos, 3 órbitas atômicas com 6 elétrons girando e pontos que saltam para fora em linhas brilhantes nos picos de voz.",
                "Comportamento Silêncio vs Fala (Silence Gate): em silêncio ou nas pausas entre palavras, os picos e raios zeram completamente enquanto o globo segue girando/circulando de forma contínua e fluida como um átomo neural vivo.",
                "2 novos motores comparáveis lado a lado no Laboratório 3D: Motor 4 GPU OpenGL ES Vetorial (GL_LINES + GL_POINTS direto na GPU com nitidez cristalina e fallback 3D) e Motor 5 Cache de Movimento Pré-Gravado (180 keyframes cíclicos em RAM), além do novo Mixer de Camadas 3D com 6 camadas combináveis e 3 controles deslizantes."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.9",
            versionCode = 31,
            headline = "Globo Espectral 3D Globalform (OpenGL ES/GLSL + Cache 3D) & Área de Testes Interativa",
            changes = listOf(
                "Modo 4 (Globalform) totalmente refeito: saiu o rosto 2D e entrou um Globo Espectral 3D geométrico em tempo real sincronizado ao tema ativo, com 4 estéticas 3D (1. Esfera Geodésica Holográfica, 2. Esfera Líquida de Plasma, 3. Globo de Partículas e Anéis Orbitais estilo JARVIS e 4. Poliedro Cristalino Facetado).",
                "Motor duplo em GLSL + Cache 3D: renderização GPU real via OpenGL ES 2.0 + Shaders GLSL em TextureView transparente (com monitoramento de FPS e ajuste automático de qualidade) e malha 3D pré-calculada em cache (icosaedro subdividido + nuvem Fibonacci) para máxima compatibilidade e fallback automático sem travamentos.",
                "Nova Área de Testes 3D Globalform em Configurações: teste ao vivo todas as 36 combinações (Estilo 1–4 × Motor 1–3 × Reação ao Som 1–3), presets rápidos como 3·1·1, simuladores de sinal de áudio + voz real TTS e botão para aplicar a combinação favorita."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.8",
            versionCode = 30,
            headline = "Visualizador de Áudio em Tempo Real (4 Modos: Compatível, Onda, Círculo e Globalform)",
            changes = listOf(
                "4 modos configuráveis de animação de áudio em Configurações (padrão seguro: Animações desligadas / Modo Compatível-Leve): 1) Desligado (Compatível/Leve), 2) Animação em Onda (Intermediário), 3) Animação em Círculo radial 360° (Intermediário) e 4) Animação modo Global / Globalform com detecção de fonemas e visemas em tempo real (Pesado / alto recurso), com teste interativo de prévia.",
                "Motor PhonemeVisemeEngine sincronizado em tempo real com a fala do Android TTS (onRangeStart palavra por palavra + cadência de fallback), captura de microfone (RMS + parciais) e sessões Gemini Live / Tradutor ao Vivo, com transições suaves de boca, piscada natural e sinais emocionais.",
                "Ativação estrita baseada em voz e áudio falado: o visualizador só aparece durante escuta de microfone, resposta falada, leitura em voz alta de qualquer texto ou Gemini Live/HUD — nunca em interações puramente de texto ou imagem."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.7",
            versionCode = 29,
            headline = "Widgets Adaptativos, Tema Dinâmico, Modo Transparente e Favoritos Sincronizados com o HUD",
            changes = listOf(
                "Todos os 3 widgets da tela inicial agora são livremente redimensionáveis (de 1×1 até 4×3) e adaptam automaticamente de 1 a 6 botões, cabeçalho, selo de status e barra de telemetria ao vivo (motor ativo, HUD e bateria) conforme a proporção escolhida.",
                "Sincronização visual automática com o tema ativo do app (TRON Cyber, Obsidian, Daylight e Personalizado com cor de destaque) + estúdio completo de personalização em Configurações e direto na tela inicial (engrenagem / reconfiguração do Android): modo Com Fundo ou Sem Fundo, transparência independente do fundo e dos botões (até só ícones), arredondamento de cantos e seletores de Cabeçalho, Legendas, Info ao Vivo e Contorno.",
                "Personalização livre de 2 a 6 botões favoritos entre 16 funções (Voz, Gemini Live, HUD, Ferramentas IA, Ver Tela, Lanterna, Wi-Fi, Bluetooth, Volume, Silenciar, Brilho, Não Perturbe, Início e Ajustes), com sincronização bidirecional de favoritos entre Widget e HUD Flutuante e botão Restaurar Padrão."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.6",
            versionCode = 28,
            headline = "Widgets na Tela Inicial para Chat de Voz, Gemini Live e HUD do Jarvis",
            changes = listOf(
                "3 novos widgets nativos para a tela inicial do Android no estilo TRON: Central Rápida (4×2 com Voz, Gemini Live e HUD), Chat de Voz Rápido (3×1) e Atalho HUD Flutuante (3×1 com botão abrir/expandir e liga/desliga).",
                "Acesso instantâneo direto da tela inicial: o botão de Voz inicia a escuta no Console, o botão Live abre o Gemini Live em tempo real e o botão HUD abre/expande o overlay flutuante sobre a tela inicial sem precisar abrir o app (com fallback automático para permissão de sobreposição).",
                "Sincronização automática de status do HUD nos widgets e novo cartão 'Widgets na Tela Inicial' em Configurações com fixação em 1 toque (requestPinAppWidget)."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.5",
            versionCode = 27,
            headline = "Inteligência Cotidiana Completa, Tradutor Live & Correções nos Modelos Locais",
            changes = listOf(
                "Central de Ferramentas Cotidianas com Gemini 4 Hydrogen padrão (e failover rápido 3.5 Flash-Lite): Google Search e Google Maps com GPS/fontes verificadas, Pesquisa Profunda autônoma multi-etapas, Análise de Documentos (PDF nativo + Word .docx, Excel .xlsx, PowerPoint .pptx e texto via SAF), Pontuação & Decisão estruturada e Busca Semântica inteligente.",
                "Modo Tradutor ao Vivo (fala para fala em tempo real) integrado diretamente ao painel Gemini Live com seleção e inversão de 8 idiomas.",
                "Modelos Locais corrigidos de ponta a ponta: ativar 'Usar Padrão' agora troca o roteamento automaticamente para o modelo Ollama escolhido, proteção contra erro HTTP 400 ao compartilhar tela com modelos somente-texto, URLs diretas .gguf com validação de cabeçalho + importação real no Ollama (/api/blobs + /api/create), auto-detecção de servidor e botão 'Testar Modelo Ativo'."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.4",
            versionCode = 26,
            headline = "Job Único Sequencial Otimizado & Fim do Conflito CodeQL Default Setup",
            changes = listOf(
                "Pipeline CI/CD refatorado em um único job sequencial: checkout, JDK 21, Gradle 9.3.1, SDK, keystores e compilação Kotlin/Java executados uma única vez e reaproveitados no empacotamento do APK.",
                "Detecção automática de conflito com o CodeQL Default Setup do GitHub: quando o Default Setup está ativo, o SARIF é gerado, resumido no Job Summary e anexado ao artefato sem falhar; ao desativá-lo, o envio direto para a aba Security ativa automaticamente.",
                "Isolamento seguro do rastreador CodeQL antes da assinatura do APK e F-Droid, com limpeza garantida (if: always()) de credenciais temporárias."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.3",
            versionCode = 25,
            headline = "Workflow Unificado de CI/Segurança/Release & Correção do CodeQL v4",
            changes = listOf(
                "Workflows do GitHub Actions unificados em um único pipeline (CI, CodeQL, Build APK, GitHub Release, F-Droid e GitHub Pages), removendo o arquivo duplicado codeql.yml.",
                "Análise CodeQL (java-kotlin) corrigida com compilação dedicada Kotlin/Java (:app:compileDebugKotlin :app:compileDebugJavaWithJavac), cache desabilitado na extração, 4 GB de heap e matriz formal.",
                "Migração das Actions para Node.js 24 (checkout@v6, setup-java@v5, setup-gradle@v6 e codeql-action@v4), eliminando avisos de depreciação."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.2",
            versionCode = 24,
            headline = "Blindagem de Segurança: Correção de 55 Alertas de Dependências Transitivas",
            changes = listOf(
                "Bouncy Castle (bcprov/bcpkix/bcutil-jdk18on) atualizado globalmente para 1.87, corrigindo alertas críticos, altos e moderados.",
                "Netty 4.1 (netty-handler, codec-http2, codec-http, codec, common e proxy) atualizado para 4.1.137.Final, corrigindo todos os 41 alertas de TLS/SNI, HTTP/2, smuggling e DoS.",
                "Google Guava atualizado para 33.7.2-android / 33.7.2-jre, JDOM2 para 2.0.6.1, jose4j para 0.9.7, Commons Lang3 para 3.20.0 e Apache HttpClient para 4.5.14.",
                "100% das funcionalidades do aplicativo preservadas sem quebra de compatibilidade."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.1",
            versionCode = 23,
            headline = "Correção de Segurança (Secret Scanning) & Pipeline CodeQL Android",
            changes = listOf(
                "Removido o arquivo legado app/google-services.json que continha uma Google API Key exposta no repositório e protegido contra commits futuros via .gitignore.",
                "Criado modelo seguro sem segredos (app/google-services.json.example) mantendo injeção via GitHub Secrets no CI e importação em runtime no app.",
                "Adicionado workflow dedicado .github/workflows/codeql.yml com restauração prévia de debug.keystore para corrigir falhas do CodeQL na tarefa :app:validateSigningDebug.",
                "Criado arquivo oculto .AI-instructionConstructApp.txt com guia técnico de arquitetura, compilação, testes e releases."
            )
        ),
        AppReleaseEntry(
            versionName = "1.11.0",
            versionCode = 22,
            headline = "Modo Live com Controle Real, Visão de Tela ao Vivo & STT/TTS Confiável",
            changes = listOf(
                "Gemini Live agora executa 11 ferramentas nativas em tempo real: bateria ao vivo, brilho, Bluetooth, Wi-Fi, volume, lanterna, apps, ligações/WhatsApp, alarmes, Maps, agenda/GPS, pesquisa web e Casa Inteligente.",
                "Compartilhamento de tela corrigido (buffer.rewind + espera de quadro fresco + AssistStructure) com streaming de quadros ao vivo no Gemini Live e botão Ver Tela direto no painel Live.",
                "Leitura real de bateria sem cache desatualizado, escala dinâmica de brilho (Android 10–16), Bluetooth inteligente e reconhecimento de comandos falados naturais ('aumenta o brilho', 'desliga o bluetooth').",
                "STT/TTS reconstruído sem auto-bind em serviço stub, com watchdogs de auto-parada, commit automático da transcrição parcial, proteção contra travamento de TTS e onda sonora real."
            )
        ),
        AppReleaseEntry(
            versionName = "1.10.0",
            versionCode = 21,
            headline = "Privacidade, LGPD, Exportação/Exclusão de Dados & Notas por Build",
            changes = listOf(
                "Nova guia Privacidade e Segurança com transparência de todos os dados compartilhados e inventário em tempo real.",
                "Botão Baixar Meus Dados (JSON) via SAF (sem permissões amplas de armazenamento) com omissão automática de API Keys e tokens.",
                "Exclusão seletiva por categoria e exclusão total (Local + Cloud Firestore) com confirmação explícita.",
                "Documentação completa de conformidade LGPD (Lei nº 13.709/2018), Marco Civil, GDPR, LICENSE (MIT), PRIVACY.md, SECURITY.md e THIRD_PARTY_LICENSES.md.",
                "Descrição automática das alterações em todas as Builds, GitHub Releases, F-Droid, GitHub Pages e dentro do app em Sobre o App."
            )
        ),
        AppReleaseEntry(
            versionName = "1.9.0",
            versionCode = 20,
            headline = "Guia Sobre o App & Portal Oficial no GitHub Pages",
            changes = listOf(
                "Nova guia Sobre o App na última posição do menu lateral com link direto ao repositório oficial (Dazzlly/A.O.Jarvis), Issues e Releases.",
                "Portal oficial no GitHub Pages (tema TRON) com Manual Completo, Área para Desenvolvedores, Objetivo do App e Agradecimentos.",
                "Publicação integrada de docs/ no gh-pages mantendo o repositório F-Droid intacto."
            )
        ),
        AppReleaseEntry(
            versionName = "1.8.0",
            versionCode = 19,
            headline = "Correções nos Modelos Locais, Botão Apagar & Cérebro Unificado",
            changes = listOf(
                "Correções no download, cancelamento imediato e execução de modelos locais (Ollama local/LAN e arquivos .gguf offline).",
                "Botão dinâmico Apagar ao concluir o download de cada modelo para liberar espaço com confirmação.",
                "Pesquisa na internet em tempo real (WebResearchEngine + Google Search) integrada a todos os motores de IA.",
                "Cérebro de IA unificado com acesso integrado a Casa Inteligente, fluxos n8n, Webhooks, WhatsApp Meta, agenda, GPS e HUD."
            )
        ),
        AppReleaseEntry(
            versionName = "1.7.0",
            versionCode = 18,
            headline = "Nova Aba Modelos Locais & Catálogo Ollama/Offline",
            changes = listOf(
                "Nova aba Modelos Locais abaixo de Configurações com roteamento entre Nuvem, Rede/LAN, Local e Offline Puro.",
                "Catálogo otimizado com Gemma 3n E2B/E4B e Gemma 4 E2B/E4B (recomendados), Qwen3.5, Llama 3.2, Moondream 2, Phi-4 Mini, SmolLM3 e modelo personalizado.",
                "Opção imediata de definir o modelo baixado como padrão e guia multimodal / Modo Live Offline."
            )
        ),
        AppReleaseEntry(
            versionName = "1.6.0",
            versionCode = 17,
            headline = "Aba Automações, Fluxos n8n, Casa Inteligente & WhatsApp Meta",
            changes = listOf(
                "Fluxos visuais estilo n8n com nós de gatilho, condição IF, IA, HTTP/Webhook, Casa Inteligente e WhatsApp.",
                "Casa Inteligente & Rotinas com Home Assistant, Philips Hue Bridge, Tuya/ESPHome/Tasmota e apps de terceiros.",
                "Automações de IA agendadas e Modo Continuidade Automática com condições de parada.",
                "Meta WhatsApp Cloud API v21.0, conectores de APIs abertas e logo oficial do disco Tron no menu lateral e botão flutuante."
            )
        ),
        AppReleaseEntry(
            versionName = "1.5.1",
            versionCode = 16,
            headline = "Menu Lateral Moderno & Botão Flutuante HUD AssistiveTouch",
            changes = listOf(
                "Substituição da barra inferior por menu lateral acionado pelo ícone # e renomeação para Configurações e AutoCode.",
                "Botão Flutuante AssistiveTouch com mini-chat, Microfone, Modo Live, Compartilhar Tela e 4 a 6 atalhos personalizáveis.",
                "Transparência configurável e aderência ao tema ativo do aplicativo."
            )
        ),
        AppReleaseEntry(
            versionName = "1.5.0",
            versionCode = 15,
            headline = "APIs Externas, Hub de Agentes/Skills/Plugins & Code Studio",
            changes = listOf(
                "Integração com Claude (Anthropic), OpenAI, DeepSeek, Groq, OpenRouter e endpoints OpenAI-compatíveis via Android Keystore.",
                "Hub de Agentes, Skills e Plugins HTTP integrado ao orquestrador.",
                "Jarvis Code Studio (estilo ClaudeCode/Codex) com diffs unificados, workspace e Pull Requests no GitHub.",
                "Tela inicial repaginada e minimalista com Central de Controle retrátil."
            )
        ),
        AppReleaseEntry(
            versionName = "1.4.4",
            versionCode = 14,
            headline = "Correção do Login Google & Guia App Check Debug Token",
            changes = listOf(
                "Estado da conta Google conectada (nome, e-mail e botão Sair/Logoff) refletido imediatamente após autenticação.",
                "Instrução direta de onde cadastrar o App Check Debug Token no Firebase Console."
            )
        ),
        AppReleaseEntry(
            versionName = "1.4.3",
            versionCode = 13,
            headline = "Correção Pós-Build CI (apksigner)",
            changes = listOf(
                "Extração segura de certificados SHA-1/SHA-256 via apksigner verify em Python eliminando falhas exit code 1 no CI."
            )
        ),
        AppReleaseEntry(
            versionName = "1.4.2",
            versionCode = 12,
            headline = "Pipeline GitHub Actions Estabilizado",
            changes = listOf(
                "Validação prévia de keystore/alias, localização de APK via output-metadata.json e controle de concorrência no workflow."
            )
        ),
        AppReleaseEntry(
            versionName = "1.4.0",
            versionCode = 10,
            headline = "Ponte Desktop LAN Bridge v2 & Contraste WCAG",
            changes = listOf(
                "LAN Bridge v2 com pareamento HMAC-SHA256, SSE, mDNS e cliente Python 3.",
                "Contraste dinâmico WCAG nos temas claro, escuro e personalizado."
            )
        ),
        AppReleaseEntry(
            versionName = "1.3.0",
            versionCode = 4,
            headline = "Detecção Leve 'Hey Jarvis' (AudioRecord)",
            changes = listOf(
                "Detecção de palavra-chave Hey Jarvis em PCM 16 kHz com VAD adaptativo integrada ao Foreground Service."
            )
        ),
        AppReleaseEntry(
            versionName = "1.0.0",
            versionCode = 1,
            headline = "Lançamento Inicial do A.O.Jarvis",
            changes = listOf(
                "Base inicial com Gemini Cloud, Gemini Live, Ollama via Wi-Fi, escuta contínua e atualizações via GitHub Releases e F-Droid."
            )
        )
    )

    fun findForVersionCode(versionCode: Int): AppReleaseEntry {
        return entries.firstOrNull { it.versionCode == versionCode } ?: entries.first()
    }
}
