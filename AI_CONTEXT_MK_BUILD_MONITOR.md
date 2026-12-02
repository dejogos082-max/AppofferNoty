# Contexto para IA — MK Build Monitor

Leia este arquivo antes de editar o projeto. O projeto contém mais de um aplicativo; o escopo deste trabalho é apenas o monitor Android.

## Identificação e limites

- Repositório: `dejogos082-max/AppofferNoty`
- Branch de trabalho: `feat/build-monitor-enhancements`
- App a editar: **MK Build Monitor** (APK Build Monitor), localizado em `BuildMonitor/`.
- O repositório também contém o aplicativo **App Offer**. Ele é o projeto monitorado, não o alvo das mudanças do monitor.
- Não altere App Offer, seus recursos, nem seu workflow Android para atender a este escopo.
- Não faça merge para `main` sem pedido explícito.

## O que já foi feito

Consulte `PLAN_MK_BUILD_MONITOR.md` para o inventário e checklist completos.

Em resumo: ícone adaptativo próprio; interface com cabeçalho/cartões aprimorados; esfera de fundo animada azul/ciano/violeta; barra de download com aura luminosa; botões com borda/ripple; download persistente com WorkManager e notificação de progresso/cancelamento/conclusão; cache local de APKs e instalação de versões já salvas; consulta das builds concluídas do workflow Android correto; verificação periódica e controle de concorrência do CI.

Arquivos principais adicionados/alterados incluem:
- `BuildMonitor/app/src/main/java/.../MainActivity.kt`
- `BuildMonitor/app/src/main/java/.../ApkDownloadWorker.kt`
- `BuildMonitor/app/src/main/java/.../CancelApkDownloadReceiver.kt`
- `BuildMonitor/app/src/main/java/.../AuraBackgroundDrawable.kt`
- `BuildMonitor/app/src/main/java/.../AuraProgressDrawable.kt`
- `BuildMonitor/app/src/main/res/drawable/ic_build_monitor_*.xml`
- `BuildMonitor/app/src/main/res/mipmap-anydpi-v26/ic_launcher*.xml`
- Manifest e dependências/configuração do módulo Android
- `.github/workflows/build-monitor.yml` (workflow do próprio monitor)

Use busca/listagem no branch para confirmar caminhos e conteúdo atuais antes de editar; não assuma que os exemplos de caminhos acima cobrem todos os arquivos.

## Build validada

- Run: [46817219078](https://github.com/dejogos082-max/AppofferNoty/actions/runs/46817219078)
- Resultado: sucesso
- Commit: `22be60b4e4c1b42cad9ada10d56cc121609d8dd7`
- Artefato: `APK-Build-Monitor`

O CI passou e publicou APK. Testes em aparelho ainda devem ser realizados conforme o checklist do plano.

## Regras técnicas e UX

- Download deve ser executado por tarefa persistente/foreground worker, não por uma coroutine vinculada à Activity.
- Manter notificação de progresso com ação de cancelar e notificação final de sucesso/erro.
- Tratar interrupção de rede, retry e arquivo temporário `.part`; evitar deixar APK parcial como versão válida.
- APK já presente no cache deve abrir o instalador local diretamente.
- Instalação Android sempre depende da confirmação do usuário e das permissões do sistema.
- Notificações precisam tratar a permissão Android 13+.
- A esfera é um fundo animado; a aura brilhante solicitada deve permanecer na barra de progresso, não em todos os botões.
- O Android pode atrasar WorkManager e restringir execução em economia de bateria/força-parada; não prometer execução absolutamente ininterrupta nem polling em tempo real.

## Fluxo recomendado para qualquer nova tarefa

1. Confirmar branch e ler o estado atual dos arquivos.
2. Fazer mudanças somente dentro do escopo do monitor.
3. Compilar/testar; não declarar concluído apenas porque os arquivos foram alterados.
4. Conferir logs de falha se o CI quebrar e corrigir antes de entregar.
5. Atualizar `PLAN_MK_BUILD_MONITOR.md` e `AI_CHANGELOG_MK_BUILD_MONITOR.md`.
6. Entregar o link do run e do artefato somente quando estiverem confirmados.

## Instrução para Google AI Studio

Ao importar/sincronizar o projeto, leia este arquivo e o plano. Compare os arquivos locais do AI Studio com a branch indicada. Se os arquivos do AI Studio estiverem desatualizados, atualize-os a partir do repositório antes de propor novas alterações. Não recrie funcionalidades já implementadas e não sobrescreva a branch com uma cópia antiga do projeto.
