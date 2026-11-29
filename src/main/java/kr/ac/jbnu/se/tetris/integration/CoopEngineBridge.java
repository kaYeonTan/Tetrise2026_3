package kr.ac.jbnu.se.tetris.integration;

import kr.ac.jbnu.se.tetris.GamePanel;
import kr.ac.jbnu.se.tetris.ScreenId;
import kr.ac.jbnu.se.tetris.core.CoopGameEngine;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.core.PlayerAction;
import kr.ac.jbnu.se.tetris.core.ScoreCalculator;
import kr.ac.jbnu.se.tetris.event.GameEventType;
import kr.ac.jbnu.se.tetris.persistence.CoopGameMemento;
import kr.ac.jbnu.se.tetris.persistence.MementoMapper;
import kr.ac.jbnu.se.tetris.persistence.SessionMemento;

/**
 * 2인 협동(같은 PC, 온라인)을 CoopGameEngine으로 구동한다.
 * 같은 PC에서는 두 보드를, 온라인 방장은 P1 보드를, 참가자는 자기 보드를 계산한다.
 */
public final class CoopEngineBridge implements GameEngineBridge {

	private enum Role { IDLE, LOCAL, ONLINE_HOST, ONLINE_GUEST }

	private final GamePanel panel;
	private CoopGameEngine engine;
	private Role role = Role.IDLE;

	private final long[] dropTimer = new long[2];
	/** 같은 PC 2인의 가속 패턴: 지금 블록과 다음 블록에 적용할 중력 배율. */
	private final int[] activePieceMultiplier = { 1, 1 };
	private final int[] nextPieceMultiplier = { 1, 1 };
	private int guestSyncedStage = -1;
	private int guestAppliedGarbageSeq;

	public CoopEngineBridge(GamePanel panel) {
		this.panel = panel;
	}

	/** 이 PC가 게임 진행을 결정한다(같은 PC 2인 또는 온라인 방장). */
	public boolean isDriving() {
		return engine != null && (role == Role.LOCAL || role == Role.ONLINE_HOST);
	}

	public boolean isOnlineHost() {
		return engine != null && role == Role.ONLINE_HOST;
	}

	public CoopGameEngine getEngine() {
		return engine;
	}

	public void startLocal(int stage, long seed) {
		startDriving(Role.LOCAL, stage, seed);
	}

	public void startOnlineHost(int stage, long seed) {
		startDriving(Role.ONLINE_HOST, stage, seed);
	}

	private void startDriving(Role newRole, int stage, long seed) {
		engine = new CoopGameEngine();
		role = newRole;
		wireEvents();
		engine.startCoop(stage, seed);
		resetTimers();
		carryOverTotals();
		guestSyncedStage = stage;
		syncHudFromEngine();
	}

	/** 참가자: 내 보드는 로컬 풀 시뮬, 점수·보스·스테이지는 스냅샷(방장) 권위. */
	public void startOnlineGuest(int stage, long seed) {
		engine = new CoopGameEngine();
		role = Role.ONLINE_GUEST;
		wireGuestEvents();
		engine.startCoop(stage, seed);
		resetTimers();
		guestSyncedStage = -1;
		guestAppliedGarbageSeq = 0;
	}

	public void stop() {
		role = Role.IDLE;
		engine = null;
	}

	/** 게임을 진행하는 PC의 한 프레임. 온라인 방장은 P1만 낙하시키고 P2는 참가자가 보낸 보드를 그린다. */
	public void tick(long deltaMillis) {
		if (!isDriving()) {
			return;
		}
		int boards = role == Role.LOCAL ? 2 : 1;
		for (int player = 0; player < boards; player++) {
			if (panel.getScreen() == ScreenId.RESULT) {
				break;
			}
			if (!panel.isCoopPlayerEliminated(player)) {
				tickGravity(player, deltaMillis);
			}
		}
		syncHudFromEngine();
	}

	private int getDropSpeed(int playerIndex) {
		int multiplier = Math.max(Math.max(1, panel.gravityMultiplier), activePieceMultiplier[playerIndex]);
		return Math.max(1, panel.baseDropIntervalMillis() / multiplier);
	}

	private void tickGravity(int playerIndex, long deltaMillis) {
		var playerEngine = engine.engine(playerIndex);
		if (playerEngine.isLineClearAnim()) {
			dropTimer[playerIndex] = 0;
			playerEngine.tick();
			return;
		}
		long elapsed = dropTimer[playerIndex] + deltaMillis;
		int intervalMillis = getDropSpeed(playerIndex);
		if (elapsed >= intervalMillis) {
			dropTimer[playerIndex] = elapsed % intervalMillis;
			playerEngine.tick();
		} else {
			dropTimer[playerIndex] = elapsed;
		}
	}

