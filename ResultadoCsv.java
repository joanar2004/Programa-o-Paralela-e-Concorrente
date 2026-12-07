import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Ficheiro: ResultadoCsv.java
 *
 * Descrição:
 * Grava o resultado de uma execução como uma linha num ficheiro CSV
 * (cria o ficheiro e o cabeçalho se ainda não existirem).
 * Estes ficheiros são os dados de entrada da análise estatística.
 */
public class ResultadoCsv {

    private static final String CABECALHO =
            "data,rep,java,threads,lock,robos,iteracoes,pool,cores,semente,warmup,"
            + "tempo_s,throughput,lat_p50_ms,lat_p95_ms,lat_p99_ms,lat_max_ms,"
            + "heap_pico_mb,threads_plataforma_pico,eventos_pinning,falhas\n";

    public static void guardar(Simulacao.Config cfg, Simulacao.Resultado r) {
        String linha = String.format(Locale.ROOT,
                "%s,%d,%s,%s,%s,%d,%d,%d,%d,%d,%b,%.3f,%.4f,%.1f,%.1f,%.1f,%.1f,%.1f,%d,%d,%d%n",
                LocalDateTime.now().withNano(0),
                cfg.rep(),
                System.getProperty("java.version"),
                cfg.usarVirtualThreads() ? "virtual" : "platform",
                cfg.usarReentrantLock() ? "reentrant" : "sync",
                cfg.numRobos(),
                cfg.iteracoesPorRobo(),
                cfg.usarVirtualThreads() ? 0 : Simulacao.tamanhoPool(),
                Runtime.getRuntime().availableProcessors(),
                cfg.semente(),
                cfg.warmup(),
                r.tempoSegundos(), r.throughput(),
                r.latP50(), r.latP95(), r.latP99(), r.latMax(),
                r.heapPicoMb(), r.threadsPlataformaPico(), r.eventosPinning(), r.falhas());
        try {
            Path csv = cfg.csv();
            if (csv.getParent() != null) {
                Files.createDirectories(csv.getParent());
            }
            if (!Files.exists(csv)) {
                Files.writeString(csv, CABECALHO, StandardCharsets.UTF_8);
            }
            Files.writeString(csv, linha, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            System.out.println("Resultado guardado em " + csv);
        } catch (IOException e) {
            System.err.println("Não foi possível escrever o CSV: " + e.getMessage());
        }
    }
}