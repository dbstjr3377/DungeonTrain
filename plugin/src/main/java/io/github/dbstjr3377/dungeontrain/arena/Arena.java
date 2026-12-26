package io.github.dbstjr3377.dungeontrain.arena;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

/** 게임 월드와 방. 팀마다 줄(lane) 하나, 줄마다 방 1~11이 +X 방향으로 이어진다. */
public final class Arena {
    private Arena() {}

    /** 빈 월드를 만들고 로비를 짓는다. */
    public static void start(JavaPlugin plugin) {}

    public static World world() { return null; }

    public static Location lobby() { return null; }

    /** 이 줄의 방 1~11을 스테이지 테마로 짓거나 다시 꾸민다. 문은 모두 닫힌다. 여러 틱에 나눠 짓고 끝나면 done. */
    public static void prepareLane(int lane, int stage, Runnable done) { done.run(); }

    /** 방 1~9, 10(보상 방), 11(추가 몬스터 방). */
    public static RoomArea room(int lane, int room) { return null; }

    /** room과 room+1 사이의 문. */
    public static void openDoor(int lane, int room) {}

    public static void closeDoor(int lane, int room) {}

    /** 결투장 i(0부터). side 0과 1의 시작 자리는 서로 마주 본다. */
    public static RoomArea duel(int i) { return null; }

    public static Location duelStart(int i, int side, int member) { return null; }
}
