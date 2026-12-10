import java.util.*;

/**
 * Campus Course Dependency Audit (CO1 | Kosaraju SCC)
 *
 * Identifies circular prerequisite groups (Strongly Connected Components)
 * in a university course catalogue prior to publication, flags self-prerequisites,
 * builds the condensed prerequisite DAG, and produces a course-to-component
 * mapping alongside a detailed cycle audit report.
 *
 * Directed Edge Convention:
 *   Prerequisite -> Course  (i.e., "Prerequisite" must be completed before "Course")
 *
 * Time Complexity : O(V + E)
 * Space Complexity: O(V + E)
 */
public class CampusCourseDependencyAudit {

    /**
     * Stores the complete audit result for a course catalogue.
     */
    static class AuditResult {
        final List<String> courses;
        final int[] componentOf;
        final boolean[] hasSelfLoop;
        final List<List<Integer>> components;
        final List<Set<Integer>> condensedGraph;
        final List<Integer> multiCourseCycles;
        final List<Integer> selfCycleComponents;

        AuditResult(
                List<String> courses,
                int[] componentOf,
                boolean[] hasSelfLoop,
                List<List<Integer>> components,
                List<Set<Integer>> condensedGraph) {
            this.courses = courses;
            this.componentOf = componentOf;
            this.hasSelfLoop = hasSelfLoop;
            this.components = components;
            this.condensedGraph = condensedGraph;
            this.multiCourseCycles = new ArrayList<>();
            this.selfCycleComponents = new ArrayList<>();

            for (int cid = 0; cid < components.size(); cid++) {
                List<Integer> members = components.get(cid);
                if (members.size() > 1) {
                    multiCourseCycles.add(cid);
                } else if (members.size() == 1 && hasSelfLoop[members.get(0)]) {
                    selfCycleComponents.add(cid);
                }
            }
        }

        boolean hasAnyCycle() {
            return !multiCourseCycles.isEmpty() || !selfCycleComponents.isEmpty();
        }
    }

    /**
     * Models the directed course prerequisite graph and executes Kosaraju's SCC algorithm.
     */
    static class CourseAuditEngine {
        private final List<String> indexToCourse = new ArrayList<>();
        private final Map<String, Integer> courseToIndex = new LinkedHashMap<>();
        private final List<List<Integer>> adj = new ArrayList<>();
        private final List<List<Integer>> revAdj = new ArrayList<>();
        private final List<Boolean> selfLoop = new ArrayList<>();

        /**
         * Registers a course if not already present and returns its integer vertex ID.
         */
        public int addCourse(String rawCode) {
            String code = rawCode.trim().toUpperCase(Locale.ROOT);
            if (code.isEmpty()) {
                throw new IllegalArgumentException("Course code cannot be empty.");
            }
            Integer existing = courseToIndex.get(code);
            if (existing != null) {
                return existing;
            }
            int id = indexToCourse.size();
            indexToCourse.add(code);
            courseToIndex.put(code, id);
            adj.add(new ArrayList<>());
            revAdj.add(new ArrayList<>());
            selfLoop.add(false);
            return id;
        }

        /**
         * Adds a directed prerequisite link: prereqCode -> courseCode.
         * Duplicate edges are ignored to keep adjacency lists minimal.
         */
        public void addPrerequisite(String prereqCode, String courseCode) {
            int u = addCourse(prereqCode);
            int v = addCourse(courseCode);

            if (u == v) {
                selfLoop.set(u, true);
            }
            if (!adj.get(u).contains(v)) {
                adj.get(u).add(v);
                revAdj.get(v).add(u);
            }
        }

