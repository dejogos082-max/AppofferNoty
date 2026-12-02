# Contexto para IA — MK Build Monitor

Leia este arquivo antes de editar. O repositório contém mais de um aplicativo; o escopo é apenas o monitor Android.

## Identificação e limites
- Repositório: `dejogos082-max/AppofferNoty`
- Branch: `feat/build-monitor-enhancements`
- App-alvo: **MK Build Monitor**, em `BuildMonitor/`.
- App Offer é o projeto monitorado, não o alvo das alterações.
- Não modificar App Offer, seus recursos ou seu workflow de produção.
- Não fazer merge em `main` sem autorização explícita.

## Estado atual
Leia `PLAN_MK_BUILD_MONITOR.md` para o plano consolidado, sequência e QA.

Já há interface com cabeçalho/cartões, ícone adaptativo, aura animada, progress bar luminosa, download persistente, cache local de APKs, instalação de versões salvas e verificação periódica. O build histórico registrado como sucesso é run [46817219078](https://github.com/dejogos082-max/AppofferNoty/actions/runs/46817219078), commit `22be60b4e4c1b42cad9ada10d56cc121609d8dd7`; isso não prova o funcionamento de todas as notificações nem QA físico.

## Alteração iniciada nesta rodada
- Atualizado `BuildNotificationWorker.kt` para consultar builds concluídas e releases publicadas.
- IDs de build e release são guardados separadamente para deduplicação.
- Chamadas HTTP têm timeouts explícitos.
- A primeira execução estabelece baseline para não notificar todo o histórico antigo.
- Commit de código: `f8f4eb3028c92c62d7350e03717616afcb08b8a9`.

## Limitação atual importante
O agendamento de `BuildNotificationWorker` continua sendo `PeriodicWorkRequest` com intervalo mínimo de 15 minutos. Isso não é tempo real e pode ser atrasado pelo Android. Para eventos de build quase instantâneos e progresso de jobs/steps, será preciso projetar uma integração por eventos/webhook com backend seguro ou outra arquitetura autorizada; não embutir token pessoal do GitHub no APK. O cliente Android não recebe webhook do GitHub diretamente.

## Arquivos principais
- `BuildMonitor/app/src/main/java/online/cysmk/buildmonitor/MainActivity.kt`
- `BuildMonitor/app/src/main/java/online/cysmk/buildmonitor/ApkDownloadWorker.kt`
- `BuildMonitor/app/src/main/java/online/cysmk/buildmonitor/BuildNotificationWorker.kt`
- `BuildMonitor/app/src/main/java/online/cysmk/buildmonitor/AuraBackgroundDrawable.kt`
- `BuildMonitor/app/src/main/java/online/cysmk/buildmonitor/AuraProgressDrawable.kt`
- `.github/workflows/build-monitor.yml` — CI do próprio monitor, disparado por alterações em `BuildMonitor/**`.

Confirme caminhos e conteúdo atuais antes de editar.

## Regras técnicas
- Download deve permanecer em worker/tarefa persistente, não ligado à Activity.
- Notificação de download precisa refletir progresso real, cancelamento/retry e conclusão após arquivo salvo/validado.
- APK em cache deve oferecer instalação local direta.
- Instalação depende da confirmação e permissões do Android.
- Tratar permissão de notificações Android 13+.
- Não prometer 0 ms nem execução absolutamente ininterrupta; WorkManager, bateria, rede e Force Stop afetam execução.
- Não inventar percentuais de compilação se a API não os fornece.
- Nunca incluir token pessoal do GitHub no APK.

## Próximos passos
1. Confirmar CI do commit `f8f4eb3` e corrigir eventual falha.
2. Testar notificações de release/build em dispositivo, incluindo permissão negada/concedida e deduplicação.
3. Projetar fonte de eventos segura para baixa latência e progresso de jobs/steps.
4. Seguir os itens de biblioteca/cache, safe area e redesign premium no plano.
5. Atualizar plano e changelog após cada mudança real.

## Instrução para Google AI Studio
Sincronize a branch antes de editar. Leia este contexto, `PLAN_MK_BUILD_MONITOR.md` e `AI_CHANGELOG_MK_BUILD_MONITOR.md`. Não recrie funcionalidades existentes, não sobrescreva a branch com cópia antiga e não altere App Offer.
