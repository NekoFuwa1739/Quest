package jp.nekofuwa.quest;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

record Daily(long day, List<Task> tasks) {
    static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");

    boolean canClaim(Daily shown, Task task, int count, int target, boolean claimed) {
        return equals(shown) && tasks.contains(task) && count >= target && !claimed;
    }

    static Daily current(Clock clock) {
        long day = LocalDate.now(clock.withZone(TOKYO)).toEpochDay();
        Task[] pool = Task.values();
        int start = Math.floorMod(day, pool.length);
        return new Daily(day, List.of(pool[start], pool[(start + 1) % pool.length],
                pool[(start + 2) % pool.length]));
    }
}
