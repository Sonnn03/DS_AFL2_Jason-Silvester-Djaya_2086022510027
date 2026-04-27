package afl2_hanoi_tower_from_hell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
// ASM (bytecode analysis) to verify recursion is actually used.
import org.objectweb.asm.*;

public class BicolorHanoiSolverTest {

    // ----- Model used by the tests (independent of student code) -----

    enum Color { BLACK, WHITE }

    static final class Disk {
        final int size;
        final Color color;

        Disk(int size, Color color) {
            this.size = size;
            this.color = color;
        }

        @Override public String toString() {
            return color + ":" + size;
        }
    }

    // Build initial state as described in the assignment:
    // Peg A: odd size -> BLACK, even size -> WHITE
    // Peg B: odd size -> WHITE, even size -> BLACK
    // Peg C: empty
    static List<Deque<Disk>> initialState(int n) {
        Deque<Disk> a = new ArrayDeque<>();
        Deque<Disk> b = new ArrayDeque<>();
        Deque<Disk> c = new ArrayDeque<>();

        for (int size = n; size >= 1; size--) {
            Color colorOnA = (size % 2 == 1) ? Color.BLACK : Color.WHITE;
            Color colorOnB = (size % 2 == 1) ? Color.WHITE : Color.BLACK;
            a.push(new Disk(size, colorOnA));
            b.push(new Disk(size, colorOnB));
        }

        return List.of(a, b, c);
    }

    static void applyMoves(List<Deque<Disk>> pegs, List<BicolorHanoiSolver.Move> moves) {
        for (int i = 0; i < moves.size(); i++) {
            BicolorHanoiSolver.Move m = moves.get(i);

            int from = m.fromPeg();
            int to = m.toPeg();

            assertTrue(from >= 0 && from <= 2, "Move " + i + ": fromPeg out of range: " + from);
            assertTrue(to >= 0 && to <= 2, "Move " + i + ": toPeg out of range: " + to);
            assertNotEquals(from, to, "Move " + i + ": fromPeg == toPeg");

            Deque<Disk> src = pegs.get(from);
            Deque<Disk> dst = pegs.get(to);

            assertFalse(src.isEmpty(), "Move " + i + ": cannot move from an empty peg " + from);

            Disk moving = src.peek();

            // Rule: cannot place larger on smaller. Equal sizes are allowed.
            if (!dst.isEmpty()) {
                Disk top = dst.peek();
                assertTrue(moving.size <= top.size,
                        "Move " + i + " illegal: tried to place " + moving + " on " + top);
            }

            src.pop();
            dst.push(moving);
        }
    }

    static void assertGoalState(List<Deque<Disk>> pegs, int n) {
        Deque<Disk> a = pegs.get(0);
        Deque<Disk> b = pegs.get(1);
        Deque<Disk> c = pegs.get(2);

        assertEquals(0, c.size(), "Peg C (via) must be empty at the end");

        assertEquals(n, a.size(), "Peg A must contain exactly n disks");
        assertEquals(n, b.size(), "Peg B must contain exactly n disks");

        // Peg A: BLACK sizes 1..n from top to bottom
        int expected = 1;
        for (Disk d : a) {
            assertEquals(expected, d.size, "Peg A disk sizes must be 1..n (top->bottom)");
            assertEquals(Color.BLACK, d.color, "Peg A must be all BLACK");
            expected++;
        }

        // Peg B: WHITE sizes 1..n from top to bottom
        expected = 1;
        for (Disk d : b) {
            assertEquals(expected, d.size, "Peg B disk sizes must be 1..n (top->bottom)");
            assertEquals(Color.WHITE, d.color, "Peg B must be all WHITE");
            expected++;
        }
    }

    // ----- Recursion detection via bytecode call-graph cycle -----

