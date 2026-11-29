package kr.ac.jbnu.se.tetris.repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

import kr.ac.jbnu.se.tetris.GamePanel;
import kr.ac.jbnu.se.tetris.network.coop.CoopPlayerSnapshot;
import kr.ac.jbnu.se.tetris.persistence.LegacySaveConverter;
import kr.ac.jbnu.se.tetris.persistence.SessionMemento;

/**
 * 저장 파일(key=value 줄) 한 벌. 저장·불러오기·목록 요약이 같은 키 이름과 순서를 이곳에서만 알도록 모았다.
 * 플레이어마다 점수 줄(p1)과 엔진 상태 줄(p1Session, JSON)을 쓴다.
 * 엔진 상태가 없는 예전 파일(p1Next/p1Bag/p1Board)은 읽을 때 엔진 상태로 바꾼다.
 */
public final class SaveData {

    /** p1 줄의 값: type,rot,x,y,hold,holdUsed,score,lines,garbage. 지금은 score와 lines만 의미가 있다. */
    private static final int PLAYER_STATE_FIELDS = 9;
    private static final int PLAYER_STATE_SCORE_INDEX = 6;
    private static final int PLAYER_STATE_LINES_INDEX = 7;
    private static final String SESSION_SUFFIX = "Session";
    private static final Gson GSON = new Gson();

    /** 한 플레이어의 저장 항목. 보드 정보가 없는 파일이면 session은 null. */
    private record PlayerData(int score, int lines, SessionMemento session) {
    }

    /** 저장 목록에 보여 줄 요약. */
    public record Summary(String user, String date, String stage, String players, int score) {

        /** {파일경로, 날짜, 스테이지, 점수, 인원} */
        public String[] toRow(String path) {
            return new String[]{path, date, stage, String.valueOf(score), players};
        }
    }

    private final String user;
    private final String date;
    private final int players;
    private final int stage;
    private final int bossHp;
    private final int bossTimer;
    private final int blueprint;
    private final long gameTime;
    private final PlayerData p1;
    private final PlayerData p2;

    private SaveData(String user, String date, int players, int stage, int bossHp, int bossTimer, int blueprint,
                     long gameTime, PlayerData p1, PlayerData p2) {
        this.user = user;
        this.date = date;
        this.players = players;
        this.stage = stage;
        this.bossHp = bossHp;
        this.bossTimer = bossTimer;
        this.blueprint = blueprint;
        this.gameTime = gameTime;
        this.p1 = p1;
        this.p2 = p2;
    }

    /** 지금 게임 상태를 저장 항목으로 묶는다. */
    public static SaveData fromPanel(GamePanel p) {
        PlayerData one = new PlayerData(p.p1Score, p.p1Lines, p.snapshotSession(0));
        PlayerData two = p.isTwoPlayer ? new PlayerData(p.p2Score, p.p2Lines, p.snapshotSession(1)) : null;
        return new SaveData(String.valueOf(p.getLoginUser()), String.valueOf(System.currentTimeMillis()),
                p.isTwoPlayer ? 2 : 1, p.stage, p.bossHp, p.bossTimer, p.bossPattern.blueprintIndex(), p.gameTime,
                one, two);
    }

    /** key=value 줄을 Map으로 읽는다. '='가 없는 줄이 있으면 예외(불러오기 실패). */
    public static Map<String, String> parseLines(List<String> lines) {
        Map<String, String> map = new HashMap<>();
        for (String line : lines) {
            int separator = line.indexOf("=");
            map.put(line.substring(0, separator), line.substring(separator + 1));
        }
        return map;
    }

    /** 항목이 깨졌으면 예외(NumberFormatException, IllegalArgumentException 등). 빠진 공통 항목은 기본값. */
    public static SaveData fromMap(Map<String, String> map) {
        int players = intOf(map, "players", 1);
        int stage = intOf(map, "stage", 1);
        PlayerData one = playerOf(map, "p1", 0, stage);
        PlayerData two = players == 2 ? playerOf(map, "p2", 1, stage) : null;
        return new SaveData(map.getOrDefault("user", ""), map.getOrDefault("date", "0"),
                players, stage, intOf(map, "bossHp", 0),
                intOf(map, "bossTimer", 0), intOf(map, "blueprint", -1),
                map.containsKey("gameTime") ? Long.parseLong(map.get("gameTime")) : 0L,
                one, two);
    }

