package kr.ac.jbnu.se.tetris.integration;

import javax.swing.JLabel;

import kr.ac.jbnu.se.tetris.Board;
import kr.ac.jbnu.se.tetris.GamePanel;
import kr.ac.jbnu.se.tetris.Tetrominoes;
import kr.ac.jbnu.se.tetris.boss.brain.BossBrainRunner;
import kr.ac.jbnu.se.tetris.boss.brain.Grid;
import kr.ac.jbnu.se.tetris.core.GameEngine;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.event.GameEventType;

public final class ASinglePlayerBridge implements GameEngineBridge {

	private final GamePanel host;
	private final JLabel hiddenStatus = new JLabel(" ");
	private Board board;
	private BossBrainRunner bossBrainRunner;
	private boolean attached;
	private boolean active;

	public ASinglePlayerBridge(GamePanel host) {
		this.host = host;
		hiddenStatus.setVisible(false);
	}

	public boolean isAttached() {
		return attached;
	}

	public void attach() {
		if (attached) {
			return;
		}
		board = new Board(hiddenStatus);
		board.setFocusable(false);

		GameEngine engine = board.getEngine();
		bossBrainRunner = new BossBrainRunner(engine);
		engine.getBus().subscribe(GameEventType.PIECE_LOCKED, e -> {
			host.playBlockLockSound();
			host.notifyBossBoardChanged();
		});
		engine.getBus().subscribe(GameEventType.LINES_CLEARED, e -> {
			if (e.value > 0) {
				host.applyBossLineDamage(e.value);
				host.playLineClearSound(e.value);
			}
			syncHud();
			host.notifyBossBoardChanged();
			bossBrainRunner.refresh(engine);
		});
		engine.getBus().subscribe(GameEventType.GAME_OVER, e -> {
			syncHud();
			host.notifyEngineGameOver();
		});

		attached = true;
		setVisible(false);
	}

	public void setVisible(boolean visible) {
		if (!attached) {
			return;
		}
		active = visible;
	}

	public GameSession session() {
		return attached && board != null ? board.getEngine().getSession(0) : null;
	}

	public Tetrominoes currentShape() {
		return session().curPiece.getShape();
	}

	@Override
	public boolean hasActiveEngine() {
		return attached && board != null && board.getEngine().isStarted();
	}

	@Override
	public GameSession session(int playerIndex) {
		return playerIndex == 0 ? session() : null;
	}

	@Override
	public boolean isLineClearBlinkOn(int playerIndex) {
		return playerIndex == 0 && isLineClearBlinkOn();
	}

	public boolean isLineClearBlinkOn() {
		return attached && board != null && board.getEngine().isLineClearAnim()
				&& board.getEngine().isBlinkPhaseOn();
	}

	public void startStage(int stage, int baseGravityDelayMillis) {
		if (!attached) {
			attach();
		}
		setVisible(true);
		GameEngine engine = board.getEngine();
		engine.setStage(stage);
		board.setBaseGravityDelay(baseGravityDelayMillis);
		board.start();
		// 엔진은 스테이지를 새로 시작할 때 점수를 비우므로, 화면이 들고 있는 누적값을 이어 준다.
		engine.getSession(0).score = host.p1Score;
		engine.getSession(0).linesRemoved = host.p1Lines;
		bossBrainRunner.refresh(engine);
		syncHud();
	}

	public kr.ac.jbnu.se.tetris.persistence.SessionMemento snapshotSession() {
		GameSession s = session();
		return s == null ? null : kr.ac.jbnu.se.tetris.persistence.MementoMapper.fromSession(s);
	}

	public void restoreSession(kr.ac.jbnu.se.tetris.persistence.SessionMemento m) {
		GameSession s = session();
		if (s == null || m == null) {
			return;
		}
		kr.ac.jbnu.se.tetris.persistence.MementoMapper.restoreSession(s, m);
		board.getEngine().resumeInterruptedLineClear();
		syncHud();
		bossBrainRunner.refresh(board.getEngine());
		board.repaint();
	}

	/** 점수와 지운 줄 수만 되돌린다(엔진 상태가 없는 예전 저장 파일). */
	public void restoreScore(int score, int lines) {
		GameSession s = session();
		if (s == null) {
			return;
		}
		s.score = score;
		s.linesRemoved = lines;
		syncHud();
	}

	public Grid brainSnapshot() {
		return bossBrainRunner == null ? null : bossBrainRunner.latestGrid();
	}

	public BossBrainRunner.Decision brainDecision() {
		return bossBrainRunner == null ? null : bossBrainRunner.latestDecision();
	}

	public boolean raiseGarbageLine(int hole) {
		if (!attached || board == null)
			return false;
		boolean raised = board.getEngine().raiseGarbageLine(hole);
		board.repaint();
		return raised;
	}

	public void replaceCurrentPiece(Tetrominoes type) {
		if (attached && board != null) {
			board.getEngine().replaceCurrentPiece(type);
			board.repaint();
		}
	}

	public void setGravityMultiplier(int multiplier) {
		if (attached && board != null)
			board.setGravityMultiplier(multiplier);
	}

	public void setBaseGravityDelay(int delayMillis) {
		if (attached && board != null) {
			board.setBaseGravityDelay(delayMillis);
		}
	}

	public void setNextPieceGravityMultiplier(int multiplier) {
		if (attached && board != null)
			board.setNextPieceGravityMultiplier(multiplier);
	}

	public void resetBossEffects() {
		if (attached && board != null)
			board.resetBossGravity();
	}

	public void syncHud() {
		if (!attached || board == null) {
			return;
		}
		var s = board.getEngine().getSession(0);
		host.p1Score = s.score;
		host.p1Lines = s.linesRemoved;
	}

	public void pauseEngine() {
		if (attached && board.getEngine().isStarted() && !board.getEngine().isPaused()) {
			board.ensurePaused();
		}
	}

	public void resumeEngine() {
		if (attached && board.getEngine().isStarted() && board.getEngine().isPaused()) {
			board.resumeFromPause();
		}
	}

	/** 다른 모드로 넘어갈 때: 뒤에서 블록이 계속 떨어지지 않게 엔진도 멈춘다. */
	public void stopAndHide() {
		if (!attached) {
			return;
		}
		board.getEngine().freezeAfterElimination();
		setVisible(false);
	}

	public void handleKey(int code, int[] keys) {
		if (!attached || !active) {
			return;
		}
		GameEngine engine = board.getEngine();
		if (!engine.isStarted() || engine.isPaused() || engine.isInputBlocked()) {
			return;
		}
		if (code == keys[0]) {
			engine.moveLeft();
		} else if (code == keys[1]) {
			engine.moveRight();
		} else if (code == keys[2]) {
			engine.softDropOnce();
		} else if (code == keys[3]) {
			engine.hardDrop();
		} else if (code == keys[4]) {
			engine.rotateRight();
		} else if (code == keys[5]) {
			engine.rotateLeft();
		} else if (code == keys[6]) {
			engine.hold();
		} else {
			return;
		}
		syncHud();
		host.repaint();
	}
}
