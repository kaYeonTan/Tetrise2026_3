package kr.ac.jbnu.se.tetris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import kr.ac.jbnu.se.tetris.core.GameEngine;
import kr.ac.jbnu.se.tetris.core.LineClearClock;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.core.PlayerAction;
import kr.ac.jbnu.se.tetris.integration.CoopEngineBridge;
import kr.ac.jbnu.se.tetris.persistence.CoopGameMemento;
import kr.ac.jbnu.se.tetris.repository.Repositories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 같은 PC 2인 협동이 GameEngine으로 동작하는지 확인한다. */
class LocalCoopEngineTest {

    @TempDir
    Path dataDir;

    private final List<GamePanel> panels = new ArrayList<>();
    private Repositories repos;
    private GamePanel p;

    @BeforeEach
    void startLocalCoop() {
        repos = Repositories.at(dataDir);
        p = newPanel();
        p.beginLocalCoop();
    }

    @AfterEach
    void stopTimers() throws ReflectiveOperationException {
        for (GamePanel panel : panels) {
            panel.timer.stop();
            if (panel.aEngineBridge != null) {
                singleBoard(panel).timer.stop();
            }
        }
    }

    @Test
    void bothPlayersControlTheirOwnEngine() {
        GameSession first = session(p, 0);
        GameSession second = session(p, 1);
        int firstX = first.curX;
        int secondX = second.curX;

        p.performCoopAction(0, PlayerAction.MOVE_LEFT, false);
        p.performCoopAction(1, PlayerAction.MOVE_RIGHT, false);

        assertEquals(firstX - 1, first.curX);
        assertEquals(secondX + 1, second.curX);
    }

    @Test
    void eitherPlayerClearingALineDamagesTheBossAndScores() throws InterruptedException {
        prepareOneLine(p, 1);
        p.performCoopAction(1, PlayerAction.HARD_DROP, false);
        finishLineClear(p);

        assertEquals(1, p.p2Lines);
        assertTrue(p.p2Score >= 100);
        assertEquals(p.bossMax - 10, p.bossHp);
    }

    @Test
    void secondPlayerToppingOutEndsTheGame() {
        GameSession second = session(p, 1);
        for (int y = 0; y < GameSession.HEIGHT - 3; y++) {
            for (int x = 1; x < GameSession.WIDTH; x++) {
                second.cells[y * GameSession.WIDTH + x] = Tetrominoes.SQUARE_SHAPE;
            }
        }
        for (int i = 0; i < 6 && p.getScreen() == GamePanel.SCREEN_GAME; i++) {
            p.performCoopAction(1, PlayerAction.HARD_DROP, false);
        }

        assertEquals(GamePanel.SCREEN_RESULT, p.getScreen());
    }

    @Test
    void scoreAndLinesCarryOverToTheNextStage() {
        p.coopEngineBridge.restoreScore(0, 400, 2);
        p.coopEngineBridge.restoreScore(1, 900, 5);

        p.stage = 2;
        p.startStage();
        p.update(1);

        assertEquals(400, p.p1Score);
        assertEquals(900, p.p2Score);
        assertEquals(5, session(p, 1).linesRemoved);
    }

    @Test
    void singlePlayerScoreCarriesOverToTheNextStage() throws ReflectiveOperationException {
        p.newGame(false);
        singleBoard(p).timer.stop();
        p.restoreScore(0, 1_234, 6);

        p.stage = 2;
        p.startStage();
        singleBoard(p).timer.stop();
        p.update(1);

        assertEquals(1_234, p.p1Score);
        assertEquals(6, p.p1Lines);
    }

    @Test
    void newSinglePlayerGameStartsFromZeroAfterCoop() throws ReflectiveOperationException {
        p.coopEngineBridge.restoreScore(0, 400, 2);

        p.newGame(false);
        singleBoard(p).timer.stop();
        p.update(1);

        assertEquals(0, p.p1Score);
        assertEquals(null, p.coopEngineBridge);
    }

