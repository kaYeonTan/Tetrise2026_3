package kr.ac.jbnu.se.tetris.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.ac.jbnu.se.tetris.Tetrominoes;
import org.junit.jupiter.api.Test;

class GameSessionBossAttackTest {

    @Test
    void freshSpawnHasOneRowForRisingBossGarbage() {
        GameSession session = new GameSession(0);
        assertTrue(session.spawnShape(Tetrominoes.T_SHAPE));
        int oldY = session.curY;

        assertTrue(session.raiseGarbageLine(3));

        assertEquals(oldY + 1, session.curY);
        assertEquals(Tetrominoes.NO_SHAPE, session.shapeAt(3, 0));
        assertEquals(Tetrominoes.SQUARE_SHAPE, session.shapeAt(4, 0));
    }

    @Test
    void risingLineMovesBoardAndActivePieceTogether() {
        GameSession session = new GameSession(0);
        assertTrue(session.spawnShape(Tetrominoes.T_SHAPE));
        assertTrue(session.tryMove(session.curPiece, session.curX, session.curY - 5));
        int oldY = session.curY;
        session.cells[0] = Tetrominoes.Z_SHAPE;

        assertTrue(session.raiseGarbageLine(3));

        assertEquals(oldY + 1, session.curY);
        assertEquals(Tetrominoes.Z_SHAPE, session.shapeAt(0, 1));
        assertEquals(Tetrominoes.NO_SHAPE, session.shapeAt(3, 0));
        assertEquals(Tetrominoes.SQUARE_SHAPE, session.shapeAt(4, 0));
    }

    @Test
    void risingLineFailsWhenTopRowIsOccupied() {
        GameSession session = new GameSession(0);
        session.cells[(GameSession.HEIGHT - 1) * GameSession.WIDTH] = Tetrominoes.Z_SHAPE;
        assertFalse(session.raiseGarbageLine(0));
    }
}
