# Campus Course Dependency Audit (CO1 | Kosaraju SCC)

> **A console-based Java graph auditing system that detects circular prerequisite groups, flags self-prerequisites, and generates a condensed prerequisite Directed Acyclic Graph (DAG) using Kosaraju's Strongly Connected Components (SCC) algorithm.**

---

## Table of Contents

1. [Problem Statement & Domain Modeling](#1-problem-statement--domain-modeling)
2. [Objectives & Outcomes Coverage](#2-objectives--outcomes-coverage)
3. [Project Structure](#3-project-structure)
4. [Algorithm Design](#4-algorithm-design)
   - [Architecture & Flow Diagram](#architecture--flow-diagram)
   - [State & Data Structure Representation](#state--data-structure-representation)
   - [Pseudocode](#pseudocode)
5. [Manual Dry Run](#5-manual-dry-run)
6. [How to Compile & Run](#6-how-to-compile--run)
7. [Test Report (Normal & Boundary Cases)](#7-test-report-normal--boundary-cases)
8. [Analysis: Justification, Complexity & Comparison](#8-analysis-justification-complexity--comparison)
   - [Algorithm Justification](#algorithm-justification)
   - [Time & Space Complexity](#time--space-complexity)
   - [Comparison with Straightforward & Alternative Approaches](#comparison-with-straightforward--alternative-approaches)
   - [Assumptions & Edge-Case Handling](#assumptions--edge-case-handling)

---

## 1. Problem Statement & Domain Modeling

Before publishing a university course catalogue, academic administrators must verify that students can legally complete every course without encountering impossible prerequisite deadlocks (circular dependencies).

We model the university course catalogue as a **directed graph** $G = (V, E)$:
- **Vertices ($V$)**: Individual courses identified by unique course codes (e.g., `CS101`, `MATH101`, `CS201`).
- **Directed Edges ($E$)**: Directed prerequisite links $u \to v$, meaning **course $u$ is a prerequisite for course $v$** ($u$ must be completed before taking $v$).

Under this model:
- A **mutually dependent course group** (e.g., `CS201 -> CS202 -> CS203 -> CS201`) corresponds to a **Strongly Connected Component (SCC)** of size $|C| \ge 2$.
- A **self-prerequisite** (`CS301 -> CS301`) corresponds to a **size-1 SCC** whose vertex has an explicit self-loop edge $(u, u) \in E$.
- Collapsing each SCC into a single super-node produces the **condensed prerequisite graph**, which is guaranteed to be a **Directed Acyclic Graph (DAG)** representing the macro-level dependency order of the curriculum.

---

## 2. Objectives & Outcomes Coverage

| Requirement | How It Is Addressed |
| :--- | :--- |
| **Accept courses & directed links** | `CourseAuditEngine` registers course codes (normalized, insertion-ordered) and directed edges `prereq -> course`, deduplicating parallel links. |
| **Identify mutually dependent groups** | Kosaraju's two-pass DFS partitions $G$ into maximal SCCs; any SCC with size $\ge 2$ is reported as a mutually dependent circular group. |
| **Flag cycles including self-prerequisites** | Tracks `hasSelfLoop[u]` during edge ingestion so size-1 SCCs with $u \to u$ are explicitly flagged as `CYCLE (Self-Prerequisite)`. |
| **Produce condensed prerequisite graph** | Builds `condensedGraph` over SCC IDs $1 \dots K$, eliminating intra-component edges and deduplicating inter-component edges in topological order. |
| **Course-to-component mapping & cycle report** | `printReport()` outputs a structured mapping table, a cycle audit report, the condensed DAG, and a `BLOCKED` / `APPROVED` publication verdict. |
| **Normal & boundary verification** | Verified against mixed cycles, valid DAGs, isolated courses with self-loops, empty catalogues (`V = 0`), and interactive stdin input. |

---

## 3. Project Structure

```text
.
├── .gitignore
├── README.md
└── src/
    └── CampusCourseDependencyAudit.java   # Complete runnable console implementation
```

### Core Components in [`src/CampusCourseDependencyAudit.java`](src/CampusCourseDependencyAudit.java)
- **`CourseAuditEngine`**: Maintains forward (`adj`) and transposed (`revAdj`) adjacency lists, `selfLoop` flags, and executes iterative Pass 1 & Pass 2 DFS to avoid JVM call-stack overflow on deep prerequisite chains.
- **`AuditResult`**: Immutable result snapshot storing course mappings, component lists, condensed DAG edges, multi-course cycle IDs, and self-prerequisite component IDs.
- **`printReport(...)`**: Renders the 4-section audit report:
  1. Course-to-Component Mapping
  2. Cycle & Circular Dependency Report
  3. Condensed Prerequisite Graph (DAG in Topological Order)
  4. Catalogue Publication Verdict (`APPROVED` vs. `BLOCKED`)

---

## 4. Algorithm Design

### Architecture & Flow Diagram

```mermaid
flowchart TD
    A["Input: V Courses & E Directed Links (u -> v)"] --> B["Build Graph G (adj), Transpose G^T (revAdj), & selfLoop[u]"]
    B --> C["Pass 1: Iterative DFS on G -> Push finished vertices to finishStack"]
    C --> D["Reset visited[] = false"]
    D --> E{"finishStack empty?"}
    E -- No --> F["Pop u from finishStack"]
    F --> G{"visited[u] == false?"}
    G -- Yes --> H["Pass 2: DFS on G^T from u -> Extract new SCC_k"]
    G -- No --> E
    H --> E
    E -- Yes --> I["Classify SCCs: size >= 2 (Cycle), size == 1 & selfLoop (Self-Cycle), else OK"]
    I --> J["Build Condensed DAG: Add edge SCC(u) -> SCC(v) where SCC(u) != SCC(v)"]
    J --> K["Output Mapping Table, Cycle Report, Condensed DAG & Verdict"]
```

### State & Data Structure Representation

| State Variable | Type | Purpose |
| :--- | :--- | :--- |
| `courseToIndex` | `Map<String, Integer>` | Maps normalized course code (e.g., `"CS201"`) to integer vertex ID $0 \dots V-1$. |
| `adj` | `List<List<Integer>>` | Forward adjacency list for $G$ (`prereq -> course`). |
| `revAdj` | `List<List<Integer>>` | Transposed adjacency list for $G^T$ (`course -> prereq`). |
| `selfLoop` | `boolean[]` | Flags whether $(u, u) \in E$ for size-1 SCC self-prerequisite detection. |
| `visited` | `boolean[]` | Tracks visited vertices independently during Pass 1 and Pass 2. |
| `finishStack` | `Deque<Integer>` | Orders vertices by decreasing Pass 1 post-order finish time. |
| `componentOf` | `int[]` | Maps each course vertex $u$ to its assigned component index `0 .. K-1`. |
| `condensedGraph` | `List<Set<Integer>>` | Deduplicated adjacency list of the condensed DAG over $K$ SCC super-nodes. |

### Pseudocode

```text
ALGORITHM AuditCourseCatalogue(V, Courses, Edges):
    // 1. Initialize graphs and self-loop tracker
    Initialize adj[0..V-1], revAdj[0..V-1], selfLoop[0..V-1] <- false
    for each directed link (u -> v) in Edges:
        if u == v:
            selfLoop[u] <- true
        if v not in adj[u]:
            adj[u].append(v)
            revAdj[v].append(u)

    // 2. Pass 1: Compute finish-time order on original graph G
    visited[0..V-1] <- false
    finishStack <- empty stack
    for u from 0 to V - 1:
        if not visited[u]:
            DFS_Pass1(u, adj, visited, finishStack)

    // 3. Pass 2: Extract SCCs on transposed graph G^T
    visited[0..V-1] <- false
    componentOf[0..V-1] <- -1
    components <- empty list
    while finishStack is not empty:
        u <- finishStack.pop()
        if not visited[u]:
            scc <- empty list
            cid <- size(components)
            DFS_Pass2(u, cid, revAdj, visited, componentOf, scc)
            components.append(scc)

    // 4. Classify cyclic components (mutually dependent & self-prerequisites)
    for cid from 0 to size(components) - 1:
        if size(components[cid]) > 1:
            mark cid as MULTI_COURSE_CYCLE
        else if selfLoop[components[cid][0]] == true:
            mark cid as SELF_PREREQUISITE_CYCLE
        else:
            mark cid as ACYCLIC_OK

    // 5. Build Condensed Prerequisite Graph (DAG)
    K <- size(components)
    condensedGraph[0..K-1] <- empty sets
    for u from 0 to V - 1:
        for each v in adj[u]:
            if componentOf[u] != componentOf[v]:
                condensedGraph[componentOf[u]].add(componentOf[v])

    return (componentOf, components, condensedGraph)

PROCEDURE DFS_Pass1(u, adj, visited, finishStack):
    visited[u] <- true
    for each v in adj[u]:
        if not visited[v]:
            DFS_Pass1(v, adj, visited, finishStack)
    finishStack.push(u)

PROCEDURE DFS_Pass2(u, cid, revAdj, visited, componentOf, scc):
    visited[u] <- true
    componentOf[u] <- cid
    scc.append(u)
    for each v in revAdj[u]:
        if not visited[v]:
            DFS_Pass2(v, cid, revAdj, visited, componentOf, scc)
```

> **Implementation Note:** In [`CampusCourseDependencyAudit.java`](src/CampusCourseDependencyAudit.java), both `DFS_Pass1` and `DFS_Pass2` are implemented **iteratively** with explicit stacks (`ArrayDeque`) to guarantee $O(V + E)$ execution without risking `StackOverflowError` on large catalogues.

---

## 5. Manual Dry Run

Let us trace Kosaraju's algorithm step-by-step on **Test Case 1 (7 Courses, 8 Prerequisite Links)**:

- **Courses ($V = 7$):** `0: CS101`, `1: CS201`, `2: CS202`, `3: CS203`, `4: CS301`, `5: CS401`, `6: CS499`
- **Directed Links ($E = 8$):**
  - `CS101 -> CS201`
  - `CS201 -> CS202`
  - `CS202 -> CS203`
  - `CS203 -> CS201`, `CS203 -> CS401`
  - `CS301 -> CS301` *(self-loop)*, `CS301 -> CS401`
  - `CS401 -> CS499`

### Step 1: Adjacency Lists ($G$ and $G^T$) & Self-Loop Flags

| Vertex | Course | `adj` ($G$) | `revAdj` ($G^T$) | `selfLoop` |
| :---: | :--- | :--- | :--- | :---: |
| `0` | `CS101` | `[CS201]` | `[]` | `false` |
| `1` | `CS201` | `[CS202]` | `[CS101, CS203]` | `false` |
| `2` | `CS202` | `[CS203]` | `[CS201]` | `false` |
| `3` | `CS203` | `[CS201, CS401]` | `[CS202]` | `false` |
| `4` | `CS301` | `[CS301, CS401]` | `[CS301]` | **`true`** |
| `5` | `CS401` | `[CS499]` | `[CS203, CS301]` | `false` |
| `6` | `CS499` | `[]` | `[CS401]` | `false` |

### Step 2: Pass 1 (DFS on $G$ to Build `finishStack`)

1. Start at `0 (CS101)`:
   - Traverse `CS101 -> CS201 -> CS202 -> CS203`
   - From `CS203`: `CS201` is already visited; visit `CS401 -> CS499`
   - Backtrack & push in post-order:
     - Finish `CS499` $\to$ stack: `[CS499]`
     - Finish `CS401` $\to$ stack: `[CS499, CS401]`
     - Finish `CS203` $\to$ stack: `[CS499, CS401, CS203]`
     - Finish `CS202` $\to$ stack: `[CS499, CS401, CS203, CS202]`
     - Finish `CS201` $\to$ stack: `[CS499, CS401, CS203, CS202, CS201]`
     - Finish `CS101` $\to$ stack: `[CS499, CS401, CS203, CS202, CS201, CS101]`
2. Indices `1, 2, 3` (`CS201`, `CS202`, `CS203`) are already visited $\to$ skip.
3. Start at `4 (CS301)`:
   - Neighbors `CS301` and `CS401` are already visited.
   - Finish `CS301` $\to$ stack (bottom $\to$ top): **`[CS499, CS401, CS203, CS202, CS201, CS101, CS301]`**.
4. Indices `5, 6` are already visited $\to$ Pass 1 complete.

### Step 3: Pass 2 (Pop `finishStack` & DFS on $G^T$)

| Popped Vertex | Visited? | DFS on $G^T$ Traversal | Extracted SCC | Cycle Classification |
| :--- | :---: | :--- | :--- | :--- |
| `CS301` | No | `CS301` (`CS301` visited) | **`SCC-1`**: `[CS301]` | **CYCLE (Self-Prerequisite)** |
| `CS101` | No | `CS101` (`revAdj` empty) | **`SCC-2`**: `[CS101]` | OK (Acyclic) |
| `CS201` | No | `CS201 -> CS203 -> CS202` (`CS101` visited) | **`SCC-3`**: `[CS201, CS203, CS202]` | **CYCLE (Mutually Dependent)** |
| `CS202` | Yes | *(skipped)* | — | — |
| `CS203` | Yes | *(skipped)* | — | — |
| `CS401` | No | `CS401` (`CS203`, `CS301` visited) | **`SCC-4`**: `[CS401]` | OK (Acyclic) |
| `CS499` | No | `CS499` (`CS401` visited) | **`SCC-5`**: `[CS499]` | OK (Acyclic) |

### Step 4: Condensed Prerequisite Graph (DAG)

Inspecting inter-component edges (`componentOf[u] != componentOf[v]`):
- `SCC-1 [CS301]` $\to$ `SCC-4 [CS401]`
- `SCC-2 [CS101]` $\to$ `SCC-3 [CS201, CS203, CS202]`
- `SCC-3 [CS201, CS203, CS202]` $\to$ `SCC-4 [CS401]`
- `SCC-4 [CS401]` $\to$ `SCC-5 [CS499]`
- `SCC-5 [CS499]` $\to$ *(terminal)*

Notice that every condensed edge points strictly from a lower SCC ID to a higher SCC ID (`1 -> 4`, `2 -> 3`, `3 -> 4`, `4 -> 5`), demonstrating Kosaraju's natural topological ordering of the condensed DAG.

---

## 6. How to Compile & Run

### Prerequisites
- **Java Development Kit (JDK) 11 or higher** (`javac` and `java`)

### Compile
```bash
javac -d out src/CampusCourseDependencyAudit.java
```

### Run Interactive Console Mode
```bash
java -cp out CampusCourseDependencyAudit
```
Example stdin session:
```text
4
CS101 CS102 CS201 CS202
4
CS101 CS102
CS102 CS201
CS201 CS102
CS201 CS202
```

### Run Built-In Normal & Boundary Test Suite
```bash
java -cp out CampusCourseDependencyAudit --demo
```

---

## 7. Test Report (Normal & Boundary Cases)

All test cases below were compiled and executed with `javac 11.0.24` / `java 11.0.24`.

### Test Case 1: Normal Mixed Catalogue (Multi-Course Cycle + Self-Prerequisite)
**Input:**
- Courses ($V = 7$): `CS101, CS201, CS202, CS203, CS301, CS401, CS499`
- Prerequisite Links ($E = 8$): `CS101->CS201`, `CS201->CS202`, `CS202->CS203`, `CS203->CS201`, `CS203->CS401`, `CS301->CS301`, `CS301->CS401`, `CS401->CS499`

**Observed Output:**
```text
====================================================================
CAMPUS COURSE DEPENDENCY AUDIT REPORT: Test 1 - Mixed Catalogue (Multi-Course Cycle + Self-Loop)
====================================================================
Total Courses: 7 | Total Components (SCCs): 5

[1] COURSE-TO-COMPONENT MAPPING
--------------------------------------------------------------------
Course       | Component    | SCC Size   | Status                  
--------------------------------------------------------------------
CS101        | SCC-2        | 1          | OK (Acyclic)            
CS201        | SCC-3        | 3          | CYCLE (Mutually Dependent)
CS202        | SCC-3        | 3          | CYCLE (Mutually Dependent)
CS203        | SCC-3        | 3          | CYCLE (Mutually Dependent)
CS301        | SCC-1        | 1          | CYCLE (Self-Prerequisite)
CS401        | SCC-4        | 1          | OK (Acyclic)            
CS499        | SCC-5        | 1          | OK (Acyclic)            

[2] CYCLE & CIRCULAR DEPENDENCY REPORT
--------------------------------------------------------------------
Mutually Dependent Course Groups (SCC size >= 2):
  * SCC-3: [CS201, CS203, CS202]
Self-Prerequisite Courses (u -> u):
  * SCC-1: CS301 -> CS301

[3] CONDENSED PREREQUISITE GRAPH (DAG in Topological Order)
--------------------------------------------------------------------
SCC-1 [CS301] [SELF-LOOP]  -->  SCC-4
SCC-2 [CS101]  -->  SCC-3
SCC-3 [CS201, CS203, CS202] [CYCLIC GROUP]  -->  SCC-4
SCC-4 [CS401]  -->  SCC-5
SCC-5 [CS499]  -->  (none - terminal)

[4] CATALOGUE PUBLICATION VERDICT
--------------------------------------------------------------------
BLOCKED: 2 cyclic component(s) must be resolved before publishing.
====================================================================
```

---

### Test Case 2: Valid Acyclic Catalogue (Clean DAG — Ready to Publish)
**Input:**
- Courses ($V = 5$): `MATH101, CS101, CS102, CS201, CS301`
- Prerequisite Links ($E = 4$): `MATH101->CS102`, `CS101->CS102`, `CS102->CS201`, `CS201->CS301`

**Observed Output:**
```text
====================================================================
CAMPUS COURSE DEPENDENCY AUDIT REPORT: Test 2 - Valid Acyclic Catalogue (DAG)
====================================================================
Total Courses: 5 | Total Components (SCCs): 5

[1] COURSE-TO-COMPONENT MAPPING
--------------------------------------------------------------------
Course       | Component    | SCC Size   | Status                  
--------------------------------------------------------------------
MATH101      | SCC-2        | 1          | OK (Acyclic)            
CS101        | SCC-1        | 1          | OK (Acyclic)            
CS102        | SCC-3        | 1          | OK (Acyclic)            
CS201        | SCC-4        | 1          | OK (Acyclic)            
CS301        | SCC-5        | 1          | OK (Acyclic)            

[2] CYCLE & CIRCULAR DEPENDENCY REPORT
--------------------------------------------------------------------
No circular dependencies or self-prerequisites detected.

[3] CONDENSED PREREQUISITE GRAPH (DAG in Topological Order)
--------------------------------------------------------------------
SCC-1 [CS101]  -->  SCC-3
SCC-2 [MATH101]  -->  SCC-3
SCC-3 [CS102]  -->  SCC-4
SCC-4 [CS201]  -->  SCC-5
SCC-5 [CS301]  -->  (none - terminal)

[4] CATALOGUE PUBLICATION VERDICT
--------------------------------------------------------------------
APPROVED: Course catalogue is acyclic and ready to publish.
====================================================================
```

---

### Test Case 3: Boundary Case — Self-Prerequisite & Disconnected Isolated Course
**Input:**
- Courses ($V = 2$): `HONORS101, ELECTIVE100`
- Prerequisite Links ($E = 1$): `HONORS101->HONORS101` *(self-loop)*; `ELECTIVE100` has in-degree 0 and out-degree 0.

**Observed Output:**
```text
====================================================================
CAMPUS COURSE DEPENDENCY AUDIT REPORT: Test 3 - Boundary Case (Self-Loop + Isolated Course)
====================================================================
Total Courses: 2 | Total Components (SCCs): 2

[1] COURSE-TO-COMPONENT MAPPING
--------------------------------------------------------------------
Course       | Component    | SCC Size   | Status                  
--------------------------------------------------------------------
HONORS101    | SCC-2        | 1          | CYCLE (Self-Prerequisite)
ELECTIVE100  | SCC-1        | 1          | OK (Acyclic)            

[2] CYCLE & CIRCULAR DEPENDENCY REPORT
--------------------------------------------------------------------
Self-Prerequisite Courses (u -> u):
  * SCC-2: HONORS101 -> HONORS101

[3] CONDENSED PREREQUISITE GRAPH (DAG in Topological Order)
--------------------------------------------------------------------
SCC-1 [ELECTIVE100]  -->  (none - terminal)
SCC-2 [HONORS101] [SELF-LOOP]  -->  (none - terminal)

[4] CATALOGUE PUBLICATION VERDICT
--------------------------------------------------------------------
BLOCKED: 1 cyclic component(s) must be resolved before publishing.
====================================================================
```

---

### Test Case 4: Boundary Case — Empty Catalogue ($V = 0, E = 0$)
**Observed Output:**
```text
====================================================================
CAMPUS COURSE DEPENDENCY AUDIT REPORT: Test 4 - Boundary Case (Empty Catalogue: 0 Courses)
====================================================================
Total Courses: 0 | Total Components (SCCs): 0
Status       : EMPTY CATALOGUE (Nothing to audit)
====================================================================
```

---

### Test Case 5: Interactive Console Input (`stdin`)
**Input:**
```text
4
CS101 CS102 CS201 CS202
4
CS101 CS102
CS102 CS201
CS201 CS102
CS201 CS202
```
**Observed Output:**
```text
Total Courses: 4 | Total Components (SCCs): 3
SCC-1 [CS101]  -->  SCC-2
SCC-2 [CS102, CS201] [CYCLIC GROUP]  -->  SCC-3
SCC-3 [CS202]  -->  (none - terminal)
BLOCKED: 1 cyclic component(s) must be resolved before publishing.
```

---

## 8. Analysis: Justification, Complexity & Comparison

### Algorithm Justification

Why **Kosaraju's SCC** is an ideal fit for a university course dependency audit:
1. **Exact Problem Alignment:** Circular prerequisite groups are mathematically defined as maximal mutually reachable subsets of courses—which are precisely the **Strongly Connected Components** of the prerequisite graph.
2. **Linear-Time Guarantee:** Runs in $O(V + E)$ regardless of catalogue density or cycle overlap, easily scaling to thousands of university courses.
3. **Automatic Topological Condensation:** Because Pass 2 processes vertices in decreasing Pass 1 finish-time order, the extracted SCCs `SCC-1 .. SCC-K` are naturally ordered topologically in the condensed DAG—enabling immediate downstream curriculum sequencing once cycles are broken.
4. **Simplicity & Auditability:** Compared to Tarjan's single-pass SCC algorithm (which interleaves `disc[]`, `low[]`, and active-stack invariants), Kosaraju's two-pass structure decouples finish-order discovery from component extraction, making it easier to verify, maintain, and explain in academic/production reviews.

---

### Time & Space Complexity

Let $V$ be the number of courses and $E$ be the number of unique directed prerequisite links.

| Phase | Time Complexity | Space Complexity | Notes |
| :--- | :---: | :---: | :--- |
| Graph & Transpose Construction | $O(V + E)$ | $O(V + E)$ | Builds `adj` ($G$), `revAdj` ($G^T$), and `selfLoop[]`. |
| Pass 1: Iterative DFS on $G$ | $O(V + E)$ | $O(V)$ | Each vertex and edge is inspected once; `finishStack` holds $V$ IDs. |
| Pass 2: Iterative DFS on $G^T$ | $O(V + E)$ | $O(V)$ | Each vertex and transposed edge is visited once to assign `componentOf[]`. |
| Condensed DAG Construction | $O(V + E)$ | $O(V + E)$ | Iterates over all $E$ edges; `LinkedHashSet` deduplicates inter-SCC edges in $O(1)$ average time. |
| **Total** | **$O(V + E)$** | **$O(V + E)$** | **Optimal linear asymptotic complexity.** |

---

### Comparison with Straightforward & Alternative Approaches

| Approach | Time Complexity | Space Complexity | Finds All Mutually Dependent Groups? | Produces Condensed DAG? | Verdict for Catalogue Audit |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Kosaraju's SCC (Chosen)** | **$O(V + E)$** | **$O(V + E)$** | **Yes** (all SCCs + self-loops) | **Yes** (in topological order) | **Optimal & clean two-pass design** |
| **Tarjan's SCC** | $O(V + E)$ | $O(V + E)$ | Yes | Yes (reverse topological order) | Slightly lower edge memory (no $G^T$), higher state-machine complexity |
| **Naive Pairwise Reachability** (DFS/BFS per vertex for `u ~> v` and `v ~> u`) | $O(V \cdot (V + E))$ | $O(V + E)$ | Yes, via $O(V^2)$ reachability matrix | Requires extra clustering pass | **Too slow** on large catalogues (e.g., $V=5{,}000, E=15{,}000 \implies \sim 10^8$ vs. $2 \times 10^4$ ops) |
| **Floyd-Warshall Transitive Closure** | $O(V^3)$ | $O(V^2)$ | Yes | Requires extra clustering pass | **Prohibitive** cubic time and quadratic memory |
| **Simple 3-Color DFS / Kahn's Topological Sort** | $O(V + E)$ | $O(V + E)$ | **No** (only detects *existence* of a cycle) | **No** (halts or leaves cyclic nodes unordered) | **Insufficient**—cannot isolate individual circular groups or build condensed DAG |

---

### Assumptions & Edge-Case Handling

1. **Edge Direction Convention:** Input pairs `A B` are interpreted as $A \to B$ ($A$ is a prerequisite for $B$). Even if reversed consistently across the catalogue, the identified SCCs remain identical; only edge arrows in the condensed DAG invert.
2. **Course Code Normalization:** Course codes are trimmed and uppercased (`Locale.ROOT`) so `cs101` and `CS101` map to the same course vertex.
3. **Unlisted Courses in Links:** If a prerequisite link references a course code omitted from the initial list, `addCourse()` registers it dynamically rather than failing mid-audit.
4. **Parallel / Duplicate Links:** Duplicate `(u, v)` edges are ignored during ingestion so adjacency lists remain compact without inflating runtime.
5. **Self-Prerequisites:** Standard SCC size checks (`size >= 2`) miss self-loops (`u -> u`); the engine explicitly tracks `selfLoop[u]` to catch single-course cycles.
6. **Deep Graphs & Empty Inputs:** Iterative DFS prevents stack overflow on long chains, and $V = 0$ or $E = 0$ inputs terminate cleanly without errors.
