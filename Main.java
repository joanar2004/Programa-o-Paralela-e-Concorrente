import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

/**
 * Ficheiro Main.java
 *
 * Descrição:
 * Ponto de entrada do estudo comparativo de concorrência. Lê a configuração,
 * corre a simulação (Simulacao) e grava o resultado (ResultadoCsv).
 *
 * Dois modos de utilização:
 *  - SEM argumentos  -> menu interativo (usado pelo run.cmd). Resultado em resultados/manual.csv
 *  - COM argumentos  -> modo automático (usado pelo experiencias.cmd), sem perguntas. Exemplo:
 *      java -cp target\classes Main --robos=1000 --iteracoes=1 --threads=virtual --lock=sync
 *           --rep=3 --csv=resultados\experiencias.csv
 */
public class Main {

    public static void main(String[] args) {
        Simulacao.Config cfg = (args.length == 0) ? lerConfigInterativa() : lerConfigArgumentos(args);

        imprimirParametros(cfg);

        if (cfg.warmup()) {
            Simulacao.aquecer(cfg);
        }

        System.out.println("=== INÍCIO DO SIMULADOR EV3 ===");
        Simulacao.Resultado r = Simulacao.medir(cfg);

        imprimirResultados(r);
        ResultadoCsv.guardar(cfg, r);
    }

    // ==========================================================
    // IMPRESSÃO
    // ==========================================================

    private static void imprimirParametros(Simulacao.Config cfg) {
        // ==========================================================
        // OPÇÕES DEFINIDAS NO run.cmd (passadas à JVM antes do Main arrancar)
        // ==========================================================
        // [run.cmd] "Gravar JFR? (s/n)" -> -XX:StartFlightRecording=...
        List<String> argsJvm = ManagementFactory.getRuntimeMXBean().getInputArguments();
        boolean jfrAtivo = argsJvm.stream().anyMatch(a -> a.startsWith("-XX:StartFlightRecording"));
        // [run.cmd] "Mostrar pinning na consola? (s/n)" -> -Djdk.tracePinnedThreads=short (só JDK 21)
        String tracePinning = System.getProperty("jdk.tracePinnedThreads");

        System.out.println();
        System.out.println("=== PARÂMETROS ESCOLHIDOS ===");
        // [run.cmd] "Escolha a versao do JDK" -> define qual java.exe corre este programa
        System.out.println("Versão do Java:          " + System.getProperty("java.version"));
        System.out.println("Java home:               " + System.getProperty("java.home"));
        System.out.println("Número de robôs:         " + cfg.numRobos());
        System.out.println("Iterações por robô:      " + cfg.iteracoesPorRobo());
        System.out.println("Tipo de threads:         " + (cfg.usarVirtualThreads()
                ? "Threads virtuais"
                : "Threads de plataforma (pool fixa de " + Simulacao.tamanhoPool() + ")"));
        System.out.println("Mecanismo de bloqueio:   " + (cfg.usarReentrantLock() ? "ReentrantLock" : "synchronized"));
        System.out.println("Semente:                 " + cfg.semente());
        System.out.println("Warm-up:                 " + (cfg.warmup() ? "sim" : "não"));
        System.out.println("Repetição:               " + cfg.rep());
        System.out.println("Cores disponíveis:       " + Runtime.getRuntime().availableProcessors());
        System.out.println("Gravação JFR (ficheiro): " + (jfrAtivo ? "sim" : "não"));
        System.out.println("Pinning na consola:      " + (tracePinning != null ? "sim (" + tracePinning + ")" : "não"));
        System.out.println("-------------------------------------");
    }

    private static void imprimirResultados(Simulacao.Resultado r) {
        System.out.println("-------------------------------------");
        System.out.println(r.falhas() == 0 ? "=== TESTE CONCLUÍDO COM SUCESSO ==="
                : "=== TESTE CONCLUÍDO COM " + r.falhas() + " FALHAS ===");
        System.out.printf("Tempo total de execução: %.3f segundos%n", r.tempoSegundos());
        System.out.printf("Throughput estimado:     %.2f robôs/segundo%n", r.throughput());
        System.out.printf("Latência por robô (ms):  p50=%.0f  p95=%.0f  p99=%.0f  máx=%.0f%n",
                r.latP50(), r.latP95(), r.latP99(), r.latMax());
        System.out.printf("Pico de heap:            %.1f MB%n", r.heapPicoMb());
        System.out.println("Pico de threads de plataforma: " + r.threadsPlataformaPico());
        System.out.println("Eventos de pinning (JFR):      " + r.eventosPinning());
    }

