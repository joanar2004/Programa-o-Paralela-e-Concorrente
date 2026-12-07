# Alterações face ao TP1 (FSO, LEIM 2024/25, grupo 11)

Lista de tudo o que foi alterado no simulador para este estudo. Serve de base às secções
"System under study", "Measurements" e "Experimental setup" do paper.

## 1. Versão headless
- Removida a GUI (`GUI_TP1.java`) e a classe `MyRobotEV3`.
- Cada robô corre como uma tarefa num `ExecutorService` (em vez das threads `Vaguear`, `Evitar`
  e `Fugir` controladas pela GUI). Cada tarefa executa N iterações de
  `metodoVaguear()` → `metodoEvitar()` → `metodoFugir()`.
- As classes `Vaguear`, `Evitar` e `Fugir` (subclasses de `Thread`) foram removidas: o novo modelo é uma tarefa por robô.

## 2. Mecanismo de bloqueio configurável (`RobotEV3.executarComBloqueio`)
- `synchronized (this)` ou `ReentrantLock` (escolhido em `Dados.setUseReentrantLock`).
- O lock é por robô (cada robô tem o seu `RobotEV3`): não há contenção entre robôs.
  O efeito medido é o pinning por bloquear (sleep) dentro do monitor, não a contenção.

## 3. Modelo de threads configurável (`Main`)
- `Executors.newVirtualThreadPerTaskExecutor()` (uma virtual thread por robô), ou
- `Executors.newFixedThreadPool(2 × cores)` (threads de plataforma).

## 4. Tempos de bloqueio
- Mantidos os do simulador original (≈0,25–1,75 s por ação), como combinado com o professor.
- Desvio ao proposal: o fator "blocking time 1/10/100 ms" foi retirado.

## 5. Semente fixa (reprodutibilidade)
- `Dados`: novo campo `semente` (+ getter/setter).
- `RobotEV3`: `new Random()` → `new Random(dados.getSemente())`.
- `RobotEV3Simulado`: `Math.random()` (gerador global partilhado) → `Random` próprio com semente
  `semente × 31 + 7`, usado nos sensores de toque e ultrassom.
- `Main`: o robô k recebe a semente `42 + k` → a mesma carga de trabalho em todas as configurações.

## 6. Métricas (`Simulacao` e `ResultadoCsv`, uma linha por execução no CSV)
- Tempo total e throughput (`System.nanoTime`).
- Latência por robô = início da execução → fim do robô; p50, p95, p99, máximo (nearest rank).
- Pico de heap (soma dos picos dos memory pools de heap; aproximação por excesso).
- Pico de threads de plataforma (`ThreadMXBean`).
- Eventos `jdk.VirtualThreadPinned` contados em processo com `jdk.jfr.consumer.RecordingStream`
  (limiar 0 ms).

## 7. Protocolo de execução
- Warm-up opcional: até 100 robôs × 1 iteração, resultado descartado; picos e contagem de
  pinning repostos depois do warm-up.
- Modo interativo (sem argumentos, `run.cmd`) e modo automático por argumentos (`experiencias.cmd`).
- Código compilado uma vez com `javac --release 21`; os mesmos `.class` correm no JDK 21.0.12 e
  no JDK 25.0.5.1 (ambos Oracle HotSpot). Uma JVM nova por execução.
- Grelha: N ∈ {100, 1000, 10000} × JDK {21, 25} × threads {virtual, platform} ×
  lock {sync, reentrant}, 1 iteração por robô, 10 repetições; repetição no ciclo exterior.

## 8. Organização do código
- `Main`: lê a configuração (menu ou argumentos) e mostra os resultados.
- `Simulacao`: corre os robôs, faz o warm-up e mede as métricas.
- `ResultadoCsv`: grava cada execução no CSV.
- `analise.py`: estatística (Mann–Whitney U, Cliff's δ, Holm) e figuras.
