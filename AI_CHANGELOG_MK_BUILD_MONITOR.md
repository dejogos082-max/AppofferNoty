# Registro de alterações — MK Build Monitor

Este registro é destinado a agentes de IA para recuperar rapidamente o histórico funcional sem depender do contexto da conversa.

## 2026-12-02 — Melhorias de interface, download e monitoramento

### Interface
- Ícone adaptativo dedicado.
- Cabeçalho/cartões com estilo refinado e cores azul/ciano/violeta.
- Fundo animado com esfera/aura gradiente.
- Barra de progresso de download com brilho no preenchimento.
- Botões com bordas e efeito ripple, sem aura própria.

### Download e versões
- Download migrado para tarefa persistente com WorkManager/foreground worker.
- Notificação contínua com progresso e ação de cancelar; aviso ao concluir.
- Cache de APK por tag/versão e fluxo de instalação direta para arquivo já salvo.
- Preparada experiência de biblioteca de versões salvas/rollback; verificar implementação atual e testar no dispositivo antes de afirmar todos os casos de uso funcionam perfeitamente.

### Monitoramento/CI
- Consulta direcionada a execuções concluídas do workflow Android do App Offer.
- Agendamento periódico com WorkManager.
- Concurrency no workflow de CI do MK Build Monitor para evitar builds redundantes.

### Validação
- GitHub Actions run 46817219078: sucesso.
- Commit validado: 22be60b4e4c1b42cad9ada10d56cc121609d8dd7.
- Artefato publicado: APK-Build-Monitor.
- Testes em dispositivo físico continuam sendo etapa de QA.

### Cuidado com escopo
Alterações feitas para MK Build Monitor. Não modificar o app App Offer principal nem seu workflow de compilação Android, exceto se o usuário pedir explicitamente.
