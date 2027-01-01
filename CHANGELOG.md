# Changelog — Histórico de Versões e Releases do A.O.Jarvis

Todas as alterações relevantes, novos recursos, correções e melhorias de cada versão e build do **A.O.Jarvis** (`com.dazzlly.aojarvis`) são documentadas abaixo em ordem cronológica reversa.

Este arquivo alimenta automaticamente as notas de lançamento das **GitHub Releases**, o resumo de cada **Build no GitHub Actions**, o **repositório F-Droid** e o **portal oficial no GitHub Pages**.

---

## [1.15.4b] - Build 40 (BETA de teste)
### Alterado
- Pipeline Unificado volta a gerar o repositório F-Droid: applicationId atual declarado primeiro no build.gradle.kts (a condicional do modo legado fazia o pipeline esperar o pacote antigo e rejeitar o APK novo). Workflow em docs/ci/ com extração robusta e sanitização aceitando os dois pacotes: histórico do antigo preservado e APK legado de exportação publicado quando gerado.

---

## [1.15.3b] - Build 39 (BETA de teste)
### Alterado
- Migracao opcao 2: build legacyExport gera o pacote antigo com.aistudio.openjarvis.vkmqrx com exportador de backup em destaque para importar no app novo; plano em docs/legacy-export-migration.md.

---

## [1.15.2b] - Build 38 (BETA de teste)
### Alterado
- Correção da Central de Permissões: permissão não concedível neste aparelho mostra explicação sem botão que dá erro; Saúde abre o Health Connect; WireGuard e Tasker abrem o app dono para liberar lá dentro; shell declarado e ativo sem concessão.

---

## [Não lançado] - Correções do CI
### Corrigido
- Central de Permissões sem botão que dá erro: permissão não concedível em app comum (histórico de navegação, superuser sem root, informações do carro, privilegiada/sistema, gerenciar mídia) mostra "Não concedível neste aparelho" com o porquê e o que destravaria; Saúde abre a tela do Health Connect; WireGuard/Tasker abrem o app dono para liberar lá dentro; shell aparece declarado e ativo sem concessão. Todas as permissões continuam declaradas.
- Testes unitários: modelos Gemini legados/inventados migram para gemini-2.5-flash (ponto 4), org.json no classpath de teste para o parser da API direta (ponto 10) e Robolectric fixado no SDK 35 suportado.
- Import do `ProgressListener` do MediaPipe no motor offline: pacote correto é `com.google.mediapipe.tasks.genai.llminference` (não `tasks.core`), que quebrava a compilação Kotlin no CI.

---

## [1.15.1b] - Build 37 (BETA de teste)
### Alterado
- Beta de teste com os pontos 7 a 12 das regras: bump de versão só sob comando, plano de comunicação e canais PC/celular, código dinâmico ajustado para não travar função, chave Gemini própria com seletor de via (minha chave ou Firebase), padrões de interface em teste e Privacidade e Segurança com confirmação configurável por ação, histórico auditável e lista de apps individual ou tudo de uma vez.

---

## [1.15.0b] - Build 36 (BETA de teste)
### Adicionado (Branch Upd-Friday: ponto 6 — testes, beta e report de bug)
- **Testes instrumentados liberados** (decisão do Lucas, 2027-01-01, ponto 6): `androidTest` real (catálogo de permissões, Central de Permissões, modelo offline), job de emulador no CI e checklist manual em `docs/manual-test-checklist.md`.
- **Report de bug no app**: card em Configurações com print da tela, texto e caminho da tela, revisão exata e confirmação antes de enviar; issue direta no GitHub com token dele ou página pré-preenchida sem token; print salvo em Pictures/A.O.Jarvis para anexar.
- **Fluxo beta F-Droid**: versão de teste com "b" no final (1.15.0b), estável sem b após confirmação; convenção e passos em `docs/fdroid-beta-flow.md`.

---

## [Não lançado] - Branch Upd-Friday: autonomia e confirmações (ponto 12 — 12 de 12 fechados)
### Adicionado
- **Privacidade e Segurança: autonomia configurável** (decisão do Lucas, 2027-01-01, ponto 12): interruptores separados de wake word e de leitura de notificações; indicador visual do microfone; pausa temporária "silêncio por 1h"; lista de apps cujas notificações podem ser lidas, cada um ligável/desligável individualmente e com ativar tudo / desativar tudo de uma vez.
- **Matriz de confirmação por tipo de ação** (enviar mensagem, ligar, apagar dados, shell/root, bloquear tela, automação externa): sempre perguntar / permitir direto / negar, padrão perguntar, aplicada em SMS/WhatsApp/ligação e nas ferramentas de dispositivo; ação pendente confirma ou cancela na própria aba.
- **Sugestão negociável**: após 5 confirmações acertadas da mesma ação, o app sugere liberar direto — nunca libera sozinho.
- **Histórico auditável**: transcrições de voz e ações com resultado na aba Privacidade e Segurança, para conferir se ele ouviu/escreveu certo.
- Com isso, os **12 pontos** da revisão das regras estão fechados no `.ai-crules`.

---

## [Não lançado] - Branch Upd-Friday: regras de UI como padrão (ponto 11)
### Alterado
- **Regras de UI como padrão de qualidade, em teste** (decisão do Lucas, 2027-01-01, ponto 11 das regras): testTag, alvo de toque de 48dp, arquivos com menos de 500 linhas e ordem fixa de abas valem como padrão; quando a função pedir, exceção permitida desde que registrada no `.ai-crules`. Regra a serviço do app, não o app a serviço da regra — a revisar com o uso.

---

## [Não lançado] - Branch Upd-Friday: chave Gemini própria (ponto 10)
### Adicionado
- **Chave Gemini própria + seletor de via** (decisão do Lucas, 2027-01-01, ponto 10): campo em Configurações para cadastrar a chave da API do Google (cofre Android Keystore, nunca texto puro); motor direto `GeminiDirectApiEngine` fala com a API do Google sem Firebase, modelo pelo catálogo dinâmico. Com Firebase ligado, ele opta entre "Minha chave de API" e "Firebase com Google" (escolha persistida). Sem chave e sem Firebase, Gemini fica indisponível com mensagem honesta. APIs de terceiros não mudam.