        /**
         * Executes Kosaraju's two-pass SCC algorithm and constructs the condensed DAG.
         */
        public AuditResult runAudit() {
            int n = indexToCourse.size();
            boolean[] visited = new boolean[n];
            Deque<Integer> finishStack = new ArrayDeque<>(n);

            // Pass 1: Iterative DFS on original graph G to compute finish-time stack.
            // Iterative traversal avoids StackOverflowError on deep prerequisite chains.
            for (int i = 0; i < n; i++) {
                if (!visited[i]) {
                    dfsPass1Iterative(i, visited, finishStack);
                }
            }

            // Pass 2: DFS on transposed graph G^T in decreasing finish-time order.
            Arrays.fill(visited, false);
            int[] componentOf = new int[n];
            Arrays.fill(componentOf, -1);
            List<List<Integer>> components = new ArrayList<>();

            while (!finishStack.isEmpty()) {
                int start = finishStack.pop();
                if (!visited[start]) {
                    int cid = components.size();
                    List<Integer> scc = new ArrayList<>();
                    dfsPass2Iterative(start, cid, visited, componentOf, scc);
                    components.add(scc);
                }
            }

            // Build Condensed Prerequisite Graph (DAG of SCC nodes), deduplicating edges.
            int k = components.size();
            List<Set<Integer>> condensedGraph = new ArrayList<>(k);
            for (int i = 0; i < k; i++) {
                condensedGraph.add(new LinkedHashSet<>());
            }
            for (int u = 0; u < n; u++) {
                int cu = componentOf[u];
                for (int v : adj.get(u)) {
                    int cv = componentOf[v];
                    if (cu != cv) {
                        condensedGraph.get(cu).add(cv);
                    }
                }
            }

            boolean[] selfLoopArr = new boolean[n];
            for (int i = 0; i < n; i++) {
                selfLoopArr[i] = selfLoop.get(i);
            }

            return new AuditResult(indexToCourse, componentOf, selfLoopArr, components, condensedGraph);
        }

        private void dfsPass1Iterative(int start, boolean[] visited, Deque<Integer> finishStack) {
            // Stack holds [nodeId, nextNeighborIndex]
            Deque<int[]> stack = new ArrayDeque<>();
            visited[start] = true;
            stack.push(new int[]{start, 0});

            while (!stack.isEmpty()) {
                int[] top = stack.peek();
                int u = top[0];
                int idx = top[1];
                List<Integer> neighbors = adj.get(u);

                if (idx < neighbors.size()) {
                    top[1] = idx + 1;
                    int v = neighbors.get(idx);
                    if (!visited[v]) {
                        visited[v] = true;
                        stack.push(new int[]{v, 0});
                    }
                } else {
                    stack.pop();
                    finishStack.push(u);
                }
            }
        }

        private void dfsPass2Iterative(
                int start, int cid, boolean[] visited, int[] componentOf, List<Integer> scc) {
            Deque<Integer> stack = new ArrayDeque<>();
            visited[start] = true;
            stack.push(start);

            while (!stack.isEmpty()) {
                int u = stack.pop();
                componentOf[u] = cid;
                scc.add(u);
                for (int v : revAdj.get(u)) {
                    if (!visited[v]) {
                        visited[v] = true;
                        stack.push(v);
                    }
                }
            }
        }
    }

