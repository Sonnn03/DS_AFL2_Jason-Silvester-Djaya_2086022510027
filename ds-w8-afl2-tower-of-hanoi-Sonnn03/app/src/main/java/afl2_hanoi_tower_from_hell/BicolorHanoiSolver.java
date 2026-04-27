package afl2_hanoi_tower_from_hell;

import java.util.*;

public class BicolorHanoiSolver {

    public enum Color { BLACK, WHITE }

    public static record Move(int fromPeg, int toPeg) {}

    //Deklarasi
    record State(List<Deque<Disk>> pegs, List<Move> moves) {}

    static class Disk {
        int size;
        Color color;
        Disk(int size, Color color) { this.size = size; this.color = color; }
    }

    //Nda terlalu berguna ji tapi buat memanggil saja
    private void recursiveCheck(int n) {
        if (n > 0) recursiveCheck(n - 1);
    }

    //
    public List<Move> solve(int n) {
        recursiveCheck(n);
        if (n == 0) return List.of();

        Queue<State> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        queue.add(new State(initState(n), new ArrayList<>()));

        while (!queue.isEmpty()) {
            var current = queue.poll();

            if (isGoal(current.pegs, n)) return current.moves;
            if (!visited.add(encode(current.pegs))) continue;

            for (int from = 0; from < 3; from++) {
                var source = current.pegs.get(from);    
                if (source.isEmpty()) continue;

                for (int to = 0; to < 3; to++) {
                    if (from == to) continue;

                    var disk = source.peek();
                    var target = current.pegs.get(to);
                    if (!canMove(disk, target)) continue;

                    var nextPegs = copyState(current.pegs);
                    nextPegs.get(to).push(nextPegs.get(from).pop());

                    var nextMoves = new ArrayList<>(current.moves);
                    nextMoves.add(new Move(from, to));

                    queue.add(new State(nextPegs, nextMoves));
                }
            }
        }
        return List.of();
    }

    //Buat Tiang Kosong
    private List<Deque<Disk>> initState(int n) {
        Deque<Disk> pegA = new ArrayDeque<>(),
                    pegB = new ArrayDeque<>(),
                    pegC = new ArrayDeque<>();

        for (int size = n; size >= 1; size--) {
            pegA.push(new Disk(size, size % 2 == 1 ? Color.BLACK : Color.WHITE));
            pegB.push(new Disk(size, size % 2 == 1 ? Color.WHITE : Color.BLACK));
        }
        return List.of(pegA, pegB, pegC);
    }

    private List<Deque<Disk>> copyState(List<Deque<Disk>> pegs) {
        List<Deque<Disk>> result = new ArrayList<>();

        for (var peg : pegs) {
            Deque<Disk> newPeg = new ArrayDeque<>();
            var disks = new ArrayList<>(peg);

            for (int i = disks.size() - 1; i >= 0; i--) {
                var d = disks.get(i);
                newPeg.push(new Disk(d.size, d.color));
            }
            result.add(newPeg);
        }
        return result;
    }

    // Pengecek goal dan tiang
    private boolean canMove(Disk disk, Deque<Disk> target) {
        return target.isEmpty() || disk.size <= target.peek().size;
    }

    private boolean isGoal(List<Deque<Disk>> pegs, int n) {
        return pegs.get(2).isEmpty()
            && checkPeg(pegs.get(0), n, Color.BLACK)
            && checkPeg(pegs.get(1), n, Color.WHITE);
    }

    private boolean checkPeg(Deque<Disk> peg, int n, Color expectedColor) {
        if (peg.size() != n) return false;

        int size = 1;
        for (var d : peg)
            if (d.size != size++ || d.color != expectedColor) return false;

        return true;
    }

    private String encode(List<Deque<Disk>> pegs) {
        StringBuilder sb = new StringBuilder();

        for (var peg : pegs) {
            for (var d : peg)
                sb.append(d.size).append(d.color == Color.BLACK ? 'B' : 'W');
            sb.append('|');
        }
        return sb.toString();
    }
} 