---

## [Não lançado] - Branch Upd-Friday: código dinâmico sem travar função (ponto 9)
### Alterado
- **Proibição legada de código dinâmico substituída** (decisão do Lucas, 2027-01-01, ponto 9 das regras): a proibição veio do Google AI Studio, não foi pedido dele. Função/interação em primeiro lugar — biblioteca nativa necessária entra empacotada no APK e revisada (ex.: MediaPipe); a regra só barra baixar código executável solto (`.dex`/`.jar`/`.so`) da internet após a instalação, sem revisão/assinatura dele. Arquivo de modelo é dado, não código: baixa com verificação de integridade. Função que só exista com código dinâmico vira caso para ele decidir, não proibição automática.

---

## [Não lançado] - Branch Upd-Friday: plano de comunicação (ponto 8)
### Adicionado
- **Arquitetura de canais** (decisão do Lucas, 2027-01-01, ponto 8): cada app com seu canal principal próprio; vínculo PC↔celular nomeado pelas pontas; canais externos (WhatsApp/Instagram/Telegram) preparados para MCP/conectores/APIs. Plano em `docs/communication-plan.md`, protocolo v4 em `desktop_bridge/PROTOCOL.md`.
- **Base no código**: `channels/JarvisChannel.kt` (tipos principal/vínculo/externo + registro) e `voice/WssDesktopBridgeClient.kt` (WSS com pinning atrás de `DesktopBridgeClient`, aguardando servidor PC, sem fingir conexão); pareamento com nome das pontas, MAC real registrado e pin do certificado.

---

## [Não lançado] - Branch Upd-Friday: bump de versão sob comando (ponto 7)
### Alterado
- **Bump de versão não é a cada commit** (decisão do Lucas, 2027-01-01, ponto 7 das regras): vale quando ele fala para subir a versão nova, depois da soma das modificações pedidas, para baixar e testar sabendo que é a versão certa. Número pelo grau das alterações (correção=patch, função=minor, mudança grande=major; beta com `b`, estável sem `b`).
- **`scripts/bump-version.py`**: sincroniza os 7 lugares de uma vez (Gradle, CHANGELOG, histórico no app, fastlane pt-BR/en-US, GitHub Pages, workflow), com validação e `--dry-run`. `versionCode` sempre crescente e mesma chave, sem quebrar atualização/entrega (F-Droid).
- **Action de bump manual** pronta em `docs/ci/version-bump.yml` (`workflow_dispatch`: versão, tipo beta/estável, título, notas; commita, cria tag e release) — a integração não tem permissão de workflows (403), então ativar copiando para `.github/workflows/`; até lá, pedir "bump de versão" à Sexta-feira. Processo em `docs/version-bump.md`.

---

## [Não lançado] - Branch Upd-Friday: CI oficial (ponto 5)
### Alterado
- **CI do GitHub como portão oficial de build/testes** (decisão do Lucas, 2027-01-01, ponto 5 das regras): workflow completo pronto em `docs/ci/android-ci.yml` (build debug/release, testes JVM, lint, cache Gradle, JDK 21, SDK 36, assinatura via Secrets quando existirem) para copiar para `.github/workflows/`. Nada fingido: quem não compilar declara honestamente; proibido fingir `BUILD SUCCESSFUL`.
- **Base de referência do Android SDK** em `docs/android-sdk-reference.md`: permissões (runtime/especial/privilegiadas), foreground services no target 36, NotificationListener/DeviceAdmin, SAF/Photo Picker, WorkManager, MediaPipe LLM Inference, Compose e build/assinatura, com fontes oficiais.

---

## [1.14.0] - Build 35
### Adicionado (Branch Upd-Friday: catálogo dinâmico de modelos)
- **Catálogo dinâmico de modelos** (decisão do Lucas, 2026-12-31, ponto 4 das regras), como Copilot/VS Code: o app puxa os nomes reais dos modelos das APIs com as chaves do usuário — Gemini (`/v1beta/models`), Anthropic (`/v1/models`) e provedores OpenAI-compatíveis (`/models`: OpenAI, DeepSeek, OpenRouter, Groq, custom) — ao abrir o app e ao abrir o seletor de modelo, com cache local de 6h.
- **Nomes inventados legados removidos** (ex.: "Gemini 4 Hydrogen/Argon", "Gemini 3.8"): modelo só é chamado pelo nome retornado pela API do provedor; sem chave/offline, fallback mínimo de modelos reais (`gemini-2.5-flash`, `gemini-2.5-flash-lite`, `gemini-2.5-pro`).
- **Chave de assinatura própria gerada** (ponto 3): keystore PKCS12 alias `dazzlly` entregue ao Lucas para download e cadastro nos GitHub Secrets; cópia criptografada guardada com a Sexta-feira, fora do repositório. Nenhuma senha no repo.

---

## [1.13.0] - Build 34
### Alterado (Branch Upd-Friday: identidade do Lucas + migração de dados)
- **Novo applicationId `com.dazzlly.aojarvis`** (decisão do Lucas, 2026-12-31, ponto 2 das regras): substitui o legado do Google AI Studio (`com.aistudio.openjarvis.vkmqrx`). Para o Android é um app novo — instale ao lado do antigo, migre os dados e só depois desinstale o antigo. Namespace Kotlin segue `com.example` por menor risco.
- **Ferramenta "Importar dados da versão antiga" em Configurações**: importa histórico (conversas, mensagens, memórias, comandos de voz, traces), configurações (DataStore) e SharedPreferences. Caminhos reais: arquivo de backup JSON via SAF (exportar na versão antiga, importar na nova — sem root) ou leitura direta da pasta do pacote antigo com root (sem root o Android bloqueia e a tela explica). Segredos cifrados com a chave do Keystore do app antigo não migram e precisam ser recadastrados.
- **Exportar backup** deste app em JSON pela mesma tela.
- ⚠️ **Aviso de migração**: quem atualizar do pacote antigo não recebe atualização por cima (applicationId diferente). Firebase/F-Droid precisam cadastrar `com.dazzlly.aojarvis` com SHA-1/SHA-256 ao publicar.
- **Assinatura com chave própria** (ponto 3 das regras): Gradle e CI leem `ANDROID_KEYSTORE_BASE64`/`ANDROID_KEYSTORE_PASSWORD`/`ANDROID_KEY_ALIAS`/`ANDROID_KEY_PASSWORD` dos GitHub Secrets, com fallback debug honesto sem chave. Guia em `docs/signing-keystore.md` (gerar chave, backup offline em 2 lugares, cadastrar secrets; Secrets não é backup recuperável).

