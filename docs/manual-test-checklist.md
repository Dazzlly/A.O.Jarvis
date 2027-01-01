# Checklist manual de teste — A.O.Jarvis (aparelho do Lucas)

Segunda linha do DECIDIDO 6: o que emulador/CI não prova, valida aqui.
Marque versão testada (ex.: 1.15.0b), data e resultado. Bug achado:
botão **Reportar bug** em Configurações (print + texto + caminho da tela).

## Permissões (Central de Permissões)
- [ ] Runtime em lote pede e concede (microfone, câmera, localização, SMS, telefone, contatos, agenda, notificações)
- [ ] Acesso especial abre a tela certa do sistema (todos os arquivos, sobrepor, não perturbar, configurações do sistema, instalar apps, alarme exato, dados de uso)
- [ ] Leitura de notificações: ativar listener e Jarvis enxerga notificação nova
- [ ] Administrador do aparelho: ativar, bloquear tela pelo Jarvis, revogar depois
- [ ] Estado mostrado bate com o real (concedido/negado) após voltar da tela do sistema

## Ferramentas da IA
- [ ] Enviar SMS e ler SMS recentes
- [ ] Ligar para contato; ler registro de chamadas
- [ ] Localização atual; Wi-Fi ligado/desligado
- [ ] Tasker: acionar tarefa existente
- [ ] Shell/root (se houver): comando simples com timeout, sem travar

## Modelo offline (só no aparelho)
- [ ] Baixar modelo .task com progresso; pausar/retomar se cair a rede
- [ ] Carregar modelo e conversar em modo avião (offline de verdade)
- [ ] Modo "Offline em LAN pelo PC" continua selecionável
- [ ] Sem modelo baixado: mensagem honesta, sem fingir resposta

## Firebase opcional
- [ ] Desligado (padrão): app abre 100% local, sem login
- [ ] Ligar manualmente + reabrir: conta/sync voltam
- [ ] Desligar de novo: volta ao local sem perder dados

## Migração da versão antiga
- [ ] Exportar backup no app antigo / importar arquivo no novo (histórico, memórias, configurações)
- [ ] Com root: leitura direta do pacote antigo (ou mensagem honesta sem root)
- [ ] Segredos cifrados antigos: recadastrar (esperado)

## Report de bug
- [ ] Revisão mostra exatamente título/corpo/print antes de enviar
- [ ] Com token: issue criada no GitHub com tela, versão, Android e aparelho
- [ ] Sem token: página de nova issue pré-preenchida; print em Pictures/A.O.Jarvis
- [ ] Cancelar não envia nada

## Beta F-Droid
- [ ] Versão com "b" instala por cima da estável anterior (mesma chave)
- [ ] Confirmado o teste, estável sem "b" instala por cima da beta
