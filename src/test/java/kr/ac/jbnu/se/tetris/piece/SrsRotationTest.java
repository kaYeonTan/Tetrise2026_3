package kr.ac.jbnu.se.tetris.piece;

import org.junit.jupiter.api.Test;

import kr.ac.jbnu.se.tetris.Tetrominoes;
import kr.ac.jbnu.se.tetris.core.GameSession;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class SrsRotationTest {

	@Test
	void iAndJlstzUseDifferentFirstKicks() {
		int[][] jlstz = KickTable.offsets(KickGroup.JLSTZ, RotationState.SPAWN, RotationState.R);
		int[][] i = KickTable.offsets(KickGroup.I, RotationState.SPAWN, RotationState.R);
		assertArrayEquals(new int[] { -1, 0 }, jlstz[1]);
		assertArrayEquals(new int[] { -2, 0 }, i[1]);
		assertEquals(1, KickTable.offsets(KickGroup.O, RotationState.R, RotationState.TWO).length);
		assertEquals(1, KickTable.offsets(KickGroup.I, RotationState.SPAWN, RotationState.TWO).length);
	}

	@Test
	void kickTableHasFiveTestsForT() {
		assertEquals(5, KickTable.offsets(KickGroup.JLSTZ, RotationState.SPAWN, RotationState.R).length);
		assertEquals(5, KickTable.offsets(KickGroup.I, RotationState.SPAWN, RotationState.R).length);
	}

	@Test
	void oPieceKeepsCoords() {
		GameSession s = new GameSession(0);
		s.curPiece.setShape(Tetrominoes.SQUARE_SHAPE);
		s.curX = 5;
		s.curY = 10;
		int[][] before = s.curPiece.copyCoords();
		s.tryRotate(true);
		s.tryRotate(true);
		assertArrayEquals(before[0], s.curPiece.copyCoords()[0]);
		assertArrayEquals(before[1], s.curPiece.copyCoords()[1]);
	}

	@Test
	void failedRotateDoesNotMove() {
		GameSession s = new GameSession(0);
		s.clearBoard();
		s.curPiece.setShape(Tetrominoes.T_SHAPE);
		s.curX = 1;
		s.curY = 1;
		// 왼쪽 벽 쪽에 블록 쌓아서 회전 막기
		for (int y = 0; y < GameSession.HEIGHT; y++)
			s.cells[y * GameSession.WIDTH] = Tetrominoes.SQUARE_SHAPE;
		for (int y = 0; y < GameSession.HEIGHT; y++)
			s.cells[y * GameSession.WIDTH + 1] = Tetrominoes.SQUARE_SHAPE;

		int x = s.curX;
		int y = s.curY;
		boolean ok = s.tryRotate(true);
		if (!ok) {
			assertEquals(x, s.curX);
			assertEquals(y, s.curY);
		}
	}

	@Test
	void everyPieceCanRotateAgainstAWallOrFloorOnAnEmptyBoard() {
		for (Tetrominoes piece : Tetrominoes.values()) {
			if (piece == Tetrominoes.NO_SHAPE)
				continue;
			for (int turns = 0; turns < 4; turns++) {
				// 0: 왼쪽 벽, 1: 오른쪽 벽, 2: 바닥, 3: 생성 직후
				for (int place = 0; place < 4; place++) {
					for (boolean clockwise : new boolean[] { true, false }) {
						GameSession s = new GameSession(0);
						if (place == 3) {
							s.spawnShape(piece);
						} else {
							s.curPiece.setShape(piece);
							s.curX = 5;
							s.curY = 10;
						}
						for (int i = 0; i < turns; i++)
							assertTrue(s.tryRotate(true));
						while (place < 2 && s.tryMove(s.curPiece, s.curX + (place == 0 ? -1 : 1), s.curY)) {
							// 벽에 닿을 때까지 이동
						}
						while (place == 2 && s.oneLineDown()) {
							// 바닥까지 내림
						}
						assertTrue(s.tryRotate(clockwise),
								piece + " turns " + turns + " place " + place + " cw " + clockwise);
					}
				}
			}
		}
	}

}