    static boolean hasRecursionCycleInClass(Class<?> clazz) throws IOException {
        String internalName = clazz.getName().replace('.', '/');
        byte[] classBytes = readClassBytes(clazz);

        Map<String, Set<String>> edges = new HashMap<>();
        Set<String> nodes = new HashSet<>();

        ClassReader cr = new ClassReader(classBytes);
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                // Skip constructors and class initializers from recursion requirement
                if (name.startsWith("<")) return null;

                // Skip compiler-synthesized methods; we want student-authored logic
                if ((access & Opcodes.ACC_SYNTHETIC) != 0) return null;

                String from = name + desc;
                nodes.add(from);
                edges.computeIfAbsent(from, k -> new HashSet<>());

                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        if (internalName.equals(owner)) {
                            String to = mName + mDesc;
                            // only track non-<init> targets
                            if (!mName.startsWith("<")) {
                                edges.get(from).add(to);
                                nodes.add(to);
                            }
                        }
                    }
                };
            }
        }, 0);

        // Detect any cycle in the method call graph (direct or mutual recursion).
        Set<String> visited = new HashSet<>();
        Set<String> inStack = new HashSet<>();

        for (String start : nodes) {
            if (!visited.contains(start) && dfsCycle(start, edges, visited, inStack)) {
                return true;
            }
        }
        return false;
    }

    static boolean dfsCycle(String u,
                            Map<String, Set<String>> edges,
                            Set<String> visited,
                            Set<String> inStack) {
        visited.add(u);
        inStack.add(u);

        for (String v : edges.getOrDefault(u, Set.of())) {
            if (!visited.contains(v)) {
                if (dfsCycle(v, edges, visited, inStack)) return true;
            } else if (inStack.contains(v)) {
                return true;
            }
        }

        inStack.remove(u);
        return false;
    }

    static byte[] readClassBytes(Class<?> clazz) throws IOException {
        String resource = "/" + clazz.getName().replace('.', '/') + ".class";
        try (InputStream in = clazz.getResourceAsStream(resource)) {
            assertNotNull(in, "Cannot load class bytes for: " + resource);
            return in.readAllBytes();
        }
    }

    // ----- Tests (10+ checks) -----

    @Test
    void recursionMustBeUsed() throws IOException {
        assertTrue(
                hasRecursionCycleInClass(BicolorHanoiSolver.class),
                "No recursion detected in BicolorHanoiSolver bytecode. " +
                "Your solution must use recursion (direct or mutual recursion)."
        );
    }

    @Test
    void solveZeroIsTrivial() {
        BicolorHanoiSolver solver = new BicolorHanoiSolver();
        List<BicolorHanoiSolver.Move> moves = solver.solve(0);
        assertNotNull(moves);
        assertTrue(moves.isEmpty(), "n=0 should require no moves");
    }

    @Test
    @Timeout(2)
    void solveOneIsValid() {
        assertValidSolutionForN(1, 200);
    }

    @Test
    @Timeout(2)
    void solveTwoIsValid() {
        assertValidSolutionForN(2, 1000);
    }

    @Test
    @Timeout(2)
    void solveThreeIsValid() {
        assertValidSolutionForN(3, 5000);
    }

    @Test
    @Timeout(2)
    void solveFourIsValid() {
        assertValidSolutionForN(4, 20000);
    }

    @Test
    void moveListMustNotContainNulls() {
        BicolorHanoiSolver solver = new BicolorHanoiSolver();
        List<BicolorHanoiSolver.Move> moves = solver.solve(3);
        assertNotNull(moves);
        assertFalse(moves.contains(null), "Move list must not contain null entries");
    }

    @Test
    void movesMustBeDeterministicForSameN() {
        BicolorHanoiSolver solver = new BicolorHanoiSolver();
        List<BicolorHanoiSolver.Move> a = solver.solve(3);
        List<BicolorHanoiSolver.Move> b = solver.solve(3);
        assertEquals(a, b, "solve(n) should be deterministic for the same n (same move sequence)");
    }

    @Test
    void noIllegalPegIndexes() {
        BicolorHanoiSolver solver = new BicolorHanoiSolver();
        List<BicolorHanoiSolver.Move> moves = solver.solve(3);
        for (int i = 0; i < moves.size(); i++) {
            var m = moves.get(i);
            assertTrue(m.fromPeg() >= 0 && m.fromPeg() <= 2, "Move " + i + ": invalid fromPeg");
            assertTrue(m.toPeg() >= 0 && m.toPeg() <= 2, "Move " + i + ": invalid toPeg");
        }
    }

    @Test
    void fromAndToMustDiffer() {
        BicolorHanoiSolver solver = new BicolorHanoiSolver();
        List<BicolorHanoiSolver.Move> moves = solver.solve(3);
        for (int i = 0; i < moves.size(); i++) {
            var m = moves.get(i);
            assertNotEquals(m.fromPeg(), m.toPeg(), "Move " + i + ": fromPeg must differ from toPeg");
        }
    }

    // Helper assertion used by multiple tests
    private static void assertValidSolutionForN(int n, int maxMoves) {
        BicolorHanoiSolver solver = new BicolorHanoiSolver();

        List<BicolorHanoiSolver.Move> moves = assertTimeoutPreemptively(
                Duration.ofSeconds(2),
                () -> solver.solve(n),
                "solve(" + n + ") timed out"
        );

        assertNotNull(moves, "solve(" + n + ") must not return null");
        assertTrue(moves.size() <= maxMoves,
                "Too many moves for n=" + n + ": " + moves.size() + " (max allowed " + maxMoves + ")");

        List<Deque<Disk>> pegs = initialState(n);
        applyMoves(pegs, moves);
        assertGoalState(pegs, n);
    }
}