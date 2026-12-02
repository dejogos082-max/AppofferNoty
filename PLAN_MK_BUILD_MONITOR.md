# MK Build Monitor — Plano consolidado

> Escopo exclusivo do aplicativo Android **MK Build Monitor**. Não modificar o App Offer principal. Referência para desenvolvimento e sincronização com Google AI Studio.

## Objetivo
Aplicativo Android premium para monitorar builds do GitHub Actions, detectar novas versões, notificar de forma confiável, mostrar progresso de compilação com baixa latência, baixar APKs em segundo plano e manter biblioteca local para instalar versões antigas/rollback.

## Estado previamente registrado
A branch `feat/build-monitor-enhancements` já registra ícone/adaptive icon, cabeçalho/cartões estilizados, aura animada, progress bar luminosa, botões com bordas/ripple, download persistente com progresso/cancelamento/conclusão, cache local, instalação de versões salvas e verificação periódica. Build histórico registrado como sucesso: [run 46817219078](https://github.com/dejogos082-max/AppofferNoty/actions/runs/46817219078), artefato `APK-Build-Monitor`. Isso não comprova QA físico nem as mudanças recentes.

## Requisitos consolidados

### Notificações
- Corrigir avisos que não chegam quando uma nova versão é publicada.
- Detectar builds concluídas e releases publicadas sem exigir abrir o app.
- Deduplicar por ID de build/release; separar notificação de build, release e download.
- Respeitar permissão/canais Android.

### Progresso real do GitHub Actions
- Refletir estados reais de execução, jobs e steps, sem percentual inventado.
- Atualizar com a menor latência viável via eventos/webhook seguro ou polling adaptativo.
- Mostrar queued/running, etapas disponíveis, validação, publicação, success/failure/cancelled.
- Atualizar tela e notificação dinâmica.
- Zero ms não é garantível; quando não houver percentual real, exibir etapa/estado indeterminado.

### Download e biblioteca local
- Download persistente em segundo plano, com notificação progressiva, porcentagem/tamanho/velocidade quando disponíveis.
- Cancelar, retomar/retry após falha e notificar conclusão só após arquivo salvo/validado.
- APK em cache oferece **Instalar**, não novo download.
- Biblioteca separada das builds recentes, com versão/commit/data/tamanho, instalar versão antiga/rollback, excluir cache e mostrar espaço ocupado.
- Instalação via mecanismo seguro (ex. FileProvider); confirmação Android permanece necessária.

### Interface premium
- Corrigir safe area para status/navigation bars e recortes.
- Reformular layout, cabeçalho, seções, tipografia, espaçamento, cartões, bordas e botões.
- Ícone de alta qualidade/adaptive icon.
- Fundo de aura/esfera azul em gradiente animado, inspirado em luz fluida sem copiar identidade de terceiros.
- Botões com animações/feedback/ripple refinados.
- Progress bar de download/compilação com gradiente e aura ligada ao progresso real.
- Transições, loading, erro e sucesso animados; usar tecnologia nativa compatível com stack atual.
- APK maior é aceitável quando justificado; priorizar fluidez, acessibilidade e bateria.

## Ordem de execução
1. Inspecionar stack/arquivos atuais.
2. Corrigir detecção e entrega de notificações.
3. Implementar status real de jobs/steps e atualização de notificação.
4. Validar download persistente, progresso, cancelamento/retry e integridade.
5. Refinar cache, biblioteca, instalação, rollback e exclusão.
6. Redesign premium, safe area, ícone e animações.
7. Atualizar contexto/changelog.
8. CI e QA em dispositivo; documentar resultados reais.

## Progresso registrado — 2026-12-02
- [x] Plano consolidado salvo nesta branch.
- [x] Primeira alteração em `BuildNotificationWorker.kt`: consulta builds concluídas e releases publicadas, mantém IDs separados para deduplicação e define timeouts HTTP. Commit: `f8f4eb3028c92c62d7350e03717616afcb08b8a9`.
- [x] Atualizados `AI_CONTEXT_MK_BUILD_MONITOR.md` e `AI_CHANGELOG_MK_BUILD_MONITOR.md`.
- [ ] Confirmar CI do commit e corrigir eventual falha.
- [ ] Testar notificações em aparelho.
- [ ] Implementar fonte de eventos segura para progresso de build com baixa latência.
- [ ] Executar restante do QA.

## QA obrigatório
- [ ] Notificação de nova build/release chega sem abrir app e não duplica.
- [ ] Progresso reflete estados reais do GitHub Actions.
- [ ] Notificação de build atualiza durante execução.
- [ ] Download em segundo plano, barra, cancelamento e retry.
- [ ] APK em cache oferece instalação direta.
- [ ] Rollback e exclusão do cache funcionam.
- [ ] Safe area correta em telas com recortes.
- [ ] Animações fluidas sem consumo anormal.
- [ ] CI gera/publica APK e teste em dispositivo é concluído.

## Limitações e segurança
- WorkManager/Android podem atrasar tarefas por bateria, rede, fabricante ou restrições; “tempo real” significa menor latência viável, não 0 ms.
- Notificações dependem de permissão; Force Stop pode suspender tarefas até reabrir o app.
- Não embutir token pessoal do GitHub no APK; webhooks/dados privados precisam de backend e secrets.
- Não inventar percentuais que a API não fornece.

## Escopo de código e release
- Alterar somente `BuildMonitor/` e `.github/workflows/build-monitor.yml`, salvo necessidade técnica documentada.
- **Não modificar App Offer principal**, seus recursos ou workflow de produção.
- Trabalhar em `feat/build-monitor-enhancements`; não fazer merge em `main` sem autorização.
- Distinguir requisitos planejados, código alterado, CI aprovado e teste em dispositivo.
