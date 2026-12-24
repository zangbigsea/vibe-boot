package io.vibeboot.core.auth;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.system.service.SysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 登录失败计数与账号临时锁定服务：
 * 基于 Caffeine 内存缓存记录各账号连续登录失败次数，阈值与锁定时长实时读取 {@link SysConfigService}，
 * 支持自动过期解锁及管理员在用户管理中手动解除锁定。
 */
@Service
@RequiredArgsConstructor
public class LoginLockoutService {

    private final SysConfigService configService;

    private final Cache<String, LockState> states = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(24, TimeUnit.HOURS)
            .build();

    /**
     * 校验目标账号当前是否处于临时锁定状态，若已锁定则抛出 403 业务异常。
     *
     * @param username 登录用户名
     */
    public void assertNotLocked(String username) {
        long remainingSec = getLockRemainingSeconds(username);
        if (remainingSec > 0) {
            long mins = Math.max(1, (remainingSec + 59) / 60);
            throw new BizException(
                    ErrorCode.FORBIDDEN,
                    "账号因连续登录失败已被临时锁定，请于 " + mins + " 分钟后再试或联系管理员解锁"
            );
        }
    }

    /**
     * 记录一次密码或账号认证失败；达到阈值时立即触发临时锁定并返回清晰提示文案。
     *
     * @param username 登录用户名
     * @return 面向用户的失败提示消息
     */
    public String recordFailure(String username) {
        int maxFailures = configService.getInt(SysConfigService.KEY_LOGIN_MAX_FAILURES, 5);
        if (maxFailures <= 0) {
            return "用户名或密码错误";
        }
        int lockMinutes = Math.max(1, configService.getInt(SysConfigService.KEY_LOGIN_LOCK_MINUTES, 15));
        String key = normalize(username);
        long now = System.currentTimeMillis();

        LockState updated = states.asMap().compute(key, (k, existing) -> {
            int nextCount;
            if (existing == null || (existing.lockedUntilMs() > 0 && existing.lockedUntilMs() <= now)) {
                nextCount = 1;
            } else {
                nextCount = existing.failCount() + 1;
            }
            if (nextCount >= maxFailures) {
                long until = now + lockMinutes * 60_000L;
                return new LockState(nextCount, until);
            }
            return new LockState(nextCount, 0L);
        });

        if (updated.lockedUntilMs() > now) {
            return "连续登录失败已达 " + maxFailures + " 次，账号已临时锁定 " + lockMinutes + " 分钟";
        }
        int remaining = Math.max(1, maxFailures - updated.failCount());
        return "用户名或密码错误，还可尝试 " + remaining + " 次";
    }

    /**
     * 登录成功后清除该账号的失败计数与锁定状态。
     *
     * @param username 登录用户名
     */
    public void clearFailure(String username) {
        states.invalidate(normalize(username));
    }

    /**
     * 管理员手动解除指定账号的登录锁定状态。
     *
     * @param username 目标用户名
     */
    public void unlock(String username) {
        states.invalidate(normalize(username));
    }

    /**
     * 判断指定账号当前是否处于登录锁定状态。
     *
     * @param username 用户名
     * @return 是否已锁定
     */
    public boolean isLocked(String username) {
        return getLockRemainingSeconds(username) > 0;
    }

    /**
     * 获取指定账号的剩余锁定秒数（未锁定或已过期返回 0）。
     *
     * @param username 用户名
     * @return 剩余锁定秒数
     */
    public long getLockRemainingSeconds(String username) {
        if (username == null || username.isBlank()) {
            return 0L;
        }
        String key = normalize(username);
        LockState state = states.getIfPresent(key);
        if (state == null || state.lockedUntilMs() <= 0) {
            return 0L;
        }
        long diffMs = state.lockedUntilMs() - System.currentTimeMillis();
        if (diffMs <= 0) {
            states.invalidate(key);
            return 0L;
        }
        return (diffMs + 999) / 1000;
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private record LockState(int failCount, long lockedUntilMs) {
    }
}