	private void resetTimers() {
		dropTimer[0] = 0;
		dropTimer[1] = 0;
		resetBossEffects();
	}

	/** 같은 PC 2인: 지금 떨어지는 블록 다음부터 적용할 중력 배율. */
	public void setNextPieceGravityMultiplier(int multiplier) {
		if (role == Role.LOCAL) {
			nextPieceMultiplier[0] = Math.max(1, multiplier);
			nextPieceMultiplier[1] = Math.max(1, multiplier);
		}
	}

	public void resetBossEffects() {
		for (int player = 0; player < 2; player++) {
			activePieceMultiplier[player] = 1;
			nextPieceMultiplier[player] = 1;
		}
	}

	public void applyAction(int playerIndex, PlayerAction action) {
		if (!isDriving() || action == null) {
			return;
		}
		// 온라인: P2 조작은 참가자 PC에서만 계산한다
		if (role == Role.ONLINE_HOST && playerIndex != 0) {
			return;
		}
		engine.applyAction(playerIndex, action);
		syncHudFromEngine();
	}

	/** 참가자: 내 보드 입력을 로컬 엔진에 반영 (방장에는 네트워크로 전달). */
	public void applyGuestOptimistic(int playerIndex, PlayerAction action) {
		if (role != Role.ONLINE_GUEST || engine == null || action == null) {
			return;
		}
		engine.applyAction(playerIndex, action);
	}

	/** 참가자: 내 플레이어 보드만 중력·줄삭제 등 엔진 틱. */
	public void tickGuestLocal(int localPlayerIndex, long deltaMillis) {
		if (role != Role.ONLINE_GUEST || engine == null || localPlayerIndex < 0 || localPlayerIndex > 1) {
			return;
		}
		if (panel.isCoopPlayerEliminated(localPlayerIndex)) {
			return;
		}
		tickGravity(localPlayerIndex, deltaMillis);
	}

	/** Applies the stage 2 boss garbage row to both boards this PC decides. */
	public boolean raiseGarbageLines(int player0Hole, int player1Hole) {
		if (!isDriving()) {
			return false;
		}
		boolean player0Raised = engine.engine(0).raiseGarbageLine(player0Hole);
		boolean player1Raised = engine.engine(1).raiseGarbageLine(player1Hole);
		if (role == Role.ONLINE_HOST) {
			panel.applyOnlineGarbageRaise(player0Hole, player1Hole);
		}
		return player0Raised && player1Raised;
	}

	/** 참가자가 보낸 P2 보드를 화면에만 붙인다. 점수·줄 수는 방장 값을 유지. */
	public void showGuestBoard(SessionMemento guestBoard) {
		if (!isOnlineHost() || guestBoard == null) {
			return;
		}
		GameSession guest = engine.session(1);
		int score = guest.score;
		int lines = guest.linesRemoved;
		engine.applyPlayerMemento(1, guestBoard);
		guest.score = score;
		guest.linesRemoved = lines;
	}

	/** 참가자가 실제로 지운 줄. 방장 복사 보드는 점수·HP에 넣지 않는다. */
	public void creditGuestLines(int count) {
		if (!isOnlineHost() || count <= 0) {
			return;
		}
		GameSession guest = engine.session(1);
		guest.linesRemoved += count;
		guest.score += ScoreCalculator.forLines(count, panel.stage);
		syncHudFromEngine();
		panel.applyBossLineDamage(count);
		panel.playLineClearSound(count);
	}

	public void restartStageEngine(int stage) {
		if (!isOnlineHost()) {
			return;
		}
		engine.restartStage(stage);
		resetTimers();
		carryOverTotals();
		syncHudFromEngine();
	}

	public CoopGameMemento createMemento(String coopId) {
		if (engine == null) {
			return null;
		}
		return engine.createMemento(panel, coopId);
	}

	public void restoreAndDrive(CoopGameMemento memento) {
		engine = new CoopGameEngine();
		role = panel.isOnlineCoop ? Role.ONLINE_HOST : Role.LOCAL;
		wireEvents();
		engine.restoreCoop(memento);
		engine.engine(0).resumeInterruptedLineClear();
		if (role == Role.LOCAL) {
			engine.engine(1).resumeInterruptedLineClear();
		}
		resetTimers();
		guestSyncedStage = memento.stage;
		syncHudFromEngine();
	}