    // ==========================================================
    // CONFIGURAÇÃO: MODO AUTOMÁTICO (argumentos, usado pelo experiencias.cmd)
    // ==========================================================

    private static Simulacao.Config lerConfigArgumentos(String[] args) {
        int robos = 100, iteracoes = 1, rep = 0;
        boolean virtual = true, reentrant = false, warmup = true;
        long semente = 42;
        Path csv = Path.of("resultados", "experiencias.csv");

        for (String arg : args) {
            String[] kv = arg.replaceFirst("^--", "").split("=", 2);
            if (kv.length != 2) {
                erroArgumentos("Argumento inválido: " + arg);
            }
            String v = kv[1];
            switch (kv[0]) {
            case "robos" -> robos = Integer.parseInt(v);
            case "iteracoes" -> iteracoes = Integer.parseInt(v);
            case "threads" -> virtual = escolha(v, "virtual", "platform");
            case "lock" -> reentrant = escolha(v, "reentrant", "sync");
            case "semente" -> semente = Long.parseLong(v);
            case "warmup" -> warmup = escolha(v, "sim", "nao");
            case "rep" -> rep = Integer.parseInt(v);
            case "csv" -> csv = Path.of(v);
            default -> erroArgumentos("Argumento desconhecido: " + kv[0]);
            }
        }
        if (robos <= 0 || iteracoes <= 0) {
            erroArgumentos("--robos e --iteracoes têm de ser positivos");
        }
        return new Simulacao.Config(robos, iteracoes, virtual, reentrant, semente, warmup, rep, csv);
    }

    /** Devolve true para o valor 'sim', false para o valor 'nao'; erro para outro valor. */
    private static boolean escolha(String valor, String sim, String nao) {
        if (valor.equals(sim)) {
            return true;
        }
        if (valor.equals(nao)) {
            return false;
        }
        erroArgumentos("Valor inválido '" + valor + "' (esperado " + sim + " ou " + nao + ")");
        return false;
    }

    private static void erroArgumentos(String mensagem) {
        System.err.println(mensagem);
        System.err.println("Uso: java -cp target\\classes Main --robos=N --iteracoes=N "
                + "--threads=virtual|platform --lock=sync|reentrant [--semente=42] [--warmup=sim|nao] "
                + "[--rep=N] [--csv=caminho]");
        System.exit(2);
    }

    // ==========================================================
    // CONFIGURAÇÃO: MODO INTERATIVO (menu, usado pelo run.cmd)
    // ==========================================================

    private static Simulacao.Config lerConfigInterativa() {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=== CONFIGURAÇÃO DO SIMULADOR ===");
        int numRobos = lerInteiroPositivo(scanner, "Número de robôs: ");
        int iteracoesPorRobo = lerInteiroPositivo(scanner, "Iterações por robô: ");
        boolean usarVirtualThreads = escolherOpcao(
                scanner,
                "Tipo de threads",
                "Threads virtuais",
                "Threads de plataforma");
        boolean usarReentrantLock = escolherOpcao(
                scanner,
                "Mecanismo de sincronização",
                "ReentrantLock",
                "synchronized");
        boolean warmup = escolherOpcao(
                scanner,
                "Fazer warm-up antes de medir (até 100 robôs, resultado descartado)",
                "Sim",
                "Não");

        // Execuções manuais: semente 42, guardadas à parte das experiências
        return new Simulacao.Config(numRobos, iteracoesPorRobo, usarVirtualThreads, usarReentrantLock,
                42, warmup, 0, Path.of("resultados", "manual.csv"));
    }

    private static int lerInteiroPositivo(Scanner scanner, String mensagem) {
        while (true) {
            System.out.print(mensagem);
            String resposta = scanner.nextLine().trim();
            try {
                int valor = Integer.parseInt(resposta);
                if (valor > 0) {
                    return valor;
                }
            } catch (NumberFormatException e) {
                // cai na mensagem abaixo
            }
            System.out.println("Introduza um número inteiro positivo.");
        }
    }

    private static boolean escolherOpcao(
            Scanner scanner,
            String pergunta,
            String primeiraOpcao,
            String segundaOpcao) {
        while (true) {
            System.out.println(pergunta + ":");
            System.out.println("1 - " + primeiraOpcao);
            System.out.println("2 - " + segundaOpcao);
            System.out.print("Opção: ");
            String resposta = scanner.nextLine().trim();
            if ("1".equals(resposta)) {
                return true;
            }
            if ("2".equals(resposta)) {
                return false;
            }
            System.out.println("Opção inválida. Escolha 1 ou 2.");
        }
    }
}