    /**
     * Prints the formatted Course-to-Component Mapping, Cycle Report, and Condensed DAG.
     */
    static void printReport(String title, AuditResult result) {
        System.out.println("====================================================================");
        System.out.println("CAMPUS COURSE DEPENDENCY AUDIT REPORT: " + title);
        System.out.println("====================================================================");

        int totalCourses = result.courses.size();
        int totalSCCs = result.components.size();
        System.out.printf("Total Courses: %d | Total Components (SCCs): %d%n", totalCourses, totalSCCs);

        if (totalCourses == 0) {
            System.out.println("Status       : EMPTY CATALOGUE (Nothing to audit)");
            System.out.println("====================================================================\n");
            return;
        }

        // 1. Course-to-Component Mapping
        System.out.println("\n[1] COURSE-TO-COMPONENT MAPPING");
        System.out.println("--------------------------------------------------------------------");
        System.out.printf("%-12s | %-12s | %-10s | %-24s%n",
                "Course", "Component", "SCC Size", "Status");
        System.out.println("--------------------------------------------------------------------");

        for (int i = 0; i < totalCourses; i++) {
            String course = result.courses.get(i);
            int cid = result.componentOf[i];
            int size = result.components.get(cid).size();
            String status;
            if (size > 1) {
                status = "CYCLE (Mutually Dependent)";
            } else if (result.hasSelfLoop[i]) {
                status = "CYCLE (Self-Prerequisite)";
            } else {
                status = "OK (Acyclic)";
            }
            System.out.printf("%-12s | SCC-%-8d | %-10d | %-24s%n",
                    course, cid + 1, size, status);
        }

        // 2. Cycle Report
        System.out.println("\n[2] CYCLE & CIRCULAR DEPENDENCY REPORT");
        System.out.println("--------------------------------------------------------------------");
        if (!result.hasAnyCycle()) {
            System.out.println("No circular dependencies or self-prerequisites detected.");
        } else {
            if (!result.multiCourseCycles.isEmpty()) {
                System.out.println("Mutually Dependent Course Groups (SCC size >= 2):");
                for (int cid : result.multiCourseCycles) {
                    System.out.println("  * SCC-" + (cid + 1) + ": " + formatMemberNames(result, cid));
                }
            }
            if (!result.selfCycleComponents.isEmpty()) {
                System.out.println("Self-Prerequisite Courses (u -> u):");
                for (int cid : result.selfCycleComponents) {
                    int courseIdx = result.components.get(cid).get(0);
                    System.out.println("  * SCC-" + (cid + 1) + ": " + result.courses.get(courseIdx)
                            + " -> " + result.courses.get(courseIdx));
                }
            }
        }

        // 3. Condensed Prerequisite Graph (DAG)
        System.out.println("\n[3] CONDENSED PREREQUISITE GRAPH (DAG in Topological Order)");
        System.out.println("--------------------------------------------------------------------");
        for (int cid = 0; cid < totalSCCs; cid++) {
            String tag = "";
            List<Integer> members = result.components.get(cid);
            if (members.size() > 1) {
                tag = " [CYCLIC GROUP]";
            } else if (result.hasSelfLoop[members.get(0)]) {
                tag = " [SELF-LOOP]";
            }

            Set<Integer> nextSCCs = result.condensedGraph.get(cid);
            StringBuilder edges = new StringBuilder();
            if (nextSCCs.isEmpty()) {
                edges.append("(none - terminal)");
            } else {
                int count = 0;
                for (int target : nextSCCs) {
                    if (count++ > 0) {
                        edges.append(", ");
                    }
                    edges.append("SCC-").append(target + 1);
                }
            }
            System.out.printf("SCC-%d %s%s  -->  %s%n",
                    cid + 1, formatMemberNames(result, cid), tag, edges);
        }

        // 4. Publication Verdict
        System.out.println("\n[4] CATALOGUE PUBLICATION VERDICT");
        System.out.println("--------------------------------------------------------------------");
        if (result.hasAnyCycle()) {
            int cyclicGroups = result.multiCourseCycles.size() + result.selfCycleComponents.size();
            System.out.printf("BLOCKED: %d cyclic component(s) must be resolved before publishing.%n",
                    cyclicGroups);
        } else {
            System.out.println("APPROVED: Course catalogue is acyclic and ready to publish.");
        }
        System.out.println("====================================================================\n");
    }

    private static String formatMemberNames(AuditResult result, int cid) {
        List<Integer> members = result.components.get(cid);
        List<String> names = new ArrayList<>(members.size());
        for (int idx : members) {
            names.add(result.courses.get(idx));
        }
        return names.toString();
    }