    @Test
    void singlePlayerEngineStopsWhenSwitchingToCoop() throws ReflectiveOperationException {
        p.newGame(false);
        GameEngine single = singleBoard(p).getEngine();
        assertTrue(single.isStarted());

        p.beginLocalCoop();

        assertTrue(!single.isStarted(), "1인 엔진이 뒤에서 계속 돌면 안 된다");
    }

    @Test
    void accelerationMakesTheFollowingPieceFallFaster() {
        p.startAcceleration(5_000, 5, 10);
        p.performCoopAction(0, PlayerAction.HARD_DROP, false);
        p.gravityMultiplier = 1;
        int y = session(p, 0).curY;
        int tenth = p.baseDropIntervalMillis() / 10;

        p.coopEngineBridge.tick(tenth);

        assertEquals(y - 1, session(p, 0).curY);
    }

    @Test
    void resumedLocalCoopStillMovesTheSecondPlayer() {
        p.performCoopAction(1, PlayerAction.HARD_DROP, false);
        CoopGameMemento memento = p.coopEngineBridge.createMemento("resume-test");
        GamePanel loaded = newPanel();

        CoopEngineBridge.applyLoadedMemento(loaded, memento);
        GameSession second = session(loaded, 1);
        int x = second.curX;
        int y = second.curY;
        loaded.performCoopAction(1, PlayerAction.MOVE_LEFT, false);
        loaded.update(loaded.baseDropIntervalMillis());

        assertEquals(x - 1, second.curX);
        assertEquals(y - 1, second.curY);
        assertNotSame(session(p, 1), second);
    }

    @Test
    void lineClearInProgressFinishesAfterResume() {
        prepareOneLine(p, 1);
        p.performCoopAction(1, PlayerAction.HARD_DROP, false);
        CoopGameMemento memento = p.coopEngineBridge.createMemento("anim-test");
        GamePanel loaded = newPanel();

        CoopEngineBridge.applyLoadedMemento(loaded, memento);
        finishLineClear(loaded);

        assertEquals(1, loaded.p2Lines);
        assertNotSame(Tetrominoes.NO_SHAPE, session(loaded, 1).curPiece.getShape());
    }

    @Test
    void drawingTheGameWorksInBothModes() throws ReflectiveOperationException {
        var image = new java.awt.image.BufferedImage(1280, 720, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            p.paintComponent(graphics);
            p.newGame(false);
            singleBoard(p).timer.stop();
            p.paintComponent(graphics);
        } finally {
            graphics.dispose();
        }
        assertNotNull(image);
    }

    /** 맨 아래 줄을 한 칸만 남기고 채운 뒤, 그 칸에 세로 막대를 놓을 준비를 한다. */
    private static void prepareOneLine(GamePanel panel, int player) {
        panel.coopEngineBridge.getEngine().engine(player).replaceCurrentPiece(Tetrominoes.LINE_SHAPE);
        GameSession session = session(panel, player);
        for (int x = 0; x < GameSession.WIDTH; x++) {
            if (x != session.curX) {
                session.cells[x] = Tetrominoes.SQUARE_SHAPE;
            }
        }
    }

    private static void finishLineClear(GamePanel panel) {
        LineClearClock.expire(panel.coopEngineBridge.getEngine().engine(0));
        LineClearClock.expire(panel.coopEngineBridge.getEngine().engine(1));
        panel.update(1);
    }

    private GamePanel newPanel() {
        GamePanel panel = new GamePanel(repos);
        panel.timer.stop();
        panels.add(panel);
        return panel;
    }

    private static GameSession session(GamePanel panel, int player) {
        return panel.coopEngineBridge.session(player);
    }

    private static Board singleBoard(GamePanel panel) throws ReflectiveOperationException {
        var boardField = panel.aEngineBridge.getClass().getDeclaredField("board");
        boardField.setAccessible(true);
        return (Board) boardField.get(panel.aEngineBridge);
    }
}
