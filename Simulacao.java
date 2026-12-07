import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.ThreadMXBean;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import jdk.jfr.consumer.RecordingStream;

/**
 * Ficheiro: Simulacao.java
 *
 * Descrição:
 * Lança os robôs no executor escolhido (virtual threads ou pool de threads de plataforma)
 * e mede as métricas da execução: tempo total, throughput, latência por robô,
 * pico de heap, pico de threads de plataforma e eventos de pinning (JFR).
 */
public class Simulacao {

    /** Configuração de uma execução. */
    public record Config(int numRobos, int iteracoesPorRobo, boolean usarVirtualThreads,
                         boolean usarReentrantLock, long semente, boolean warmup, int rep, Path csv) {
    }

    /** Resultado de uma execução. */
    public record Resultado(double tempoSegundos, double throughput, double latP50, double latP95,
                            double latP99, double latMax, double heapPicoMb, int threadsPlataformaPico,
                            long eventosPinning, int falhas) {
    }

    /** Tamanho da pool de threads de plataforma: 2 × número de cores. */
    public static int tamanhoPool() {
        return Runtime.getRuntime().availableProcessors() * 2;
    }

    /**
     * Warm-up: uma ronda curta (até 100 robôs, 1 iteração) com a mesma configuração,
     * cujo resultado é descartado. Aquece o JIT e cria as carrier threads / threads da pool
     * antes da medição. Usa outras sementes para não repetir o trabalho medido.
     */
    public static void aquecer(Config cfg) {
        int robos = Math.min(cfg.numRobos(), 100);
        System.out.println("Warm-up (" + robos + " robôs, 1 iteração, resultado descartado)...");
        executarRobos(robos, 1, cfg.usarVirtualThreads(), cfg.usarReentrantLock(),
                cfg.semente() + 1_000_000, System.nanoTime(), new long[robos]);
    }

    /**
     * Executa a simulação medida: arranca a contagem de eventos de pinning (JFR em memória),
     * repõe os picos de memória/threads, corre os robôs e calcula as métricas.
     */
    public static Resultado medir(Config cfg) {
        // Contagem de eventos jdk.VirtualThreadPinned em tempo real, sem ficheiro.
        // Limiar 0 ms: conta todos os eventos de pinning, por mais curtos que sejam.
        AtomicLong eventosPinning = new AtomicLong();
        RecordingStream rs = new RecordingStream();
        rs.enable("jdk.VirtualThreadPinned").withThreshold(Duration.ZERO);
        rs.onEvent("jdk.VirtualThreadPinned", e -> eventosPinning.incrementAndGet());
        rs.startAsync();

        // Repor os picos para medir só esta execução (sem o warm-up)
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.isValid()) {
                pool.resetPeakUsage();
            }
        }
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        threads.resetPeakThreadCount();

        long[] latenciasNs = new long[cfg.numRobos()];
        long tempoInicio = System.nanoTime();
        int falhas = executarRobos(cfg.numRobos(), cfg.iteracoesPorRobo(), cfg.usarVirtualThreads(),
                cfg.usarReentrantLock(), cfg.semente(), tempoInicio, latenciasNs);
        long tempoFim = System.nanoTime();

        // stop() espera que todos os eventos já gravados sejam consumidos
        rs.stop();
        rs.close();

        // Pico de heap: soma dos picos de cada zona do heap (aproximação por excesso)
        long heapPico = 0;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.isValid()) {
                heapPico += pool.getPeakUsage().getUsed();
            }
        }

        double tempoSegundos = (tempoFim - tempoInicio) / 1_000_000_000.0;
        Arrays.sort(latenciasNs);
        return new Resultado(
                tempoSegundos,
                cfg.numRobos() / tempoSegundos,
                percentilMs(latenciasNs, 50),
                percentilMs(latenciasNs, 95),
                percentilMs(latenciasNs, 99),
                latenciasNs[latenciasNs.length - 1] / 1_000_000.0,
                heapPico / (1024.0 * 1024.0),
                threads.getPeakThreadCount(),
                eventosPinning.get(),
                falhas);
    }

    /**
     * Lança os robôs no executor escolhido e espera que terminem.
     * Latência de um robô = desde o início da execução até esse robô terminar
     * (inclui o tempo em que esteve à espera de uma thread livre).
     *
     * @return número de robôs que terminaram com erro
     */
    private static int executarRobos(int numRobos, int iteracoes, boolean virtual, boolean reentrant,
                                     long semente, long tempoInicio, long[] latenciasNs) {
        // 1. Seleção do Executor de Threads
        ExecutorService executor = virtual
                ? Executors.newVirtualThreadPerTaskExecutor()    // uma nova Virtual Thread por robô
                : Executors.newFixedThreadPool(tamanhoPool());   // pool fixa de threads do SO

        List<Future<?>> tarefas = new ArrayList<>(numRobos);

        // 2. Criação e submissão dos robôs
        for (int i = 0; i < numRobos; i++) {
            final int roboId = i;
            tarefas.add(executor.submit(() -> {
                Dados dados = new Dados();
                dados.setNomeRobot("EV3_Robo_" + (roboId + 1));
                dados.setUseReentrantLock(reentrant);
                // Cada robô tem a sua semente: o robô k faz sempre os mesmos movimentos,
                // qualquer que seja o JDK, o tipo de threads ou o lock
                dados.setSeed(semente + roboId);

                RobotEV3 robot = new RobotEV3(dados);

                // Rotina de trabalho do robô (Vaguear / Evitar / Fugir)
                for (int it = 0; it < iteracoes; it++) {
                    robot.metodoVaguear();
                    robot.metodoEvitar();
                    robot.metodoFugir();
                }
                latenciasNs[roboId] = System.nanoTime() - tempoInicio;
            }));
        }

        // 3. Aguardar que todos os robôs terminem
        int falhas = 0;
        for (Future<?> tarefa : tarefas) {
            try {
                tarefa.get();
            } catch (Exception e) {
                falhas++;
                System.err.println("Erro na execução de uma thread de robô: " + e.getMessage());
            }
        }
        executor.shutdown();
        return falhas;
    }

    /** Percentil p (método "nearest rank") de um array ordenado de nanossegundos, em ms. */
    private static double percentilMs(long[] ordenado, double p) {
        int indice = (int) Math.ceil(p / 100.0 * ordenado.length) - 1;
        indice = Math.max(0, Math.min(indice, ordenado.length - 1));
        return ordenado[indice] / 1_000_000.0;
    }
}