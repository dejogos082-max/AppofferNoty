# MK Build Monitor — Plano consolidado

> Escopo exclusivo do aplicativo Android **MK Build Monitor**. Não modificar o App Offer principal. Referência para desenvolvimento e sincronização com Google AI Studio.

## Objetivo
Aplicativo Android premium para monitorar builds do GitHub Actions, detectar novas versões, notificar de forma confiável, mostrar progresso de compilação com baixa latência, baixar APKs em segundo plano e manter uma biblioteca local para instalar versões antigas/rollback.

## Estado previamente registrado
A branch `feat/build-monitor-enhancements` já registra ícone/adaptive icon, cabeçalho/cartões estilizados, aura de gradiente animada, progress bar de download com gradiente/brilho (a aura é na barra, não nos botões), botões com bordas/ripple, download persistente com progresso/cancelamento/conclusão, cache local por versão, consulta de builds relevantes e verificação periódica via WorkManager. O build anterior registrado como sucesso foi [run 46817219078](https://github.com/dejogos082-max/AppofferNoty/actions/runs/46817219078), artefato `APK-Build-Monitor`. Isso não substitui QA funcional em aparelho.

## Requisitos consolidados

### Notificações de build e nova versão
- Corrigir notificações que atualmente não chegam ao detectar nova versão.
- Detectar novas builds assim que possível, sem exigir abrir o app.
- Evitar notificações duplicadas para a mesma execução/versão.
- Separar aviso de nova build, progresso de download e conclusão de download.
- Respeitar permissões e canais de notificação do Android.

### Progresso real do GitHub Actions
- Mostrar estado real da execução, jobs e steps; não criar porcentagens fictícias.
- Atualizar em tempo real ou com a menor latência prática, usando estratégia eficiente (evento/webhook intermediado ou polling adaptativo, conforme infraestrutura).
- Mostrar etapas/estados disponíveis: aguardando, execução, checkout, build, validação, publicação, sucesso, falha ou cancelamento.
- Atualizar tela e notificação dinâmica/persistente.
- Se a API não fornecer porcentagem exata, exibir etapa e estado indeterminado.
- Zero milissegundos não é garantível; otimizar latência e confiabilidade.

### Download persistente
- Continuar em segundo plano ao sair da tela/fechar a interface.
- Notificação com barra, porcentagem, bytes baixados/total e velocidade quando disponível.
- Cancelar, retomar ou tentar novamente após falha/interrupção.
- Notificar conclusão somente após arquivo salvo e validado.
- Reutilizar APK já baixado, sem download repetido.

### Biblioteca local / rollback
- Versão em cache deve mostrar **Instalar**, não **Baixar e instalar**.
- Separar versões salvas das builds recentes; biblioteca preferencialmente abaixo da lista recente.
- Mostrar versão/commit, data, tamanho e status.
- Instalar versão anterior para rollback.
- Excluir APK do cache e informar espaço ocupado/liberado.
- Usar instalador Android seguro (ex. FileProvider); instalação pode exigir confirmação do sistema, sem prometer instalação silenciosa.

### Safe area e redesign premium
- Corrigir safe area para status bar, navegação e recortes de tela.
- Substituir aparência padrão/antiga por interface premium, organizada em seções.
- Redesenhar cabeçalho, hierarquia, tipografia, espaçamento, cartões, bordas e botões.
- Botões animados com feedback, ripple e transições refinadas.
- Ícone de alta qualidade e adaptive icon.
- Fundo com aura/esfera azul em gradiente animado, inspirado em luz fluida, sem copiar identidade de terceiros.
- Progress bar de download/compilação com gradiente, brilho/aura e animação vinculada ao progresso real.
- Animações modernas para transições, carregamento, erro e sucesso; usar APIs adequadas à stack existente (Compose Animation se for Compose, ou equivalente nativo).
- Priorizar fluidez, acessibilidade, bateria e opção/redução de movimento; APK maior é aceitável quando justificado, sem dependências inúteis.

## Ordem de implementação
1. Inspecionar código e stack atual da branch, confirmar arquivos/estado real.
2. Auditar e corrigir detecção e entrega de notificações de nova build.
3. Implementar status real dos jobs/steps e atualização da notificação com baixa latência.
4. Validar download persistente, progresso, cancelamento/retry e integridade do APK.
5. Corrigir UX de APK em cache, biblioteca local, instalação, rollback e exclusão.
6. Refinar safe area, ícone, layout premium e animações.
7. Atualizar contexto/changelog para IA conforme mudanças reais.
8. Executar CI, validar artefato e testar em dispositivo; registrar o que foi realmente testado.

## QA obrigatório
- [ ] Notificação de nova build chega sem abrir o app e não duplica.
- [ ] Progresso de compilação reflete estados reais do GitHub Actions.
- [ ] Notificação de build atualiza durante execução.
- [ ] Download continua em segundo plano, com barra, cancelamento e retry.
- [ ] APK em cache oferece instalação direta.
- [ ] Instalação de versão antiga e exclusão do cache funcionam.
- [ ] Safe area correta em telas com recorte e barras do sistema.
- [ ] Animações fluem sem travamento/consumo anormal.
- [ ] CI gera e publica APK; teste em aparelho separado do sucesso do CI.

## Limitações e segurança
- WorkManager/Android podem atrasar tarefas por bateria, rede, fabricante ou restrições do sistema; “tempo real” é a menor latência viável, não garantia de 0 ms.
- Notificações dependem de permissão; Force Stop pode suspender tarefas até reabrir o app.
- Não embutir token pessoal do GitHub no APK. Dados privados/webhooks devem usar backend e secrets.
- Nunca inventar percentuais que a API não fornece.

## Escopo de código e release
- Alterar somente `BuildMonitor/` e workflow próprio `.github/workflows/build-monitor.yml`, salvo necessidade técnica documentada.
- **Não modificar App Offer principal**, seus recursos ou workflow de produção.
- Trabalhar na branch `feat/build-monitor-enhancements`; não fazer merge em `main` sem autorização.
- Atualizar este plano/contexto conforme implementação real.
- Distinguir requisitos planejados, código alterado, CI aprovado e teste em dispositivo.