---

## [1.12.0] - Build 33
### Adicionado (Branch Upd-Friday: Permissões completas, Firebase opcional, LLM offline no aparelho, ponte PC v3)
- **Central de Permissões (as 3 listas do Android)**: Acesso especial (todos os arquivos, sobrepor, Não Perturbar, escrever configurações, ler notificações, instalar apps, alarme exato, dados de uso, bateria, administrador do aparelho, NFC, PiP), Gestão de permissões runtime em lote (agenda, atividade física, câmera, contatos, dispositivos por perto, fotos/vídeos/áudio opcionais, localização, microfone, notificações, chamadas, saúde, SMS, telefone) e Outras permissões declaradas/documentadas (WireGuard, Tasker, shell/root, carro, privilegiadas). Ferramentas reais para a IA: enviar/ler SMS, ligar, registro de chamadas, contatos, localização, Wi-Fi, notificações recentes, Tasker, shell/root e bloquear tela.
- **Firebase opcional de verdade**: toggle manual em Configurações; desligado, nada do Firebase inicializa e o app abre 100% local. Sem google-services.json o plugin já não era aplicado no build. Padrão desligado; ativação manual pelo usuário.
- **Modelo offline no aparelho (MediaPipe LLM Inference)**: baixar modelo .task com progresso/retomada/SHA-256 opcional, carregar e conversar 100% offline no celular, sem depender de Ollama/PC. No modo Somente Offline o Jarvis usa esse modelo. Ollama/GGUF continua como opção separada.
- **Ponte PC v3 preparada**: interface/cliente Android (`DesktopBridgeClient`) para falar com a futura versão desktop, negociação de capacidades, schemas JSON, sincronização com tombstones e checklist do servidor PC em `desktop_bridge/PROTOCOL.md`.
- **Regras de IA renomeadas** para `.ai-crules` (A.I. Creation Rules), atualizadas com o estado novo.

---

## [1.11.10] - Build 32
### Adicionado & Aprimorado (Globo 3D Neural-Atômico ⚛, Mixer de Camadas & Novos Motores GPU/Cache)
- **Novo Estilo 5 (`Rede Neural & Átomo 3D ⚛`) & Reação 4 (`Impulsos Neurais + Pontos Saltando como Linhas`)**: combina rede neural tridimensional estilo cérebro (`CachedNeuralGraph` com filamentos sinápticos e impulsos elétricos percorrendo as conexões), 3 órbitas atômicas inclinadas com 6 elétrons luminosos em movimento contínuo e **pontos que saltam para fora como linhas radiais brilhantes** durante os picos de voz.
- **Silence Gate (Silêncio Calmo vs Voz Reativa)**: no silêncio ou pausas entre palavras, todas as reações sonoras (picos e raios) zeram suavemente sem congelar o globo — mantendo apenas o giro orbital 3D suave e os elétrons circulando.
- **2 Novos Motores de Renderização 3D (agora 5 motores comparáveis no Laboratório 3D)**:
  - **Motor 4 — GPU OpenGL ES Vetorial (`GlobalformVectorGlTextureView`)**: renderiza sinapses, raios saltando, malha geodésica, órbitas e partículas direto na GPU via `GLES20.GL_LINES` e `GLES20.GL_POINTS` com nitidez vetorial cristalina e fallback automático para Cache 3D.
  - **Motor 5 — Cache de Movimento Pré-Gravado (`GlobalformMotionKeyframeCache`)**: 180 quadros-chave cíclicos pré-calculados em RAM (matrizes de rotação 3×3, órbitas dos 6 elétrons e fases de impulsos sinápticos) para uso mínimo de CPU.
- **Mixer de Camadas 3D & Simulador de Silêncio no Laboratório 3D**: misture livremente 6 camadas (*Rede Neural*, *Pontos → Linhas*, *Órbitas Átomo ⚛*, *Malha Geodésica*, *Partículas 3D* e *Núcleo*), ajuste 3 sliders (*Tamanho dos Raios*, *Velocidade do Giro 3D* e *Densidade de Sinapses*), teste **Silêncio (Só Giro)**, **Fala + Pausas**, **Picos & Raios** e **Voz Real (TTS)** e salve combinações híbridas (ex.: `5·4·4`, `5·2·4`, `5·5·4`, `3·2·2` e `Híbrido 3+1+5`).

---

## [1.11.9] - Build 31
### Aprimorado & Adicionado (Globo Espectral 3D Globalform & Área de Testes Interativa)
- **Globo Espectral 3D real no lugar do rosto 2D**: o modo **4. Globalform** agora renderiza uma forma geométrica 3D tridimensional (sem rosto 2D) reagindo em tempo real ao microfone, fala/leitura TTS e Gemini Live/HUD.
- **4 Estilos 3D + 3 Motores + 3 Reações ao Som (36 combinações configuráveis)**:
  - **Estilos 3D (1–4)**: `1` Esfera Geodésica 3D Holográfica, `2` Esfera Líquida de Plasma 3D, `3` Globo de Partículas Fibonacci & 3 Anéis Orbitais estilo JARVIS e `4` Poliedro Cristalino 3D Facetado.
  - **Motores 3D (1–3)**: `1` GPU **OpenGL ES 2.0 + GLSL** em tempo real (`TextureView` transparente) com fallback automático para malha 3D em cache, `2` Malha 3D Pré-Calculada em Cache (`Globalform3DMeshCache`, zero alocação por frame) e `3` GPU GLSL com Ajuste Automático de Qualidade por FPS.
  - **Reação ao Som (1–3)**: `1` Deformação Harmônica 3D por bandas de frequência e cadência da fala, `2` Picos Radiais Intensos por volume e `3` Rotação Dinâmica com ondas suaves pela esfera.