    /** 저장 목록용 요약. '='가 없는 줄은 건너뛴다. */
    public static Summary summarize(List<String> lines) {
        Map<String, String> map = new HashMap<>();
        for (String line : lines) {
            int separator = line.indexOf("=");
            if (separator >= 0) {
                map.put(line.substring(0, separator), line.substring(separator + 1));
            }
        }
        int score = 0;
        for (String key : new String[]{"p1", "p2"}) {
            if (map.containsKey(key)) {
                score += Integer.parseInt(map.get(key).split(",")[PLAYER_STATE_SCORE_INDEX]);
            }
        }
        return new Summary(map.getOrDefault("user", ""), map.getOrDefault("date", "0"),
                map.getOrDefault("stage", "1"), map.getOrDefault("players", "1"), score);
    }

    public ArrayList<String> toLines() {
        ArrayList<String> lines = new ArrayList<>();
        lines.add("user=" + user);
        lines.add("date=" + date);
        lines.add("players=" + players);
        lines.add("stage=" + stage);
        lines.add("bossHp=" + bossHp);
        lines.add("bossTimer=" + bossTimer);
        lines.add("blueprint=" + blueprint);
        lines.add("gameTime=" + gameTime);
        addPlayerLines(lines, "p1", p1);
        if (players == 2) {
            addPlayerLines(lines, "p2", p2);
        }
        return lines;
    }

    /** 저장된 상태를 게임에 되돌린다. */
    public void applyTo(GamePanel p) {
        p.newGame(players == 2);
        p.stage = stage;
        p.gameTime = gameTime;
        p.startStage(blueprint);
        p.bossHp = bossHp;
        p.restoreBossPatternTimer(bossTimer);
        restorePlayer(p, 0, p1);
        if (players == 2) {
            restorePlayer(p, 1, p2);
        }
    }

    private static void restorePlayer(GamePanel p, int playerIndex, PlayerData player) {
        if (player.session() != null) {
            p.restoreSession(playerIndex, player.session());
        } else {
            p.restoreScore(playerIndex, player.score(), player.lines());
        }
    }

    private static void addPlayerLines(List<String> lines, String prefix, PlayerData player) {
        lines.add(prefix + "=-1,0,0,0,-1,0," + player.score() + "," + player.lines() + ",0");
        if (player.session() != null) {
            lines.add(prefix + SESSION_SUFFIX + "=" + GSON.toJson(player.session()));
        }
    }

    private static PlayerData playerOf(Map<String, String> map, String prefix, int playerIndex, int stage) {
        int[] state = parseIntList(map.getOrDefault(prefix, ""));
        if (state.length < PLAYER_STATE_FIELDS) {
            throw new IllegalArgumentException("Broken player line: " + prefix);
        }
        SessionMemento session = GSON.fromJson(map.get(prefix + SESSION_SUFFIX), SessionMemento.class);
        if (session == null && map.containsKey(prefix + "Board")) {
            session = LegacySaveConverter.toSession(legacyPlayer(map, prefix, state), playerIndex, stage,
                    System.currentTimeMillis() + playerIndex);
        }
        return new PlayerData(state[PLAYER_STATE_SCORE_INDEX], state[PLAYER_STATE_LINES_INDEX], session);
    }

    private static CoopPlayerSnapshot legacyPlayer(Map<String, String> map, String prefix, int[] state) {
        CoopPlayerSnapshot player = new CoopPlayerSnapshot();
        player.type = state[0];
        player.hold = state[4];
        player.holdUsed = state[5] == 1;
        player.score = state[PLAYER_STATE_SCORE_INDEX];
        player.lines = state[PLAYER_STATE_LINES_INDEX];
        player.next = toList(map.getOrDefault(prefix + "Next", ""));
        player.bag = toList(map.getOrDefault(prefix + "Bag", ""));
        player.board = map.get(prefix + "Board");
        return player;
    }

    private static List<Integer> toList(String csv) {
        List<Integer> values = new ArrayList<>();
        for (int value : parseIntList(csv)) {
            values.add(value);
        }
        return values;
    }

    private static int intOf(Map<String, String> map, String key, int fallback) {
        return map.containsKey(key) ? Integer.parseInt(map.get(key)) : fallback;
    }

    private static int[] parseIntList(String csv) {
        if (csv.trim().isEmpty()) {
            return new int[0];
        }
        String[] parts = csv.split(",");
        int[] values = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = Integer.parseInt(parts[i].trim());
        }
        return values;
    }
}
