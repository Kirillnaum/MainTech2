package maintech.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Шахматы без рокировки и взятия на проходе; пешка превращается в ферзя.
 * Доска - 64 символа с восьмой горизонтали, заглавные - белые, '.' - пусто.
 */
public final class Chess {
    private Chess() {}

    public static final String START = "rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR";

    /** Ход: from * 64 + to. */
    public static List<Integer> moves(String board, boolean white) {
        List<Integer> legal = new ArrayList<>();
        for (int move : pseudo(board, white))
            if (!inCheck(apply(board, move), white)) legal.add(move);
        return legal;
    }

    public static String apply(String board, int move) {
        char[] b = board.toCharArray();
        int from = move / 64, to = move % 64;
        char piece = b[from];
        if (piece == 'P' && to < 8) piece = 'Q';
        if (piece == 'p' && to >= 56) piece = 'q';
        b[to] = piece;
        b[from] = '.';
        return new String(b);
    }

    public static boolean inCheck(String board, boolean white) {
        int king = board.indexOf(white ? 'K' : 'k');
        for (int move : pseudo(board, !white)) if (move % 64 == king) return true;
        return false;
    }

    private static List<Integer> pseudo(String board, boolean white) {
        List<Integer> out = new ArrayList<>();
        for (int from = 0; from < 64; from++) {
            char piece = board.charAt(from);
            if (piece == '.' || Character.isUpperCase(piece) != white) continue;
            int x = from % 8, y = from / 8;
            switch (Character.toLowerCase(piece)) {
                case 'p' -> {
                    int dy = white ? -1 : 1, ny = y + dy;
                    if (ny < 0 || ny > 7) break;
                    if (board.charAt(ny * 8 + x) == '.') {
                        out.add(from * 64 + ny * 8 + x);
                        if (y == (white ? 6 : 1) && board.charAt((y + 2 * dy) * 8 + x) == '.')
                            out.add(from * 64 + (y + 2 * dy) * 8 + x);
                    }
                    for (int nx : new int[] {x - 1, x + 1}) {
                        if (nx < 0 || nx > 7) continue;
                        char target = board.charAt(ny * 8 + nx);
                        if (target != '.' && Character.isUpperCase(target) != white) out.add(from * 64 + ny * 8 + nx);
                    }
                }
                case 'n' -> ray(board, white, from, out, false, new int[][] {{1, 2}, {2, 1}, {-1, 2}, {-2, 1}, {1, -2}, {2, -1}, {-1, -2}, {-2, -1}});
                case 'b' -> ray(board, white, from, out, true, new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}});
                case 'r' -> ray(board, white, from, out, true, new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}});
                case 'q' -> ray(board, white, from, out, true, new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}});
                case 'k' -> ray(board, white, from, out, false, new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}});
                default -> {}
            }
        }
        return out;
    }

    private static void ray(String board, boolean white, int from, List<Integer> out, boolean slide, int[][] directions) {
        for (int[] d : directions) {
            int x = from % 8 + d[0], y = from / 8 + d[1];
            while (x >= 0 && y >= 0 && x < 8 && y < 8) {
                char target = board.charAt(y * 8 + x);
                if (target != '.' && Character.isUpperCase(target) == white) break;
                out.add(from * 64 + y * 8 + x);
                if (target != '.' || !slide) break;
                x += d[0];
                y += d[1];
            }
        }
    }

    private static int value(char piece) {
        return switch (Character.toLowerCase(piece)) {
            case 'p' -> 10; case 'n', 'b' -> 30; case 'r' -> 50; case 'q' -> 90; default -> 0;
        };
    }

    /** Ход компьютера за чёрных: выгода взятия минус лучший ответный удар. -1, если ходов нет. */
    public static int think(String board, Random random) {
        int best = -1, bestScore = Integer.MIN_VALUE;
        for (int move : moves(board, false)) {
            String next = apply(board, move);
            List<Integer> replies = moves(next, true);
            int threat = 0;
            for (int reply : replies) threat = Math.max(threat, value(next.charAt(reply % 64)));
            int score = value(board.charAt(move % 64)) * 10 - threat * 9 + random.nextInt(8);
            if (inCheck(next, true)) score += replies.isEmpty() ? 100_000 : 5;
            if (score > bestScore) { bestScore = score; best = move; }
        }
        return best;
    }
}
