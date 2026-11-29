package kr.ac.jbnu.se.tetris.piece;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import kr.ac.jbnu.se.tetris.Shape;
import kr.ac.jbnu.se.tetris.Tetrominoes;
import kr.ac.jbnu.se.tetris.core.GameSession;

/**
 * 엔진 회전을 가이드라인 SRS 규칙을 그대로 옮긴 기준 구현과 비교한다.
 * 기준 구현의 좌표는 위가 +y이며, 모양·월킥 값은 표준 SRS 표를 따른다.
 */
class SrsReferenceTest {

    private record Cell(int x, int y) {
    }

    /** 엔진의 시작 모양이 해당하는 SRS 상태 (0, R=1, 2, L=3). */
    private static final Map<Tetrominoes, Integer> STATE_AT_SPAWN = Map.of(
            Tetrominoes.LINE_SHAPE, 1, Tetrominoes.T_SHAPE, 2, Tetrominoes.S_SHAPE, 1,
            Tetrominoes.Z_SHAPE, 3, Tetrominoes.L_SHAPE, 3, Tetrominoes.MIRRORED_L_SHAPE, 1);

    /** SRS 시작 상태(0). I는 4×4 상자 좌표, 나머지는 회전축 칸 기준. */
    private static final Map<Tetrominoes, int[][]> SRS_SHAPES = Map.of(
            Tetrominoes.LINE_SHAPE, new int[][] { { 0, 2 }, { 1, 2 }, { 2, 2 }, { 3, 2 } },
            Tetrominoes.T_SHAPE, new int[][] { { -1, 0 }, { 0, 0 }, { 1, 0 }, { 0, 1 } },
            Tetrominoes.S_SHAPE, new int[][] { { 0, 1 }, { 1, 1 }, { -1, 0 }, { 0, 0 } },
            Tetrominoes.Z_SHAPE, new int[][] { { -1, 1 }, { 0, 1 }, { 0, 0 }, { 1, 0 } },
            Tetrominoes.L_SHAPE, new int[][] { { 1, 1 }, { -1, 0 }, { 0, 0 }, { 1, 0 } },
            Tetrominoes.MIRRORED_L_SHAPE, new int[][] { { -1, 1 }, { -1, 0 }, { 0, 0 }, { 1, 0 } });

    /** 키는 "시작상태>끝상태". */
    private static final Map<String, int[][]> JLSTZ_KICKS = Map.of(
            "0>1", kicks(0, 0, -1, 0, -1, 1, 0, -2, -1, -2), "1>0", kicks(0, 0, 1, 0, 1, -1, 0, 2, 1, 2),
            "1>2", kicks(0, 0, 1, 0, 1, -1, 0, 2, 1, 2), "2>1", kicks(0, 0, -1, 0, -1, 1, 0, -2, -1, -2),
            "2>3", kicks(0, 0, 1, 0, 1, 1, 0, -2, 1, -2), "3>2", kicks(0, 0, -1, 0, -1, -1, 0, 2, -1, 2),
            "3>0", kicks(0, 0, -1, 0, -1, -1, 0, 2, -1, 2), "0>3", kicks(0, 0, 1, 0, 1, 1, 0, -2, 1, -2));

    private static final Map<String, int[][]> I_KICKS = Map.of(
            "0>1", kicks(0, 0, -2, 0, 1, 0, -2, -1, 1, 2), "1>0", kicks(0, 0, 2, 0, -1, 0, 2, 1, -1, -2),
            "1>2", kicks(0, 0, -1, 0, 2, 0, -1, 2, 2, -1), "2>1", kicks(0, 0, 1, 0, -2, 0, 1, -2, -2, 1),
            "2>3", kicks(0, 0, 2, 0, -1, 0, 2, 1, -1, -2), "3>2", kicks(0, 0, -2, 0, 1, 0, -2, -1, 1, 2),
            "3>0", kicks(0, 0, 1, 0, -2, 0, 1, -2, -2, 1), "0>3", kicks(0, 0, -1, 0, 2, 0, -1, 2, 2, -1));