    /**
     * Built-in demonstration suite covering normal and boundary scenarios.
     */
    private static void runBuiltInDemo() {
        // Test Case 1: Normal Mixed Catalogue (Acyclic + Multi-course Cycle + Self-prerequisite)
        CourseAuditEngine tc1 = new CourseAuditEngine();
        for (String c : Arrays.asList("CS101", "CS201", "CS202", "CS203", "CS301", "CS401", "CS499")) {
            tc1.addCourse(c);
        }
        tc1.addPrerequisite("CS101", "CS201");
        tc1.addPrerequisite("CS201", "CS202");
        tc1.addPrerequisite("CS202", "CS203");
        tc1.addPrerequisite("CS203", "CS201"); // 3-course cycle
        tc1.addPrerequisite("CS203", "CS401");
        tc1.addPrerequisite("CS301", "CS301"); // self-prerequisite
        tc1.addPrerequisite("CS301", "CS401");
        tc1.addPrerequisite("CS401", "CS499");
        printReport("Test 1 - Mixed Catalogue (Multi-Course Cycle + Self-Loop)", tc1.runAudit());

        // Test Case 2: Valid Acyclic Catalogue (Ready to Publish)
        CourseAuditEngine tc2 = new CourseAuditEngine();
        for (String c : Arrays.asList("MATH101", "CS101", "CS102", "CS201", "CS301")) {
            tc2.addCourse(c);
        }
        tc2.addPrerequisite("MATH101", "CS102");
        tc2.addPrerequisite("CS101", "CS102");
        tc2.addPrerequisite("CS102", "CS201");
        tc2.addPrerequisite("CS201", "CS301");
        printReport("Test 2 - Valid Acyclic Catalogue (DAG)", tc2.runAudit());

        // Test Case 3: Boundary Case (Single Course Self-Loop + Isolated Courses)
        CourseAuditEngine tc3 = new CourseAuditEngine();
        tc3.addCourse("HONORS101");
        tc3.addCourse("ELECTIVE100");
        tc3.addPrerequisite("HONORS101", "HONORS101");
        printReport("Test 3 - Boundary Case (Self-Loop + Isolated Course)", tc3.runAudit());

        // Test Case 4: Boundary Case (Empty Catalogue)
        CourseAuditEngine tc4 = new CourseAuditEngine();
        printReport("Test 4 - Boundary Case (Empty Catalogue: 0 Courses)", tc4.runAudit());
    }

    /**
     * Console interactive entry point.
     * Supports `--demo` flag to run the built-in normal and boundary test suite.
     */
    public static void main(String[] args) {
        if (args.length > 0 && "--demo".equalsIgnoreCase(args[0])) {
            runBuiltInDemo();
            return;
        }

        Scanner scanner = new Scanner(System.in);
        CourseAuditEngine engine = new CourseAuditEngine();

        System.out.println("=== Campus Course Dependency Audit (Kosaraju SCC) ===");
        System.out.print("Enter number of courses (V): ");
        if (!scanner.hasNextInt()) {
            System.out.println("Invalid input. Expected integer number of courses.");
            return;
        }
        int numCourses = scanner.nextInt();
        if (numCourses < 0) {
            System.out.println("Number of courses cannot be negative.");
            return;
        }

        if (numCourses > 0) {
            System.out.println("Enter " + numCourses + " course codes (space or newline separated):");
            for (int i = 0; i < numCourses; i++) {
                if (!scanner.hasNext()) {
                    System.out.println("Unexpected end of input while reading course codes.");
                    return;
                }
                engine.addCourse(scanner.next());
            }
        }

        System.out.print("Enter number of prerequisite links (E): ");
        if (!scanner.hasNextInt()) {
            System.out.println("Invalid input. Expected integer number of prerequisite links.");
            return;
        }
        int numEdges = scanner.nextInt();
        if (numEdges < 0) {
            System.out.println("Number of prerequisite links cannot be negative.");
            return;
        }

        if (numEdges > 0) {
            System.out.println("Enter " + numEdges + " directed links as '<Prerequisite> <Course>':");
            for (int i = 0; i < numEdges; i++) {
                if (!scanner.hasNext()) {
                    System.out.println("Unexpected end of input while reading prerequisite links.");
                    return;
                }
                String prereq = scanner.next();
                if (!scanner.hasNext()) {
                    System.out.println("Unexpected end of input: missing target course for " + prereq);
                    return;
                }
                String course = scanner.next();
                engine.addPrerequisite(prereq, course);
            }
        }

        AuditResult result = engine.runAudit();
        printReport("Console Input Catalogue", result);
    }
}
