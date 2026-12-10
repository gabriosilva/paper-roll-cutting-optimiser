# Paper Roll Cutting Optimiser

Exact **1D Cutting-Stock Problem (CSP)** optimization engine in **Java 17** using **Gilmore–Gomory Column Generation** (Google OR-Tools **GLOP** LP + exact Branch-and-Bound **Knapsack pricing**) and **SCIP MIP** with optional knife-changeover setup minimization.

---

## Architecture

```mermaid
flowchart LR
    Excel["Order Spreadsheet (.xlsx)<br/>dados_de_exemplo.xlsx"] --> Reader["ExcelOrderReader<br/>Apache POI"]
    Reader --> Instance["CuttingStockInstance<br/>Aggregated widths & constraints"]
    Instance --> RMP["Restricted Master LP<br/>(OR-Tools GLOP)"]
    RMP -- "Dual prices πᵢ" --> Pricing["KnapsackPricingSolver<br/>Exact Branch-and-Bound"]
    Pricing -- "New column if 1 − Σ πᵢaᵢ < 0" --> RMP
    RMP -- "Converged column pool" --> MIP["Integer Master MIP<br/>(OR-Tools SCIP)"]
    MIP --> Plan["CuttingPlanResult<br/>Rolls · Utilization · Gap · Patterns"]
```

---

## Mathematical Formulation

### Restricted Master Problem (LP Relaxation & Integer MIP)
Given jumbo roll width $W$, maximum cuts per roll $K_{\max}$, and $n$ unique order widths $w_i$ with demands $d_i$:

$$\min_{x, y} \sum_{j \in \mathcal{P}} x_j + \lambda \sum_{j \in \mathcal{P}} y_j$$

subject to:
$$\sum_{j \in \mathcal{P}} a_{ij} x_j \ge d_i \quad \forall i \in \{1, \dots, n\}$$
$$x_j \le M_j y_j, \quad x_j \in \mathbb{Z}_{\ge 0}, \quad y_j \in \{0, 1\} \quad \forall j \in \mathcal{P}$$

where $y_j$ is an optional binary setup indicator ($\lambda \ge 0$) penalizing distinct knife-changeover patterns.

### Pricing Subproblem (Cardinality-Constrained Unbounded Knapsack)
At each column-generation iteration, given LP dual prices $\pi_i \ge 0$, `KnapsackPricingSolver` solves exactly via Branch-and-Bound:

$$\max_{a \in \mathbb{Z}_{\ge 0}^n} \sum_{i=1}^n \pi_i a_i \quad \text{s.t.} \quad \sum_{i=1}^n w_i a_i \le W, \quad \sum_{i=1}^n a_i \le K_{\max}$$

If the reduced cost $1 - \sum_i \pi_i a_i^* < -\epsilon$, column $a^*$ enters $\mathcal{P}$; otherwise the LP lower bound $z_{\text{LP}}^*$ is proven globally optimal.

---

## Benchmarks

### 1. Industrial Example Dataset (`dados_de_exemplo.xlsx`)
Jumbo roll width $W = 70{,}300$, 9 unique order widths, **3,690 total rolls**, material lower bound = **1,158 rolls**:

| Algorithm | Jumbo Rolls | LP Lower Bound | Gap | Patterns Used | Utilization | Solve Time |
| :--- | ---: | ---: | :---: | ---: | ---: | ---: |
| **Gilmore–Gomory CG + SCIP MIP** | **1,181** | 1,180.00 | 1 | 10 | **98.05%** | **3.1 ms** |
| **Gilmore–Gomory + Setup Penalty ($\lambda=0.05$)** | **1,181** | 1,180.00 | 1 | **9** | **98.05%** | 9.3 ms |
| **First-Fit Decreasing (FFD Baseline)** | 1,201 | — | — | 12 | 96.41% | 11.5 ms |

- **20 jumbo rolls saved** vs. FFD (**46.44% reduction** in total material waste) in **15 column-generation iterations** (23 columns).
- Enabling the binary setup penalty reduces distinct knife-changeover patterns from 10 to **9** with zero additional jumbo rolls.

### 2. Classic Gilmore–Gomory Textbook Instance
$W = 100$, items `{45×97, 36×610, 31×395, 14×211}`: solved to proven global optimum **453 rolls** (`optimalityGapRolls = 0`).

---

## Quickstart

### Prerequisites
- Java 17+
- Maven 3.9+

### Run Tests & Benchmarks
```bash
mvn test
```

---

## Credits & Origin

Originally built in 2023 as an Inteli Computer Science undergraduate project (*Blade Runners*, Module 6).

This standalone refactor strips legacy Swing/Processing desktop scaffolding and rebuilds the optimization core from the sanitized public dataset (`dados_de_exemplo.xlsx`): replacing the static heuristic pool with true Gilmore–Gomory Column Generation (GLOP LP + exact Branch-and-Bound Knapsack pricing), fixing the MIP setup-penalty coupling constraints, adding a First-Fit Decreasing baseline, and adding a JUnit 5 verification and benchmark suite.
