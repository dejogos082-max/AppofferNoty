# Registro de alterações — MK Build Monitor

Registro para agentes de IA. Consulte também `PLAN_MK_BUILD_MONITOR.md` e `AI_CONTEXT_MK_BUILD_MONITOR.md`.

## 2026-12-02 — Plano consolidado e correção inicial de notificações

### Plano
- Consolidados requisitos de notificações confiáveis de builds e releases.
- Adicionado objetivo de progresso real dos jobs/steps do GitHub Actions com menor latência possível.
- Incluídos download persistente com progresso notificável, cancelamento/retry, biblioteca local, instalação/rollback e exclusão de cache.
- Reunidos safe area, redesign premium, ícone, aura de fundo, botões animados e progress bar com aura.
- Definida ordem de execução, QA e restrições de escopo.

### Código alterado
- `BuildNotificationWorker.kt` agora consulta builds concluídas e releases publicadas.
- Deduplicação independente por ID de build e ID de release.
- Timeouts HTTP explícitos.
- Baseline inicial para evitar notificações retroativas de todo o histórico.
- Commit: `f8f4eb3028c92c62d7350e03717616afcb08b8a9`.

### Limitações / ainda não validado
- CI deste commit e testes no aparelho ainda precisam ser confirmados.
- O worker permanece agendado periodicamente pelo WorkManager (mínimo de 15 min); não é push em tempo real.
- Progresso de compilação em tempo real exige fonte de eventos segura/backend; não colocar token pessoal do GitHub no APK.
- Notificações dependem de permissão Android e podem ser atrasadas por políticas do sistema.

## 2026-12-02 — Histórico anterior

### Interface
- Ícone adaptativo dedicado.
- Cabeçalho/cartões com estilo refinado e cores azul/ciano/violeta.
- Fundo animado com esfera/aura gradiente.
- Barra de progresso de download com brilho no preenchimento.
- Botões com bordas e efeito ripple, sem aura própria.

### Download e versões
- Download por tarefa persistente com WorkManager/foreground worker.
- Notificação de progresso com ação de cancelar e aviso ao concluir.
- Cache de APK por tag/versão e fluxo de instalação local de arquivo já salvo.
- Biblioteca/rollback/exclusão de cache: conferir comportamento real e testar antes de declarar QA completo.

### CI previamente validado
- Run 46817219078: sucesso.
- Commit validado: 22be60b4e4c1b42cad9ada10d56cc121609d8dd7.
- Artefato: `APK-Build-Monitor`.
- Testes físicos continuam necessários.

### Escopo
Tudo direcionado ao MK Build Monitor. Não modificar App Offer principal ou seu workflow de produção sem pedido explícito.