- **Nova Área de Testes 3D (`GlobalformTestLabSheet`) em Configurações**: permite testar e comparar ao vivo qualquer combinação (incluindo atalhos prontos como `1·1·1`, `2·1·1`, `3·1·1 JARVIS`, `4·1·2 Cristal`), alternar simuladores de áudio (*Fala Natural*, *Graves & Picos*, *Onda Suave*) ou falar com o **TTS real**, ver FPS/motor ativo e salvar a combinação escolhida.

---

## [1.11.8] - Build 30
### Adicionado (Visualizador de Áudio em Tempo Real — 4 Modos & Globalform por Fonemas/Visemas)
- **4 modos configuráveis em Configurações (`Animação de Voz & Áudio`)**, com **padrão em Modo Compatível/Leve**:
  1. **Animações desligadas (*Modo Compatível/Leve* — Padrão)**: indicador estático minimalista sem loops de Canvas em tempo real, ideal para máxima fluidez e economia de bateria.
  2. **Animação em Onda (*Modo Intermediário*)**: barras acústicas espelhadas em tempo real com onda harmônica luminosa sincronizada ao tema ativo.
  3. **Animação em Círculo (*Modo Intermediário*)**: visualizador radial circular 360° com raios de espectro e anéis concêntricos pulsantes.
  4. **Animação modo Global / Globalform (*Modo mais pesado*)**: avatar holográfico expressivo orientado a fonemas e visemas (`SILENCE`, `AA`, `EE`, `II`, `OH`, `OO`, `MBP`, `FV`, `LTS`) com interpolação spring de formas de boca, piscada natural, pistas emocionais e aura acústica.
- **Telemetria de áudio em tempo real**: `PhonemeVisemeEngine` integrado ao Android TTS (`onRangeStart` + cadência adaptativa), ao `SpeechRecognizer` (RMS/waveform + transcrição parcial), ao **Gemini Live / Tradutor ao Vivo** e ao **HUD Flutuante**, com botão **Testar Prévia** sob demanda em Configurações.
- **Regra estrita de ativação**: o visualizador é exibido exclusivamente quando o microfone está ouvindo ou quando o app está devolvendo informação falada (resposta automática, leitura em voz alta de qualquer texto ou Gemini Live) — nunca durante interações apenas de texto ou imagem.

---

## [1.11.7] - Build 29
### Adicionado & Aprimorado (Widgets Adaptativos, Personalização Total & Favoritos com o HUD)
- **Redimensionamento proporcional dinâmico (1×1 até 4×3)**: todos os 3 widgets da tela inicial escutam `onAppWidgetOptionsChanged` e adaptam automaticamente a quantidade de botões (1, 2, 3, 4 ou grade 3×2 de 6 botões) e as informações exibidas (cabeçalho, badge de status do HUD e linha de telemetria ao vivo com motor de IA e bateria).
- **Sempre no padrão do tema ativo**: os widgets refletem em tempo real o tema selecionado no app (`TRON Cyber`, `Obsidian`, `Daylight` e `Personalizado` com cor de destaque), atualizando instantaneamente ao trocar o tema.
- **Estúdio de Personalização de Widgets (em Configurações e direto pela tela inicial via `JarvisWidgetConfigActivity`)**:
  - **Modo Com Fundo vs Sem Fundo (Transparente)** com prévia adaptativa em tempo real para proporções `1×1`, `3×1`, `4×2` e `4×3`.
  - **Controles padrão de Widget**: transparência do fundo (0–95%), transparência dos botões (0–100%, incluindo modo *só ícones*), arredondamento dos cantos (`8dp–28dp`), e interruptores de **Cabeçalho**, **Legendas**, **Info ao Vivo** e **Contorno Tema**.
  - **Botões Favoritos personalizáveis (2 a 6 slots)** entre 16 ações reais (Chat de Voz, Gemini Live, Abrir/Alternar HUD, Ferramentas IA, Ver Tela, Abrir Jarvis e controles diretos de hardware como Lanterna, Wi-Fi, Bluetooth, Volume, Silenciar, Brilho, Não Perturbe, Início e Ajustes).
  - **Sincronização de Favoritos Widget ↔ HUD Flutuante** + botão **Restaurar Padrão**.

---

## [1.11.6] - Build 28
### Adicionado (Widgets da Tela Inicial do Android)
- **3 Widgets nativos estilo TRON para a tela inicial do Android** (compatíveis com Android 7+ e recursos modernos do Android 12–16 como `targetCellWidth`/`targetCellHeight`, `previewLayout` e cantos arredondados):
  - **A.O.Jarvis · Central Rápida (4×2, redimensionável)**: exibe status ao vivo do HUD (`PRONTO` / `HUD ATIVO`) e 3 botões rápidos para **Chat de Voz**, **Gemini Live** e **Abrir HUD**.
  - **A.O.Jarvis · Chat de Voz (3×1 compacto)**: inicia imediatamente a escuta de comando por voz ou a conversa em tempo real no **Gemini Live**.
  - **A.O.Jarvis · Atalho HUD (3×1 compacto)**: abre e expande o **HUD Flutuante AssistiveTouch** diretamente sobre a tela inicial (com botão secundário de ligar/desligar e fallback seguro caso a permissão de sobreposição ainda não tenha sido concedida).
- **Sincronização em tempo real**: iniciar ou encerrar o `JarvisFloatingHudService` atualiza automaticamente o estado exibido nos widgets fixados.
- **Fixação em 1 toque dentro do app**: adicionado o cartão **Widgets na Tela Inicial** na guia **Configurações** usando `AppWidgetManager.requestPinAppWidget()` (Android 8+).

