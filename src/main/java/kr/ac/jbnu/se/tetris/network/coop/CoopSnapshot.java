package kr.ac.jbnu.se.tetris.network.coop;

/** 엔진 도입 전 협동 저장의 전체 상태. 예전 저장을 불러올 때만 읽는다(LegacySaveConverter). */
public class CoopSnapshot {

	public String coopId;
	public int stage;
	public int bossHp;
	public int bossMax;
	public int bossTimer;
	public long gameTime;
	public boolean stageClear;
	public long blizzardEnd;
	public int blueprintIndex = -1;

	public CoopPlayerSnapshot p1 = new CoopPlayerSnapshot();
	public CoopPlayerSnapshot p2 = new CoopPlayerSnapshot();
}
