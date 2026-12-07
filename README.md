# RobotVirtual — Does Monitor Pinning Limit Virtual Thread Scalability?

Study for *Programação Paralela e Concorrente* (MEI, FCUL, 2026/27): a headless simulator of LEGO EV3 robots
used to measure how monitor pinning affects Java virtual threads on **JDK 21** and **JDK 25**.

## Requirements

- Oracle JDK 21.0.12 and Oracle JDK 25.0.5.1 (paths set at the top of the `.cmd` scripts)
- Windows (the scripts are `.cmd`)
- Python 3 with `pandas`, `scipy` and `matplotlib` (only for the analysis)

## How to reproduce the results

```powershell
.\experiencias.cmd              # full grid: 24 configurations x 10 runs (~10 h) -> resultados\experiencias.csv
python analise.py               # statistics and figures                       -> resultados\analise\
```

Pilot run (about 15 min): `.\experiencias.cmd 2 "100 1000"`.

## Single runs (testing / demos)

```powershell
.\run.cmd
```

Asks for the JDK, optional JFR recording, optional console pinning trace (JDK 21 only) and then the simulation
parameters (robots, iterations, thread model, lock, warm-up). Results go to `resultados\manual.csv`
(not used in the analysis).

## Project structure

| Path | Content |
|---|---|
| `Main.java` | entry point: interactive menu or command-line arguments |
| `Simulacao.java` | runs the robots on the chosen executor and measures time, latency, heap, threads and pinning events (JFR `RecordingStream`) |
| `ResultadoCsv.java` | appends one line per run to a CSV file |
| `RobotEV3.java` | robot behaviours (Vaguear, Evitar, Fugir); `executarComBloqueio` uses `synchronized` or `ReentrantLock` |
| `RobotEV3Simulado.java`, `IRobotEV3.java`, `Dados.java` | simulated robot (movements = `Thread.sleep`) and shared data (lock choice, seed) |
| `run.cmd` | one interactive run |
| `experiencias.cmd` | the full experiment grid |
| `analise.py` | Mann–Whitney U, Cliff's delta, Holm correction and figures |
| `resultados/experiencias.csv` | raw data of the 240 runs used in the report |
| `resultados/experiencias.log` | full console output of those runs |
| `resultados/piloto.csv` | pilot (2 repetitions), used only to choose the number of repetitions |
| `resultados/analise/` | `resumo.csv`, `testes.csv`, `fig_tempo.pdf`, `fig_latencia.pdf` |
| `ALTERACOES.md` | list of changes made to the original FSO project (TP1) |

## Use of AI tools

An AI assistant (Claude) was used to help fix errors in the previous code, to write the measurement and analysis
scripts, and to help draft and revise the report. All design decisions, experiments and results were checked by
the author.
