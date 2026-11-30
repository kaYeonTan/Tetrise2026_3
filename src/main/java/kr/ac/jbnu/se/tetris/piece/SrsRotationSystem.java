package kr.ac.jbnu.se.tetris.piece;

import kr.ac.jbnu.se.tetris.Shape;
import kr.ac.jbnu.se.tetris.Tetrominoes;
import kr.ac.jbnu.se.tetris.core.GameSession;

// F-01 SRS 회전 + wall kick
public final class SrsRotationSystem {

	private SrsRotationSystem() {
	}

	/**
	 * 엔진의 I 블록은 칸 하나를 축으로 돌지만 SRS는 4×4 상자의 중심을 축으로 돈다.
	 * 엔진 회전 상태별 두 위치의 차이 {x, 위쪽 y}. 회전할 때 차이의 변화만큼 위치를 옮긴다.
	 */
	private static final int[][] I_PIVOT = { { 2, -1 }, { 2, -2 }, { 1, -2 }, { 1, -1 } };

	public static boolean rotate(GameSession session, boolean clockwise) {
		Shape piece = session.curPiece;
		if (piece.getShape() == Tetrominoes.NO_SHAPE)
			return false;

		// O는 돌려도 칸 위치 그대로 (AC-01-3)
		if (piece.getShape() == Tetrominoes.SQUARE_SHAPE)
			return true;

		RotationState from = piece.getRotationState();
		RotationState to = clockwise ? from.cw() : from.ccw();

		Shape rotated = clockwise ? piece.rotateRight() : piece.rotateLeft();
		rotated.setRotationState(to);

		Tetrominoes type = piece.getShape();
		int[][] kicks = KickTable.offsets(KickGroup.from(type), srsState(type, from), srsState(type, to));
		int baseX = session.curX;
		int baseY = session.curY;
		if (type == Tetrominoes.LINE_SHAPE) {
			baseX += I_PIVOT[to.ordinal()][0] - I_PIVOT[from.ordinal()][0];
			baseY += I_PIVOT[to.ordinal()][1] - I_PIVOT[from.ordinal()][1];
		}

		for (int i = 0; i < kicks.length; i++) {
			if (session.tryMove(rotated, baseX + kicks[i][0], baseY + kicks[i][1]))
				return true;
		}
		// AC-01-4 5개 다 실패하면 그대로. 펜토미노는 SRS에 없는 모양이라 벽·바닥 밖으로 나간 만큼 안으로 민다
		return Shape.isPentomino(type) && pushInside(session, rotated);
	}

	/**
	 * 엔진 블록의 시작 모양은 SRS의 시작 상태가 아니라 이미 돌아간 상태다(예: T는 아래를 향해 시작).
	 * 월킥 표를 찾을 때 쓸 SRS 상태로 바꾼다.
	 */
	static RotationState srsState(Tetrominoes type, RotationState engineState) {
		int turnsAtSpawn = switch (type) {
			case LINE_SHAPE, S_SHAPE, MIRRORED_L_SHAPE -> 1;
			case T_SHAPE -> 2;
			case Z_SHAPE, L_SHAPE -> 3;
			default -> 0;
		};
		RotationState[] states = RotationState.values();
		return states[(engineState.ordinal() + turnsAtSpawn) % states.length];
	}

	private static boolean pushInside(GameSession session, Shape rotated) {
		int left = 0;
		int right = 0;
		int bottom = 0;
		int top = 0;
		for (int i = 0; i < rotated.blockCount(); i++) {
			int x = session.curX + rotated.x(i);
			int y = session.curY - rotated.y(i);
			left = Math.max(left, -x);
			right = Math.max(right, x - (GameSession.WIDTH - 1));
			bottom = Math.max(bottom, -y);
			top = Math.max(top, y - (GameSession.HEIGHT - 1));
		}
		return session.tryMove(rotated, session.curX + left - right, session.curY + bottom - top);
	}
}
