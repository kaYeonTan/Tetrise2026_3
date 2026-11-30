package kr.ac.jbnu.se.tetris.core;

/** 테스트에서 줄 삭제 연출을 기다리지 않고 바로 끝난 것으로 만든다. */
public final class LineClearClock {

	private LineClearClock() {
	}

	public static void expire(GameEngine engine) {
		engine.lineClearAnimStartMs -= GameEngine.LINE_CLEAR_ANIM_MS;
	}
}
