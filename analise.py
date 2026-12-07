"""
analise.py - análise dos resultados das experiências

Uso:  python analise.py   (lê resultados/experiencias.csv)
Gera em resultados/analise/: resumo.csv, testes.csv, fig_tempo.pdf, fig_latencia.pdf
"""
from pathlib import Path

import matplotlib.pyplot as plt
import numpy as np
import pandas as pd
from scipy.stats import mannwhitneyu

# 1. Ler os dados
df = pd.read_csv("resultados/experiencias.csv")
df["jdk"] = df["java"].astype(str).str[:2]            # "21.0.12" -> "21"
df["config"] = df["threads"] + " + " + df["lock"]     # ex.: "virtual + sync"
pasta = Path("resultados/analise")
pasta.mkdir(parents=True, exist_ok=True)

# 2. Resumo: mediana de cada métrica por configuração
resumo = df.groupby(["robos", "jdk", "config"]).median(numeric_only=True)
resumo[["tempo_s", "lat_p50_ms", "lat_p95_ms", "heap_pico_mb", "eventos_pinning"]].to_csv(pasta / "resumo.csv")
print(resumo[["tempo_s", "eventos_pinning"]])


# 3. Testes estatísticos
def tempos(n, jdk, config):
    return df[(df.robos == n) & (df.jdk == jdk) & (df.config == config)]["tempo_s"]


def cliffs_delta(a, b):
    a, b = np.array(a), np.array(b)
    return (np.sign(a[:, None] - b[None, :])).mean()   # P(a>b) - P(a<b)


comparacoes = [  # (RQ, JDK de a, config a, JDK de b, config b)
    ("RQ1", "21", "virtual + reentrant", "21", "platform + reentrant"),
    ("RQ1", "25", "virtual + reentrant", "25", "platform + reentrant"),
    ("RQ2", "21", "virtual + sync", "21", "virtual + reentrant"),
    ("RQ2", "21", "virtual + sync", "21", "platform + sync"),
    ("RQ3", "21", "virtual + sync", "25", "virtual + sync"),
    ("RQ3", "25", "virtual + sync", "25", "virtual + reentrant"),
    ("Controlo", "21", "platform + sync", "21", "platform + reentrant"),
]

linhas = []
for n in sorted(df.robos.unique()):
    for rq, jdk_a, a, jdk_b, b in comparacoes:
        ta, tb = tempos(n, jdk_a, a), tempos(n, jdk_b, b)
        p = mannwhitneyu(ta, tb, alternative="two-sided", method="exact").pvalue
        linhas.append({"rq": rq, "robos": n, "a": f"JDK{jdk_a} {a}", "b": f"JDK{jdk_b} {b}",
                       "mediana_a": ta.median(), "mediana_b": tb.median(),
                       "razao": ta.median() / tb.median(), "p": p, "delta": cliffs_delta(ta, tb)})
testes = pd.DataFrame(linhas)

# Correção de Holm: ordenar os p-values e multiplicar o k-ésimo por (m - k)
m = len(testes)
ordem = testes["p"].sort_values().index
testes.loc[ordem, "p_holm"] = (testes.loc[ordem, "p"] * np.arange(m, 0, -1)).cummax().clip(upper=1)
testes["significativo"] = testes["p_holm"] < 0.05
testes.to_csv(pasta / "testes.csv", index=False)
print(testes.round(4).to_string(index=False))

# 4. Figura 1: tempo vs número de robôs (um painel por JDK)
fig, eixos = plt.subplots(1, 2, figsize=(9, 3.5), sharey=True)
for ax, jdk in zip(eixos, ["21", "25"]):
    medianas = df[df.jdk == jdk].groupby(["config", "robos"])["tempo_s"].median()
    for config, marcador in zip(sorted(df.config.unique()), "osD^"):
        ax.plot(medianas[config].index, medianas[config].values, marker=marcador, label=config)
    ax.set(xscale="log", yscale="log", title=f"JDK {jdk}", xlabel="Number of robots (N)")
    ax.grid(alpha=0.3)
eixos[0].set_ylabel("Completion time (s)")
eixos[0].legend()
fig.tight_layout()
fig.savefig(pasta / "fig_tempo.pdf")

# 5. Figura 2: latência p50 e p95 com o maior N
maior = df[df.robos == df.robos.max()].groupby(["jdk", "config"])[["lat_p50_ms", "lat_p95_ms"]].median() / 1000
ax = maior.plot.barh(figsize=(6, 4))
ax.set(xlabel=f"Per-robot latency (s), N = {df.robos.max()}", ylabel="")
ax.legend(["p50", "p95"])
plt.tight_layout()
plt.savefig(pasta / "fig_latencia.pdf")

print(f"\nFicheiros gravados em {pasta}")