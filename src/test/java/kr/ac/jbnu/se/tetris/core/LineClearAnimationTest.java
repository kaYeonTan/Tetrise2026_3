package kr.ac.jbnu.se.tetris.core;

import org.junit.jupiter.api.Test;

import kr.ac.jbnu.se.tetris.Tetrominoes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LineClearAnimationTest {

	@Test
	void linesStayUntilCommit() {
		GameSession s = new GameSession(0);
		for (int j = 0; j < GameSession.WIDTH; j++)
			s.cells[j] = Tetrominoes.T_SHAPE;

		int pending = s.prepareLineClearAnimation();
		assertEquals(1, pending);
		assertTrue(s.lineClearBlinkRows[0]);
		assertEquals(Tetrominoes.T_SHAPE, s.shapeAt(0, 0));

		int cleared = s.commitLineClear();
		assertEquals(1, cleared);
		assertEquals(Tetrominoes.NO_SHAPE, s.shapeAt(0, 0));
	}

	@Test
	void twoFullLinesMarkedTogether() {
		GameSession s = new GameSession(0);
		for (int row = 0; row < 2; row++) {
			for (int j = 0; j < GameSession.WIDTH; j++)
				s.cells[(row * GameSession.WIDTH) + j] = Tetrominoes.SQUARE_SHAPE;
		}
		assertEquals(2, s.prepareLineClearAnimation());
		assertEquals(2, s.commitLineClear());
	}

	@Test
	void ceilingBlockFallsOncePerClearedLine() {
		GameSession s = new GameSession(0);
		for (int row = 0; row < 2; row++) {
			for (int j = 0; j < GameSession.WIDTH; j++)
				s.cells[(row * GameSession.WIDTH) + j] = Tetrominoes.SQUARE_SHAPE;
		}
		int top = GameSession.HEIGHT - 1;
		s.cells[(top * GameSession.WIDTH) + 4] = Tetrominoes.L_SHAPE;

		assertEquals(2, s.commitLineClear());
		assertEquals(Tetrominoes.NO_SHAPE, s.shapeAt(4, top));
		assertEquals(Tetrominoes.NO_SHAPE, s.shapeAt(4, top - 1));
		assertEquals(Tetrominoes.L_SHAPE, s.shapeAt(4, top - 2));
	}

	@Test
	void fullCeilingRowIsRemoved() {
		GameSession s = new GameSession(0);
		int top = GameSession.HEIGHT - 1;
		for (int j = 0; j < GameSession.WIDTH; j++)
			s.cells[(top * GameSession.WIDTH) + j] = Tetrominoes.T_SHAPE;

		assertEquals(1, s.commitLineClear());
		for (int j = 0; j < GameSession.WIDTH; j++)
			assertEquals(Tetrominoes.NO_SHAPE, s.shapeAt(j, top));
	}
}