---

## [1.11.5] - Build 27
### Adicionado (Inteligência Cotidiana & Tradutor ao Vivo)
- **Central de Inteligência Cotidiana (`EverydayToolsSheet`) acessível no Console**:
  - **Análise de Documentos e Arquivos (PDF, Word `.docx`, Excel `.xlsx`, PowerPoint `.pptx`, `.txt`, `.csv`, `.json`)** via seletor seguro SAF (zero permissões amplas de armazenamento), com leitura nativa de PDF em `inlineData` e extração OOXML real para Office.
  - **Pesquisa Profunda Autônoma multi-etapas**: planeja sub-consultas, pesquisa na web, lê o conteúdo das páginas encontradas e sintetiza relatório completo com fontes clicáveis e progresso ao vivo.
  - **Google Maps & Locais com Grounding real**: usa o GPS do aparelho (quando autorizado) junto a `Tool.googleMaps()` + `Tool.googleSearch()` e abre rotas/locais diretamente no Google Maps com 1 toque.
  - **Decidir, Classificar & Pontuar**: gera parecer estruturado em JSON (`SIM` / `NÃO` / `DEPENDE`), nota de 0 a 100, prós, contras, critérios ponderados e próxima ação.
  - **Busca Semântica Inteligente**: combinação híbrida de similaridade vetorial offline + reranqueamento semântico Gemini sobre Memórias, Chat atual ou lista personalizada.
- **Tradutor ao Vivo (Speech-to-Speech)** no painel **Gemini Live**: interpretação bidirecional em tempo real entre 8 idiomas com troca rápida de direção.
- **Atualização da família Gemini no Firebase AI Logic**: padrão atualizado para `gemini-4-hydrogen` com failover automático para `gemini-3.5-flash-lite` e seletor de modelos (`4 Hydrogen`, `3.5 Flash-Lite`, `3.8 Flash`, `4 Argon`) no Console e em Motores.

### Corrigido (Modelos Locais & Offline)
- **Ativação real do modelo local escolhido**: clicar em **Usar Padrão** na tela de Modelos Locais agora alterna imediatamente o roteamento ativo para `Ollama` usando a tag exata instalada.
- **Fim do erro HTTP 400 com Compartilhamento de Tela**: modelos locais somente-texto não recebem mais payload de imagem indevido (com fallback automático para texto caso um modelo customizado rejeite imagens).
- **Download direto `.gguf` + Importação funcional no Ollama**: adicionadas URLs GGUF verificadas para modelos compactos, validação do cabeçalho mágico `GGUF`, importação real no Ollama via `POST /api/blobs` + `POST /api/create`, botão **Auto-Detectar** servidor e **Testar Modelo Ativo** com medição real de latência e tokens/s.

---

## [1.11.4] - Build 26
### Alterado & Corrigido (Pipeline Unificado & CodeQL)
- **Refatoração para um único Job sequencial otimizado (`.github/workflows/release-fdroid.yml`)**:
  - Eliminadas redundâncias de checkout, JDK 21, Gradle 9.3.1, licenças Android SDK, preparo de keystores e compilação dupla — o APK agora reaproveita diretamente as classes Kotlin/Java e saídas KSP já compiladas na etapa do CodeQL, reduzindo o tempo total de execução.
  - Desativação explícita do rastreador nativo do CodeQL (`LD_PRELOAD`) após a extração para manter empacotamento, assinatura (`apksigner`) e publicação F-Droid rápidos e isolados, com etapa garantida `if: always()` de limpeza de credenciais temporárias.
- **Resolução automática do conflito CodeQL *Default Setup* vs SARIF**:
  - Mantida matriz compatível `java-kotlin` (`build-mode: manual`) em `codeql-action@v4`.
  - Adicionada detecção automática via API do GitHub (`code-scanning/default-setup` + fallback `code-scanning/analyses`): quando o *Default Setup* ainda está habilitado no repositório, a análise CodeQL roda integralmente com `upload: never`, gera e resume o SARIF no *Job Summary* e o anexa ao artefato sem falhar; ao desativar o *Default Setup* nas configurações do repositório, o envio direto para a aba *Security* é reativado automaticamente.

---

## [1.11.3] - Build 25
### Alterado & Corrigido (CI/CD & CodeQL)
- **Unificação de Workflows do GitHub Actions**: o workflow separado `codeql.yml` foi mesclado dentro de `.github/workflows/release-fdroid.yml` (**A.O.Jarvis — CI, Segurança (CodeQL), Release & F-Droid**), centralizando análise de segurança CodeQL, build do APK, GitHub Release, F-Droid e GitHub Pages em um único fluxo.
- **Correção definitiva da análise CodeQL (`java-kotlin`)**:
  - Compilação direcionada a `:app:compileDebugKotlin :app:compileDebugJavaWithJavac` com `GRADLE_OPTS` (`-Xmx4g -XX:MaxMetaspaceSize=1g`), `--no-parallel --max-workers=2`, `--stacktrace` e cache do `setup-gradle` desabilitado (`cache-disabled: true`) para extração limpa sem sobrecarga de dexing/empacotamento;
  - Adicionada matriz formal (`strategy.matrix` com `language: java-kotlin` e `build-mode: manual`), eliminando o aviso `User-specified matrix input is not an object`;
  - Validação da `debug.keystore` via `keytool -list` com fallback seguro e limpeza automática (`if: always()`).
