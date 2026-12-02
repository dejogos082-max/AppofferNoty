# MK Build Monitor — Plano de implementação

> Escopo exclusivo do aplicativo Android **MK Build Monitor** (APK Build Monitor). Este documento é o plano de referência para desenvolvimento e sincronização com o Google AI Studio.

## Objetivo

Monitorar as compilações Android do projeto App Offer no GitHub Actions, apresentar versões e artefatos de forma organizada e permitir baixar, guardar e instalar APKs anteriores.

## Implementado nesta branch

- [x] Ícone Android próprio com recursos de adaptive icon.
- [x] Cabeçalho e cartões com organização visual refinada, cores azul/ciano/violeta e bordas.
- [x] Fundo com esfera/aura animada em gradientes azul, ciano e violeta.
- [x] Barra de progresso de download com preenchimento em gradiente e brilho; o brilho é da barra, não dos botões.
- [x] Botões com bordas e ripple.
- [x] Download de APK em tarefa persistente via WorkManager/foreground worker, com progresso notificável, cancelamento e notificação de conclusão.
- [x] Cache local de APKs por versão/tag para permitir reinstalar sem baixar novamente.
- [x] Acompanhamento de builds concluídas do workflow Android do App Offer, evitando confundir o workflow de build do próprio monitor.
- [x] Agendamento periódico de verificação de builds via WorkManager.
- [x] Concurrency no workflow de CI do monitor para cancelar execuções redundantes.
- [x] Build de validação concluído com sucesso: GitHub Actions run [46817219078](https://github.com/dejogos082-max/AppofferNoty/actions/runs/46817219078), commit `22be60b4e4c1b42cad9ada10d56cc121609d8dd7`. Artefato `APK-Build-Monitor` publicado.

## Organização / comportamento esperado

1. **Builds recentes:** listar execuções Android concluídas relevantes e disponibilizar o APK.
2. **Download:** iniciar tarefa em segundo plano, mostrar porcentagem e progresso, permitir cancelar e avisar ao concluir.
3. **APK salvo:** se a versão já existir no cache, oferecer instalação local direta em vez de iniciar outro download.
4. **Versões salvas:** manter uma biblioteca separada das builds recentes, com opção de instalar/rollback e excluir arquivo do cache.
5. **Notificações:** diferenciar aviso de build disponível do aviso de download; usar mensagens discretas.
6. **Instalação:** abrir o instalador Android por FileProvider. O usuário confirma a instalação no Android; o app não instala silenciosamente.

## Verificações pendentes / QA no dispositivo

- [ ] Instalar o APK recém-gerado no Galaxy/Android e conferir inicialização e layout.
- [ ] Conferir animação da esfera e desempenho/bateria em uso prolongado.
- [ ] Testar download com app em segundo plano, tela bloqueada e rede interrompida.
- [ ] Confirmar notificação de progresso, cancelamento, retry e conclusão.
- [ ] Confirmar permissões de notificação (Android 13+) e de instalação de fontes desconhecidas quando aplicável.
- [ ] Confirmar que APK em cache aparece como versão salva e instala sem novo download.
- [ ] Testar excluir APK salvo e reinstalar uma versão anterior.
- [ ] Conferir consulta ao workflow correto e comportamento quando não há nova build.

## Limitações importantes

- WorkManager executa trabalho persistente, mas o Android pode adiar tarefas periódicas e restringir processos conforme bateria, rede e fabricante. Forçar **Parar** nas configurações pode interromper trabalho até o app ser aberto novamente.
- A verificação periódica não é instantânea; o intervalo configurado é aproximado e o sistema pode atrasá-lo.
- Notificações dependem da permissão do usuário.
- O sucesso do CI comprova compilação e publicação do artefato, não substitui os testes funcionais em aparelho.

## Regras para futuras alterações

- Modificar somente `BuildMonitor/` e o workflow próprio `.github/workflows/build-monitor.yml`, salvo pedido explícito em contrário.
- Não alterar o aplicativo App Offer principal nem seu workflow Android de produção para implementar funcionalidades do monitor.
- Preservar a branch `feat/build-monitor-enhancements`; não fazer merge em `main` sem autorização explícita.
- Atualizar este plano e o arquivo de contexto da IA quando houver mudança funcional relevante.