	/** 저장해 둔 한 플레이어의 보드·블록 상태를 되돌린다. */
	public void restorePlayer(int playerIndex, SessionMemento memento) {
		if (!isDriving() || memento == null) {
			return;
		}
		engine.applyPlayerMemento(playerIndex, memento);
		engine.engine(playerIndex).resumeInterruptedLineClear();
		syncHudFromEngine();
	}

	/** 점수와 지운 줄 수만 되돌린다. */
	public void restoreScore(int playerIndex, int score, int lines) {
		if (!isDriving()) {
			return;
		}
		GameSession session = engine.session(playerIndex);
		session.score = score;
		session.linesRemoved = lines;
		syncHudFromEngine();
	}

	/** 엔진은 스테이지를 새로 시작할 때 점수를 비우므로, 화면이 들고 있는 누적값을 이어 준다. */
	private void carryOverTotals() {
		engine.session(0).score = panel.p1Score;
		engine.session(0).linesRemoved = panel.p1Lines;
		engine.session(1).score = panel.p2Score;
		engine.session(1).linesRemoved = panel.p2Lines;
	}

	private void wireEvents() {
		if (role == Role.LOCAL) {
			wireLocalEvents();
		} else {
			wireHostEvents();
		}
	}

	private void wireLocalEvents() {
		engine.getBus().subscribe(GameEventType.PIECE_LOCKED, e -> {
			activePieceMultiplier[e.playerIndex] = nextPieceMultiplier[e.playerIndex];
			nextPieceMultiplier[e.playerIndex] = 1;
			panel.playBlockLockSound();
			panel.notifyBossBoardChanged();
		});
		engine.getBus().subscribe(GameEventType.LINES_CLEARED, e -> {
			if (e.value <= 0) {
				return;
			}
			syncHudFromEngine();
			panel.applyBossLineDamage(e.value);
			panel.playLineClearSound(e.value);
			panel.notifyBossBoardChanged();
		});
		engine.getBus().subscribe(GameEventType.GAME_OVER, e -> {
			syncHudFromEngine();
			panel.onCoopPlayerEliminated(e.playerIndex);
		});
	}

	private void wireHostEvents() {
		engine.getBus().subscribe(GameEventType.PIECE_LOCKED, e -> {
			panel.playBlockLockSound();
			panel.notifyBossBoardChanged();
		});
		engine.getBus().subscribe(GameEventType.LINES_CLEARED, e -> {
			if (e.value <= 0) {
				return;
			}
			if (e.playerIndex == 0) {
				panel.applyBossLineDamage(e.value);
				panel.playLineClearSound(e.value);
			} else {
				GameSession guest = engine.session(1);
				guest.linesRemoved -= e.value;
				guest.score -= ScoreCalculator.forLines(e.value, panel.stage);
				if (guest.linesRemoved < 0) {
					guest.linesRemoved = 0;
				}
				if (guest.score < 0) {
					guest.score = 0;
				}
			}
			syncHudFromEngine();
			panel.notifyBossBoardChanged();
		});
		engine.getBus().subscribe(GameEventType.GAME_OVER, e -> panel.onCoopPlayerEliminated(e.playerIndex));
	}

	private void wireGuestEvents() {
		engine.getBus().subscribe(GameEventType.PIECE_LOCKED, e -> {
			if (e.playerIndex == panel.localPlayerIndex) {
				panel.playBlockLockSound();
				panel.notifyBossBoardChanged();
			}
		});
		engine.getBus().subscribe(GameEventType.LINES_CLEARED, e -> {
			if (e.playerIndex == panel.localPlayerIndex && e.value > 0) {
				panel.playLineClearSound(e.value);
				panel.reportOnlineLinesCleared(e.value);
				panel.notifyBossBoardChanged();
			}
		});
		engine.getBus().subscribe(GameEventType.GAME_OVER, e -> {
			if (e.playerIndex == panel.localPlayerIndex) {
				panel.onCoopPlayerEliminated(e.playerIndex);
			}
		});
	}

	public void syncHudFromEngine() {
		MementoMapper.applyHudFromEngine(panel, engine);
	}