- **Migração completa para GitHub Actions em Node.js 24**: atualizados `actions/checkout@v6`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6` e `github/codeql-action/*@v4`, eliminando todos os alertas de depreciação de Node 20, `setup-java@v4` e `codeql-action@v3`.

---

## [1.11.2] - Build 24
### Corrigido (Segurança — Dependências Transitivas)
- **Endurecimento completo das dependências transitivas em `settings.gradle.kts`** (sem remover nem alterar nenhuma funcionalidade do app):
  - **Bouncy Castle (`bcprov-jdk18on`, `bcpkix-jdk18on`, `bcutil-jdk18on`)**: forçado `1.79`/`1.81` → **`1.87`** (corrige Name Constraints bypass, GOST 28147 CTR keystream reuse, timing channels, ASN.1 nesting-depth, bcpkix e LDAP injection).
  - **Netty 4.1 (`io.netty:netty-*`)**: forçado `4.1.93.Final`/`4.1.110.Final` → **`4.1.137.Final`** (corrige SNI Routing Bypass, HTTP/2 Rapid Reset / MadeYouReset / CONTINUATION Flood, Request Smuggling, decompression bomb DoS, vazamentos de `ByteBuf` e CORS/CRLF/Proxy).
  - **Google Guava (`com.google.guava:guava`)**: forçado → **`33.7.2-android`** (APK) e **`33.7.2-jre`** (build/testes JVM), corrigindo alocação descontrolada na desserialização de `CompactHashMap`/`CompactHashSet`/`MapMakerInternalMap`.
  - **JDOM2 (`org.jdom:jdom2`)**: forçado `2.0.6` → **`2.0.6.1`** (corrige XXE Injection).
  - **jose4j (`org.bitbucket.b_c:jose4j`)**: forçado `0.9.5` → **`0.9.7`** (corrige DoS por JWE comprimido).
  - **Apache Commons Lang (`org.apache.commons:commons-lang3`)**: forçado `3.16.0` → **`3.20.0`** (corrige recursão descontrolada).
  - **Apache HttpClient (`org.apache.httpcomponents:httpclient`)**: forçado `4.5.6` → **`4.5.14`** (corrige XSS em versões `< 4.5.13`).

---

## [1.11.1] - Build 23
### Corrigido
- **Correção do GitHub CodeQL (`:app:validateSigningDebug`)**: adicionado workflow dedicado `.github/workflows/codeql.yml` em modo manual (`java-kotlin`) que restaura `debug.keystore` a partir de `debug.keystore.base64` (com fallback seguro via `keytool`) antes do build Gradle e limpa o keystore temporário ao final.
- **Correção de alerta de Secret Scanning (Google API Key)**: removido o arquivo legado `app/google-services.json` do controle de versão, bloqueado o versionamento futuro em `.gitignore` (`app/google-services.json` e `public/assets/aistudio/google-services*.json`) e criado modelo seguro sem segredos `app/google-services.json.example`.
- **Higiene de CI**: limpeza automática do `app/google-services.json` temporário restaurado via secret no `release-fdroid.yml` ao encerrar a etapa de build.

### Adicionado
- Arquivo oculto de governança técnica `.AI-instructionConstructApp.txt` com padrões de arquitetura, build, testes e release para desenvolvimento contínuo assistido por IA.

---

## [1.11.0] - Build 22
### Corrigido
- **Modo Gemini Live com controle real do celular (estilo Google Assistente)**: registradas 11 ferramentas nativas (`GeminiLiveToolBridge`) para leitura ao vivo de bateria, ajuste de brilho, volume, Bluetooth, Wi-Fi, lanterna, Não Perturbe, abertura de apps, chamadas/WhatsApp/SMS, alarmes/timers, mídia/Maps, agenda/GPS, pesquisa web em tempo real, Casa Inteligente e memórias diretamente por voz durante sessões Live.
- **Compartilhamento e leitura real de tela (Chat, HUD e Gemini Live)**:
  - Corrigido o ponteiro do buffer (`buffer.rewind()`) na captura `MediaProjection` do `ScreenShareService`, eliminando descartes silenciosos de quadros e acelerando a captura do 1º quadro;
  - Adicionado envio contínuo e sob demanda de quadros JPEG ao vivo (`sendVideoRealtime`) para o Gemini Live + botão **"Ver Tela" / "Parar Tela"** e badges de status direto no painel Live;
  - Integrada extração de textos visíveis da tela via `AssistStructure` (`JarvisVoiceInteractionSession`) e espera inteligente pelo quadro fresco (`waitForFreshFrame`) antes da análise multimodal.
- **Leitura real da bateria, brilho dinâmico e Bluetooth por voz**:
  - Leitura da bateria agora combina `ACTION_BATTERY_CHANGED` + `BatteryManager` ao vivo em toda consulta (sem cache desatualizado) com resposta falada objetiva;
  - Controle de brilho agora detecta a escala real do aparelho (`config_screenBrightnessSettingMaximum` e `screen_brightness_float` no Android 10–16) e informa claramente se `WRITE_SETTINGS` ainda não foi concedido;
  - Controle de Bluetooth lê o estado real do adaptador e alterna diretamente quando permitido ou abre o painel nativo com feedback claro no Android 13+;
  - Comandos falados em português natural imperativo (`"aumenta o brilho"`, `"desliga o bluetooth"`, `"quanto tem de bateria"`, `"lê a tela"`) reconhecidos com precisão.
- **STT/TTS confiável (sem microfone travado ou aparência fictícia)**:
  - `NativeSpeechController` agora ignora o próprio `JarvisRecognitionService` ao escolher o reconhecedor do sistema (preferindo Google/Samsung ou reconhecedor on-device), evitando loop silencioso;
  - Adicionados watchdogs automáticos de inicialização, silêncio/sem fala e auto-encerramento pós-fala com envio automático da transcrição capturada, além de timeout de segurança no TTS;
  - Onda sonora (`waveformSamples`) e estado de fala (`isSpeaking`) espelhados em tempo real no HUD e no Console.

---

## [1.10.0] - Build 21
### Adicionado
- **Nova guia "Privacidade e Segurança"** no menu lateral (acima de *Sobre o App*) com inventário em tempo real de todos os dados armazenados e compartilhados pelo aplicativo.
- **Exportação completa de dados ("Baixar Meus Dados (JSON)")** via Android Storage Access Framework (zero permissões amplas de armazenamento), incluindo sessões, mensagens, memórias, histórico de voz, automações e preferências, com omissão automática de API Keys e tokens sensíveis por segurança.
- **Exclusão seletiva e total de dados**: remoção individual de Conversas & Logs, Memórias, Chaves & Tokens, Automações & WhatsApp, Backup na Nuvem (Cloud Firestore) e opção de exclusão completa (*Local + Nuvem*) com confirmação explícita.
- **Conformidade detalhada com a LGPD (Lei nº 13.709/2018)**, Marco Civil da Internet (Lei nº 12.965/2014), GDPR e Google Play Data Safety, explicando finalidades, bases legais (Arts. 7º, 9º, 18 e 46) e direitos do titular.
- **Documentação legal e de privacidade completa no repositório e no GitHub Pages**: novos arquivos `LICENSE` (MIT), `PRIVACY.md`, `SECURITY.md`, `THIRD_PARTY_LICENSES.md`, `CHANGELOG.md` e nova aba **Privacidade & LGPD (`#privacidade`)** no portal oficial.
- **Notas de alteração em todas as Builds, Versões e Releases**:
  - Card **"O que mudou / Histórico de Versões"** dentro do app em *Sobre o App* exibindo os detalhes da versão instalada e o histórico expansível de builds anteriores;
  - Aba/seção de **Histórico de Versões** no GitHub Pages (`#versoes`) e metadados em `fdroid-meta.json` / `fdroid.html`;
  - Pipeline CI/CD (`.github/workflows/release-fdroid.yml`) atualizado para extrair automaticamente a descrição da versão (`fastlane` + `CHANGELOG.md`), publicá-la no corpo da **GitHub Release**, anexar `RELEASE_NOTES.txt` na release/artefato de build e exibi-la no resumo do job (`$GITHUB_STEP_SUMMARY`).

### Alterado
- Guia *Sobre o App* atualizada com atalhos diretos para *Privacidade & LGPD* e histórico de versões no GitHub Pages.
- Atalhos de navegação por voz/offline expandidos para abrir *Privacidade e Segurança* (`"abrir privacidade"`, `"lgpd"`, `"meus dados"`).

---

## [1.9.0] - Build 20
### Adicionado
- **Nova guia "Sobre o App"** na última posição do menu lateral com acesso direto ao repositório oficial no GitHub (`Dazzlly/A.O.Jarvis`), informações da build instalada, links para reportar bugs e releases.
- **Portal oficial no GitHub Pages (`docs/`)** no tema visual TRON com:
  - **Manual Completo** pesquisável de configuração e extração de chaves/integrações;
  - **Área para Desenvolvedores** com mapa de pacotes Kotlin/Compose, protocolo `[[ACTION:...]]` e guia de contribuição;
  - **Objetivo do App** em layout moderno e centralizado;
  - **Rodapé de Agradecimentos** às plataformas utilizadas (Google AI Studio, GitHub, Firebase, Android/Compose, Ollama e F-Droid).
- Publicação automática de `docs/` no branch `gh-pages` preservando integralmente o repositório F-Droid.

---

## [1.8.0] - Build 19
### Corrigido
- Correções completas no download, cancelamento imediato e execução de modelos locais (Ollama local/LAN via `/api/pull` e arquivos `.gguf` offline).

### Adicionado
- **Botão dinâmico "Apagar"** exibido automaticamente ao concluir o download de cada modelo local para liberar espaço em disco com confirmação.
- **Pesquisa na internet e leitura de páginas web em tempo real** (`WebResearchEngine` + `Tool.googleSearch()`) integradas a todos os motores de IA (Gemini Cloud, APIs externas e Ollama local).
- **Cérebro de IA unificado** operando como peça única com acesso integrado a Casa Inteligente, fluxos n8n, Webhooks, Meta WhatsApp Cloud API, agenda, GPS, controles de hardware, memórias, HUD flutuante e Gemini Live.

---

## [1.7.0] - Build 18
### Adicionado
- **Nova aba "Modelos Locais"** posicionada abaixo de *Configurações* no menu lateral.
- Roteamento rápido entre **Online/Cloud**, **Rede/LAN (Ollama PC)**, **Local no aparelho**, **Automático** e **Offline Puro**.
- Catálogo otimizado para celulares com pouca RAM e aparelhos avançados: **Gemma 3n E2B/E4B** e **Gemma 4 E2B/E4B** (recomendados com áudio/visão/vídeo/texto), Qwen3.5 0.8B/2B, Gemma 3 1B/4B, Qwen3 1.7B, Llama 3.2 1B/3B, Gemma 2 2B, Moondream 2, Phi-4 Mini, SmolLM3 3B e opção de modelo personalizado.
- Opção imediata para definir como modelo padrão ao concluir o download e guia integrado de capacidades multimodais e Modo Live Offline.

---

## [1.6.0] - Build 17
### Adicionado
- **Nova aba "Automações"** contendo:
  - **Fluxos visuais estilo n8n** (Gatilho → Condição IF → IA → HTTP/Webhook → Casa Inteligente → WhatsApp → Saída) com histórico de execução por nó;
  - **Casa Inteligente & Rotinas** com suporte a Home Assistant, Philips Hue Bridge, Tuya/IFTTT, ESPHome/Tasmota, dispositivos HTTP e apps de terceiros;
  - **Automações de IA agendadas e Modo Continuidade Automática** com condições de parada (palavra-chave, bateria mínima, Wi-Fi, carregamento, limite de ciclos e botão Parar);
  - **Webhooks HTTP** e integração oficial **Meta WhatsApp Cloud API v21.0** + conectores para APIs abertas (Telegram, Notion, Discord, Slack, Spotify, GitHub).
- Logo oficial do **disco Tron** no menu lateral ao lado de `A.O.Jarvis` e no botão flutuante com centro vazado, glow luminoso, 60% de transparência padrão (40% translúcido) e sliders de tamanho e transparência em Configurações.

---

## [1.5.1] - Build 16
### Alterado
- Substituição da barra inferior por **navegação lateral moderna** acionada pelo botão `#` no canto superior esquerdo.
- Abas renomeadas para **Configurações** (antes *Motores*) e **AutoCode** (antes *Estúdio*).

### Adicionado
- **Botão Flutuante estilo AssistiveTouch** para acionar o A.O.Jarvis em segundo plano sobre qualquer aplicativo.
- **HUD flutuante agrupado e minimalista** com barra de chat rápida, Microfone, Modo Live, Compartilhar/Ler Tela e fileira superior com 4 a 6 botões personalizáveis de controle do aparelho, transparência ajustável e aderência ao tema do app.

---

## [1.5.0] - Build 15
### Adicionado
- Suporte a **APIs externas de IA** com chaves próprias (Claude/Anthropic, OpenAI, DeepSeek, OpenRouter, Groq e endpoints OpenAI-compatíveis) protegidas via Android Keystore.
- **Hub de Agentes, Skills e Plugins HTTP** personalizáveis integrados ao orquestrador (incluindo comandos `/plugin` e tags `[[PLUGIN:...]]`).
- **Jarvis Code Studio** (estilo ClaudeCode / Codex) com loop agêntico multi-etapa, diffs unificados coloridos, workspace local com desfazer e criação de Pull Requests no GitHub.
- Repaginação minimalista da **Tela Inicial** com Central de Controle em painel retrátil.

---

## [1.4.4] - Build 14
### Corrigido
- Correção crítica do estado da conta Google conectada após login: nome, e-mail e botão **Sair/Logoff** agora aparecem imediatamente mesmo com `google-services.json` importado em runtime ou erro de inicialização do Firestore.
- Preservação da aba ativa ao conectar/desconectar conta Google.

### Adicionado
- Instrução direta no painel de diagnóstico sobre onde cadastrar o **App Check Debug Token** no Firebase Console e opção de atualizar `google-services.json` mesmo conectado.

---

## [1.4.3] - Build 13
### Corrigido
- Correção definitiva do erro pós-build (`exit code 1`) no GitHub Actions substituindo `keytool -printcert -jarfile` por extração segura via `apksigner verify --print-certs` com fallback em Python.
- Remoção do aviso de depreciação `gradle-home-cache-cleanup` e proteção contra SIGPIPE na extração do fingerprint F-Droid.

---

## [1.4.2] - Build 12
### Corrigido
- Correção do pipeline GitHub Actions para evitar erro *"APK não encontrado após o build"*, com validação prévia de keystore/alias, execução explícita de `:app:packageRelease` / `:app:packageDebug`, leitura via `output-metadata.json` e fallback seguro para `debug.keystore`.
- Adição de controle de concorrência no workflow e sincronização automática da tag de release com `versionName`.

---

## [1.4.1] - Build 11
### Corrigido
- Ordem de inicialização do Firebase App Check no `MainActivity` para entrega correta do debug token e funcionamento do Firebase AI Logic.
- Suporte a múltiplos certificados SHA-1/SHA-256 no `google-services.json` com detecção de pacote divergente.
- Migração automática de modelos Gemini legados salvos localmente e atualização das regras do Cloud Firestore.

---

## [1.4.0] - Build 10
### Adicionado
- Utilitário dinâmico `OAuthClientIdLoader` para leitura do `GOOGLE_OAUTH_WEB_CLIENT_ID` diretamente do `BuildConfig`.
- Contraste automático WCAG nos temas claro, escuro e personalizado.
- **Ponte Desktop / LAN Bridge v2** (HMAC-SHA256, SSE em tempo real, descoberta mDNS `_aojarvis._tcp.` e cliente Python 3 em `desktop_bridge/`).

---

## [1.3.5] - Build 9
### Corrigido & Adicionado
- Leitura precisa do `client_id` OAuth para o pacote `com.aistudio.openjarvis.vkmqrx` no `google-services.json`.
- Integração do **Firebase Crashlytics** e verificação em tempo real do SHA-1 do APK.

---

## [1.3.4] - Build 8
### Corrigido & Adicionado
- Revisão completa do ciclo de `AudioFocus` no TTS e reset limpo do `SpeechRecognizer` após o término da fala.
- Diagnóstico Firebase + botão **Testar API Gemini** com cópia em 1 toque do SHA-1 e App Check Debug Token.

---

## [1.3.3] - Build 7
### Corrigido & Adicionado
- Contraste dos títulos nos temas escuros e execução confiável da chamada **"Hey Jarvis"** e transcrições STT.
- Suporte à importação direta de `google-services.json` dentro do app e via secret `GOOGLE_SERVICES_JSON` no CI.

---

## [1.3.2] - Build 6
### Corrigido
- Blindagem completa contra fechamento imediato no boot quando compilado sem `google-services.json` e proteção de `Canvas`/`RadialGradient` no Android 14–16.

---

## [1.3.1] - Build 5
### Corrigido
- Entrega de atualizações no F-Droid corrigida com APKs content-addressed (SHA-256), chave persistente do repositório, remoção de versões duplicadas e unificação do ícone oficial **Tron Data Disc**.

---

## [1.3.0] - Build 4
### Adicionado
- Detecção leve da palavra-chave **"Hey Jarvis"** via `AudioRecord` (PCM 16 kHz com VAD adaptativo) integrada à barra de standby e ao Foreground Service em segundo plano.

---

## [1.2.0] - Build 3
### Adicionado
- Verificação/solicitação de isenção da Otimização de Bateria (Doze) e tela dedicada de **Configurações de Voz (TTS)** com velocidade, tom e prévia em tempo real.

---

## [1.1.0] - Build 2
### Adicionado
- Foreground Service persistente com WakeLock seguro, visualização **Waveform** ao vivo, histórico local SQLite de comandos de voz e opção **Modo Local sem conta**.

---

## [1.0.0] - Build 1
### Adicionado
- Versão inicial do **A.O.Jarvis Android** com Gemini Cloud, Gemini Live, Ollama local via Wi-Fi, escuta contínua em segundo plano, controle do aparelho e atualizações via GitHub Releases e F-Droid.