    @Test
    void rotationMatchesGuidelineSrsOnRandomBoards() {
        Random random = new Random(20261129L);
        Tetrominoes[] pieces = SRS_SHAPES.keySet().stream().sorted().toArray(Tetrominoes[]::new);
        int kicked = 0;
        int blocked = 0;
        for (int trial = 0; trial < 40_000; trial++) {
            Tetrominoes piece = pieces[random.nextInt(pieces.length)];
            int turns = random.nextInt(4);
            boolean clockwise = random.nextBoolean();
            GameSession session = randomPlacement(random, piece, turns);
            if (session == null) {
                continue;
            }
            int state = (STATE_AT_SPAWN.get(piece) + turns) % 4;
            Cell origin = originOf(piece, state, cellsOf(session));
            int next = (state + (clockwise ? 1 : 3)) % 4;
            Set<Cell> expected = null;
            int[][] table = (piece == Tetrominoes.LINE_SHAPE ? I_KICKS : JLSTZ_KICKS).get(state + ">" + next);
            for (int i = 0; i < table.length && expected == null; i++) {
                Set<Cell> candidate = reference(piece, next, origin.x + table[i][0], origin.y + table[i][1]);
                if (fits(session, candidate)) {
                    expected = candidate;
                    kicked += i > 0 ? 1 : 0;
                }
            }
            Set<Cell> before = cellsOf(session);
            String context = piece + " state " + state + " cw " + clockwise + " cells " + before;

            boolean rotated = session.tryRotate(clockwise);

            assertEquals(expected != null, rotated, context);
            assertEquals(expected != null ? expected : before, cellsOf(session), context);
            blocked += expected == null ? 1 : 0;
        }
        assertTrue(kicked > 1_000 && blocked > 500, "월킥과 실패 경우가 충분히 검사되어야 한다: " + kicked + ", " + blocked);
    }

    /** 무작위로 블록을 채운 보드에 조각을 놓는다. 놓을 자리가 아니면 null. */
    private static GameSession randomPlacement(Random random, Tetrominoes piece, int turns) {
        GameSession session = new GameSession(0);
        int filledPercent = random.nextInt(40);
        for (int i = 0; i < session.cells.length; i++) {
            if (random.nextInt(100) < filledPercent) {
                session.cells[i] = Tetrominoes.SQUARE_SHAPE;
            }
        }
        Shape shape = new Shape();
        shape.setShape(piece);
        RotationState state = RotationState.SPAWN;
        for (int i = 0; i < turns; i++) {
            shape = shape.rotateRight();
            state = state.cw();
        }
        shape.setRotationState(state);
        return session.tryMove(shape, random.nextInt(GameSession.WIDTH), random.nextInt(GameSession.HEIGHT))
                ? session : null;
    }

    private static Set<Cell> cellsOf(GameSession session) {
        Set<Cell> cells = new HashSet<>();
        for (int i = 0; i < session.curPiece.blockCount(); i++) {
            cells.add(new Cell(session.curX + session.curPiece.x(i), session.curY - session.curPiece.y(i)));
        }
        return cells;
    }

    private static Set<Cell> reference(Tetrominoes piece, int state, int originX, int originY) {
        Set<Cell> cells = new HashSet<>();
        for (int[] block : SRS_SHAPES.get(piece)) {
            int x = block[0];
            int y = block[1];
            for (int i = 0; i < state; i++) {
                int oldX = x;
                x = y;
                y = piece == Tetrominoes.LINE_SHAPE ? 3 - oldX : -oldX;
            }
            cells.add(new Cell(originX + x, originY + y));
        }
        return cells;
    }

    /** 기준 구현에서 같은 칸을 차지하는 원점. 엔진 모양과 SRS 상태의 대응이 틀리면 실패한다. */
    private static Cell originOf(Tetrominoes piece, int state, Set<Cell> cells) {
        for (int x = -4; x < GameSession.WIDTH + 4; x++) {
            for (int y = -4; y < GameSession.HEIGHT + 4; y++) {
                if (reference(piece, state, x, y).equals(cells)) {
                    return new Cell(x, y);
                }
            }
        }
        throw new AssertionError(piece + " does not match SRS state " + state + ": " + cells);
    }

    private static boolean fits(GameSession session, Set<Cell> cells) {
        return cells.stream().allMatch(c -> c.x >= 0 && c.x < GameSession.WIDTH && c.y >= 0
                && c.y < GameSession.HEIGHT && session.shapeAt(c.x, c.y) == Tetrominoes.NO_SHAPE);
    }

    private static int[][] kicks(int... values) {
        int[][] pairs = new int[values.length / 2][];
        for (int i = 0; i < pairs.length; i++) {
            pairs[i] = new int[] { values[i * 2], values[i * 2 + 1] };
        }
        return pairs;
    }
}