	public static void applyLoadedMemento(GamePanel panel, CoopGameMemento m) {
		panel.stopSinglePlayerEngine();
		MementoMapper.applyCoopResumeShellToPanel(panel, m);
		if (panel.coopEngineBridge == null) {
			panel.coopEngineBridge = new CoopEngineBridge(panel);
		}
		if (hasBothPlayers(m)) {
			panel.coopEngineBridge.restoreAndDrive(m);
		} else {
			// 보드 정보가 없는 저장: 저장된 스테이지에서 빈 보드로 시작한다
			panel.p1Score = 0;
			panel.p1Lines = 0;
			panel.p2Score = 0;
			panel.p2Lines = 0;
			Role role = panel.isOnlineCoop ? Role.ONLINE_HOST : Role.LOCAL;
			panel.coopEngineBridge.startDriving(role, m.stage, m.seed);
		}
		panel.setScreen(ScreenId.GAME);
		panel.startBattleBgm();
		panel.coopEngineBridge.applyEliminationFromMemento(m);
		panel.applyCoopEliminationFromSave(m.player0Eliminated, m.player1Eliminated, true);
	}

	public void applyEliminationFromMemento(CoopGameMemento m) {
		if (m == null || engine == null) {
			return;
		}
		if (m.player0Eliminated) {
			freezeEngine(0);
		}
		if (m.player1Eliminated) {
			freezeEngine(1);
		}
	}

	public void freezeEngine(int playerIndex) {
		if (engine != null) {
			engine.engine(playerIndex).freezeAfterElimination();
		}
	}

	@Override
	public GameSession session(int player) {
		return engine != null ? engine.session(player) : null;
	}

	public boolean hasRenderEngine() {
		return engine != null;
	}

	public void syncGuestFromMemento(CoopGameMemento mem) {
		if (!hasBothPlayers(mem)) {
			return;
		}
		ensureGuestEngine(mem);
		role = Role.ONLINE_GUEST;
		applyGuestBoardSync(mem);
		MementoMapper.applySharedCoopProgressToPanel(panel, mem);
		applyEliminationFromMemento(mem);
		panel.applyCoopEliminationFromSave(mem.player0Eliminated, mem.player1Eliminated, true);
		MementoMapper.applyHudFromCoopMemento(panel, mem);
	}

	private static boolean hasBothPlayers(CoopGameMemento mem) {
		return mem != null && mem.player0 != null && mem.player1 != null;
	}

	private void ensureGuestEngine(CoopGameMemento mem) {
		if (engine == null) {
			startOnlineGuest(mem.stage, mem.seed);
		}
	}

	private void applyGuestBoardSync(CoopGameMemento mem) {
		int local = panel.localPlayerIndex;
		int remote = 1 - local;
		if (guestSyncedStage != mem.stage) {
			resetGuestToStage(mem);
			return;
		}
		syncContinuingStage(mem, local, remote);
	}

	private void resetGuestToStage(CoopGameMemento mem) {
		engine.applyMementoState(mem);
		int local = panel.localPlayerIndex;
		if (local == 0 || local == 1) {
			engine.engine(local).resumeInterruptedLineClear();
		}
		guestSyncedStage = mem.stage;
		resetTimers();
		guestAppliedGarbageSeq = mem.garbageSeq;
	}

	private void syncContinuingStage(CoopGameMemento mem, int local, int remote) {
		if (mem.stageClear || mem.stageAdvancePrompt) {
			return;
		}
		engine.applyPlayerMemento(remote, remote == 0 ? mem.player0 : mem.player1);
		applyPendingGarbage(mem, local);
	}

	private void applyPendingGarbage(CoopGameMemento mem, int local) {
		if (mem.garbageSeq == guestAppliedGarbageSeq) {
			return;
		}
		int hole = local == 0 ? mem.garbageHole0 : mem.garbageHole1;
		if (hole >= 0 && hole < GameSession.WIDTH) {
			engine.engine(local).raiseGarbageLine(hole);
		}
		guestAppliedGarbageSeq = mem.garbageSeq;
	}

	@Override
	public boolean hasActiveEngine() {
		return hasRenderEngine();
	}

	@Override
	public boolean isLineClearBlinkOn(int player) {
		if (engine == null) {
			return false;
		}
		GameEngineAdapter a = new GameEngineAdapter(engine.engine(player));
		return a.isLineClearBlinkOn();
	}

	static final class GameEngineAdapter {
		private final kr.ac.jbnu.se.tetris.core.GameEngine e;

		GameEngineAdapter(kr.ac.jbnu.se.tetris.core.GameEngine e) {
			this.e = e;
		}

		boolean isLineClearBlinkOn() {
			return e.isLineClearAnim() && e.isBlinkPhaseOn();
		}
	}

}
